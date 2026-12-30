package fr.gaulupeau.apps.Poche.ui;

public interface Sortable {

    public enum SortOrder {
        DESC, ASC, SHORTEST
    }

    void setSortOrder(SortOrder sortOrder);

}
