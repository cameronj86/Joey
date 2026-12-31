package fr.gaulupeau.apps.Poche.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import android.database.Cursor;

import org.greenrobot.greendao.database.Database;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.dao.DaoMaster;
import fr.gaulupeau.apps.Poche.data.dao.DaoSession;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class WallabagDbOpenHelperTest {

    @Test
    public void migrationToReadDatesKeepsEverything() {
        WallabagDbOpenHelper helper = open();
        Database db = helper.getWritableDb();
        removeReadDates(db);
        db.execSQL("insert into ARTICLE (_id, ARTICLE_ID, TITLE, ESTIMATED_READING_TIME, ARCHIVE,"
                + " CREATION_DATE, UPDATE_DATE, ARTICLE_PROGRESS)"
                + " values (1, 11, 'Read', 5, 1, 1000, 3000, 0.75), (2, 12, 'Unread', 5, 0, 2000, 4000, 0.5)");
        db.execSQL("insert into ARTICLE_CONTENT (_id, CONTENT) values (1, 'Text')");
        db.execSQL("insert into QUEUE_ITEM (_id, ACTION, ARTICLE_ID) values (1, 2, 11)");
        db.execSQL("pragma user_version = 108");
        helper.close();

        helper = open();
        DaoSession session = new DaoMaster(helper.getWritableDb()).newSession();
        Article read = session.getArticleDao().load(1L);
        assertEquals(new Date(3000), read.getArchivedAt());
        assertEquals(new Date(1000), read.getCreationDate());
        assertEquals("Text", read.getContent());
        assertEquals(0.75, read.getArticleProgress(), 0);
        Article unread = session.getArticleDao().load(2L);
        assertNull(unread.getArchivedAt());
        assertEquals(0.5, unread.getArticleProgress(), 0);
        assertEquals(1, session.getQueueItemDao().count());
        helper.close();
    }

    /** This version of SQLite can't drop columns, so the table and its triggers are made again. */
    private static void removeReadDates(Database db) {
        List<String> statements = new ArrayList<>();
        try (Cursor c = db.rawQuery("select sql from sqlite_master where tbl_name = 'ARTICLE'"
                + " and sql is not null order by type = 'trigger'", null)) {
            while (c.moveToNext()) statements.add(c.getString(0));
        }
        String table = statements.get(0);
        statements.set(0, table.replace(",\"ARCHIVED_AT\" INTEGER", ""));
        assertNotEquals(table, statements.get(0));

        db.execSQL("drop table ARTICLE");
        for (String sql : statements) db.execSQL(sql);
    }

    private static WallabagDbOpenHelper open() {
        return new WallabagDbOpenHelper(App.getInstance(), "migration-test", null);
    }

}
