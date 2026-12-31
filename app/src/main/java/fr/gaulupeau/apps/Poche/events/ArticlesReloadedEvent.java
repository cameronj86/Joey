package fr.gaulupeau.apps.Poche.events;

/** The server has tried to get articles from their sites again. */
public class ArticlesReloadedEvent {

    private final int fixed;
    private final int total;

    /** @param fixed the number of articles that look fine now */
    public ArticlesReloadedEvent(int fixed, int total) {
        this.fixed = fixed;
        this.total = total;
    }

    public int getFixed() {
        return fixed;
    }

    public int getTotal() {
        return total;
    }

}
