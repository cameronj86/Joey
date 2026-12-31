package fr.gaulupeau.apps.Poche.data.dao.entities;

/** Asks the server to get the text of an article from its site again. */
public class ArticleReloadItem extends ArticleIdItem<ArticleReloadItem> {

    ArticleReloadItem(QueueItem queueItem) {
        super(queueItem);
    }

    @Override
    ArticleReloadItem self() {
        return this;
    }

}
