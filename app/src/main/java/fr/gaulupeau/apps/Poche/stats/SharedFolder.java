package fr.gaulupeau.apps.Poche.stats;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import fr.gaulupeau.apps.Poche.data.Settings;

/**
 * A folder where every app and device keeps its reading history in a file of its own, so there are
 * no conflicts if something like Syncthing copies it to other devices.
 * It comes from the system's picker, which grants access to it without a storage permission.
 * Not thread-safe, apart from {@link #getName()}.
 */
public class SharedFolder {

    /** What is in the folder besides the file of this app. */
    public static class Status {
        /** The path within the device's storage, such as "Sync/db". */
        public final String folder;
        /** False if the folder is gone or access to it was taken away. */
        public boolean isAvailable;
        public final List<String> files = new ArrayList<>();
        public final List<String> unreadableFiles = new ArrayList<>();

        Status(String folder) {
            this.folder = folder;
        }
    }

    private static class SharedFile {
        String id;
        String name;
        /** Changes when the file does, null if that isn't known. */
        String version;
    }

    private static final String TAG = SharedFolder.class.getSimpleName();

    private static final int ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final String NAME_FILE = "reading_history_file_name";

    private final Context context;
    private final Settings settings;
    private final ContentResolver resolver;

    /** Only what is in the folder now, by {@link SharedFile#version}. */
    private Map<String, ReadingHistory> parsed = new HashMap<>();

    SharedFolder(Context context, Settings settings) {
        this.context = context;
        this.settings = settings;
        resolver = context.getContentResolver();
    }

    /** @return null if no folder was chosen */
    String getName() {
        Uri tree = getTree();
        if (tree == null) return null;

        String id = DocumentsContract.getTreeDocumentId(tree);
        String path = id.substring(id.indexOf(':') + 1);
        return path.isEmpty() ? id : path;
    }

    /** @param tree null to stop sharing, which leaves the files where they are */
    void set(Uri tree) {
        Uri previous = getTree();
        if (tree != null) resolver.takePersistableUriPermission(tree, ACCESS);
        settings.setReadingHistoryFolder(tree != null ? tree.toString() : null);
        parsed.clear();

        if (previous == null || previous.equals(tree)) return;
        // it's already gone if the app was restored from a backup
        for (UriPermission permission : resolver.getPersistedUriPermissions()) {
            if (permission.getUri().equals(previous)) {
                resolver.releasePersistableUriPermission(previous, ACCESS);
                break;
            }
        }
    }

    void write(byte[] content) throws IOException {
        Uri tree = requireTree();
        String name = getOwnFileName();
        Uri document = null;
        for (SharedFile file : list()) {
            if (file.name.equals(name)) {
                document = DocumentsContract.buildDocumentUriUsingTree(tree, file.id);
            }
        }
        if (document == null) {
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree));
            document = DocumentsContract.createDocument(resolver, parent, "application/json", name);
            if (document == null) throw new IOException("Couldn't create " + name);
        }
        // without "t", a shorter text would keep the end of the longer one before it
        try (OutputStream out = resolver.openOutputStream(document, "wt")) {
            if (out == null) throw new FileNotFoundException(name);
            out.write(content);
        }
    }

    /** Adds what the other apps and devices wrote, without anything that can't be read. */
    Status readOthers(List<ReadingHistory> histories) {
        Status status = new Status(getName());
        List<SharedFile> files;
        String ownName;
        try {
            files = list();
            ownName = getOwnFileName();
            status.isAvailable = true;
        } catch (Exception e) {
            Log.w(TAG, "readOthers() couldn't open the folder", e);
            return status;
        }

        Map<String, ReadingHistory> current = new HashMap<>();
        for (SharedFile file : files) {
            if (!isHistory(file.name) || file.name.equals(ownName)) continue;

            ReadingHistory history = file.version != null ? parsed.get(file.version) : null;
            if (history == null) {
                try {
                    history = ReadingHistory.parse(read(file));
                } catch (Exception e) { // may be copied right now, so it's tried again next time
                    Log.w(TAG, "readOthers() couldn't read " + file.name, e);
                    status.unreadableFiles.add(file.name);
                    continue;
                }
            }
            if (file.version != null) current.put(file.version, history);
            status.files.add(file.name);
            histories.add(history);
        }
        parsed = current;
        return status;
    }

    /** The folder can be used for other things too. */
    private static boolean isHistory(String name) {
        name = name.toLowerCase(Locale.ROOT);
        return name.endsWith(".json") && (name.startsWith(ReadingHistory.APP_JOEY)
                || name.startsWith(ReadingHistory.APP_FEEDFLOW));
    }

    /**
     * Android's backup must not carry the name to another device, where a second installation would
     * write to the same file. A new installation starts a new file, so the old one still counts.
     */
    String getOwnFileName() throws IOException {
        File stored = new File(context.getNoBackupFilesDir(), NAME_FILE);
        if (stored.length() > 0) {
            try (InputStream in = new FileInputStream(stored)) {
                return readAll(in);
            }
        }
        String device = Build.MODEL.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String name = ReadingHistory.APP_JOEY + "-" + device + "-"
                + UUID.randomUUID().toString().substring(0, 6) + ".json";
        try (OutputStream out = new FileOutputStream(stored)) {
            out.write(name.getBytes(StandardCharsets.UTF_8));
        }
        return name;
    }

    private List<SharedFile> list() throws IOException {
        Uri tree = requireTree();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        List<SharedFile> files = new ArrayList<>();
        try (Cursor c = resolver.query(children, new String[] {Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE,
                Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            if (c == null) throw new IOException("Couldn't list the folder");
            while (c.moveToNext()) {
                SharedFile file = new SharedFile();
                file.id = c.getString(0);
                file.name = c.isNull(1) ? "" : c.getString(1);
                if (!c.isNull(3)) file.version = c.getLong(2) + " " + c.getLong(3) + " " + file.id;
                files.add(file);
            }
        }
        Collections.sort(files, (a, b) -> a.name.compareTo(b.name));
        return files;
    }

    private String read(SharedFile file) throws IOException {
        Uri document = DocumentsContract.buildDocumentUriUsingTree(requireTree(), file.id);
        try (InputStream in = resolver.openInputStream(document)) {
            if (in == null) throw new FileNotFoundException(file.name);
            return readAll(in);
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        return out.toString("UTF-8");
    }

    private Uri requireTree() throws IOException {
        Uri tree = getTree();
        if (tree == null) throw new IOException("No folder was chosen");
        return tree;
    }

    private Uri getTree() {
        String uri = settings.getReadingHistoryFolder();
        return uri != null ? Uri.parse(uri) : null;
    }

}
