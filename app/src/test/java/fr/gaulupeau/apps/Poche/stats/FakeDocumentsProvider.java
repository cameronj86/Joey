package fr.gaulupeau.apps.Poche.stats;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import org.robolectric.Robolectric;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Stands in for the device's storage. Document IDs are the root's plus the file name, as there.
 * It isn't a DocumentsProvider because that refuses the kind of query that Robolectric sends.
 */
public class FakeDocumentsProvider extends ContentProvider {

    private static final String AUTHORITY = "fr.gaulupeau.test.documents";
    private static final String ROOT = "primary:Sync/cross-devices/db";
    public static final Uri TREE = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT);

    static File directory;
    static boolean isBroken;

    public static void install(File directory) {
        FakeDocumentsProvider.directory = directory;
        isBroken = false;
        Robolectric.buildContentProvider(FakeDocumentsProvider.class).create(AUTHORITY);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (isBroken) throw new SecurityException("No access to " + uri);
        if (!uri.equals(DocumentsContract.buildChildDocumentsUriUsingTree(TREE, ROOT))) {
            throw new IllegalArgumentException(uri.toString());
        }
        MatrixCursor cursor = new MatrixCursor(projection);
        for (File file : directory.listFiles()) {
            cursor.newRow()
                    .add(Document.COLUMN_DOCUMENT_ID, ROOT + "/" + file.getName())
                    .add(Document.COLUMN_DISPLAY_NAME, file.getName())
                    .add(Document.COLUMN_SIZE, file.length())
                    .add(Document.COLUMN_LAST_MODIFIED, file.lastModified());
        }
        return cursor;
    }

    /** Creates a document. */
    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!method.equals("android:createDocument")) throw new IllegalArgumentException(method);

        String name = extras.getString(Document.COLUMN_DISPLAY_NAME);
        try {
            if (!new File(directory, name).createNewFile()) throw new IOException(name + " exists");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Bundle result = new Bundle();
        result.putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(TREE, ROOT + "/" + name));
        return result;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = DocumentsContract.getDocumentId(uri).substring(ROOT.length() + 1);
        return ParcelFileDescriptor.open(new File(directory, name), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public String getType(Uri uri) {
        return Document.MIME_TYPE_DIR;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

}
