package fr.gaulupeau.apps.Poche.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;

public abstract class RecyclerViewListFragment<T, V extends RecyclerView.Adapter<?>>
        extends Fragment implements Sortable, Searchable {

    private static final String TAG = "RecyclerVLFragment";

    protected static final String STATE_SORT_ORDER = "sort_order";
    protected static final String STATE_SEARCH_QUERY = "search_query";

    protected Sortable.SortOrder sortOrder;
    protected String searchQuery;

    protected SwipeRefreshLayout refreshLayout;
    protected RecyclerView recyclerView;
    protected LinearLayoutManager recyclerViewLayoutManager;

    protected List<T> itemList;
    protected V listAdapter;
    protected EndlessRecyclerViewScrollListener scrollListener;

    protected boolean active = false; // TODO: check: doesn't work as expected in PagerAdapter
    protected boolean invalidList = true;

    private int loadedPages = 1;

    private final Runnable checkListRunnable = () -> {
        if (active) checkList();
    };

    public RecyclerViewListFragment() {}

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.v(TAG, "onCreate()");

        if (savedInstanceState != null) {
            Log.v(TAG, "onCreate() restoring state");

            if (sortOrder == null) {
                sortOrder = Sortable.SortOrder.values()[savedInstanceState.getInt(STATE_SORT_ORDER)];
            }
            if (searchQuery == null) {
                searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
            }
        }
        if (sortOrder == null) sortOrder = Sortable.SortOrder.DESC;

        itemList = new ArrayList<>();

        listAdapter = createListAdapter(itemList);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(getLayoutResID(), container, false);

        recyclerView = view.findViewById(getRecyclerViewResID());

        recyclerViewLayoutManager = createLayoutManager();
        recyclerView.setLayoutManager(recyclerViewLayoutManager);

        scrollListener = new EndlessRecyclerViewScrollListener(recyclerViewLayoutManager) {
            @Override
            public void onLoadMore(int page, int totalItemsCount, RecyclerView view) {
                loadMore(page, totalItemsCount);
            }
        };

        recyclerView.addOnScrollListener(scrollListener);
        recyclerView.setAdapter(listAdapter);

        refreshLayout = view.findViewById(getSwipeContainerResID());
        refreshLayout.setOnRefreshListener(this::onSwipeRefresh);
        refreshLayout.setColorSchemeColors(
                MaterialColors.getColor(refreshLayout, androidx.appcompat.R.attr.colorAccent));
        refreshLayout.setProgressBackgroundColorSchemeColor(
                MaterialColors.getColor(refreshLayout, R.attr.colorCard));

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();

        active = true;

        checkList();
    }

    @Override
    public void onPause() {
        super.onPause();

        active = false;

        if (refreshLayout != null) {
            // http://stackoverflow.com/a/27073879
            refreshLayout.setRefreshing(false);
            refreshLayout.clearAnimation();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        Log.v(TAG, "onSaveInstanceState()");

        if (sortOrder != null) outState.putInt(STATE_SORT_ORDER, sortOrder.ordinal());
        if (searchQuery != null) outState.putString(STATE_SEARCH_QUERY, searchQuery);
    }

    @Override
    public void setSortOrder(Sortable.SortOrder sortOrder) {
        Sortable.SortOrder oldSortOrder = this.sortOrder;
        this.sortOrder = sortOrder;

        if (sortOrder != oldSortOrder) reloadFromTop();
    }

    @Override
    public void setSearchQuery(String searchQuery) {
        String oldSearchQuery = this.searchQuery;
        this.searchQuery = searchQuery;

        if (!TextUtils.equals(oldSearchQuery, searchQuery)) reloadFromTop();
    }

    /** For changes after which the old position in the list means nothing. */
    protected void reloadFromTop() {
        loadedPages = 1;
        invalidList = true;

        if (active) {
            checkList();
            if (recyclerView != null) recyclerView.scrollToPosition(0);
        }
    }

    public void invalidateList() {
        invalidList = true;

        if (!active) return;

        if (recyclerView != null) {
            // changes often come in bursts: one reload is enough for those
            recyclerView.removeCallbacks(checkListRunnable);
            recyclerView.postDelayed(checkListRunnable, 80);
        } else {
            checkList();
        }
    }

    protected void checkList() {
        if (invalidList) {
            invalidList = false;

            resetContent();
        }
    }

    protected @LayoutRes int getLayoutResID() {
        return R.layout.list;
    }

    protected @IdRes int getRecyclerViewResID() {
        return R.id.list_recyclerView;
    }

    protected @IdRes int getSwipeContainerResID() {
        return R.id.list_swipeContainer;
    }

    protected LinearLayoutManager createLayoutManager() {
        return new LinearLayoutManager(getActivity());
    }

    protected abstract V createListAdapter(List<T> list);

    protected void resetContent() {
        List<T> items = new ArrayList<>();
        int pages = 0;
        while (pages < loadedPages) {
            List<T> page = getItems(pages);
            if (page.isEmpty() && pages > 0) break;
            items.addAll(page);
            pages++;
        }
        loadedPages = pages;

        boolean scrollToTop = false;
        if (recyclerViewLayoutManager != null) {
            scrollToTop = recyclerViewLayoutManager.findFirstCompletelyVisibleItemPosition() == 0;
        }

        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(getDiffUtilCallback(itemList, items));

        itemList.clear();
        itemList.addAll(items);

        diffResult.dispatchUpdatesTo(listAdapter);

        resetScrollListener();

        if (scrollToTop && recyclerView != null) {
            recyclerView.scrollToPosition(0);
        }
    }

    protected void loadMore(int page, final int totalItemsCount) {
        Log.d(TAG, String.format("loadMore(page: %d, totalItemsCount: %d)", page, totalItemsCount));

        // the list can't be changed while it is scrolling
        recyclerView.post(() -> {
            if (page != loadedPages) return; // the list was reloaded in the meantime

            List<T> items = getItems(page);
            if (items.isEmpty()) return;

            int position = itemList.size();
            itemList.addAll(items);
            loadedPages++;
            listAdapter.notifyItemRangeInserted(position, items.size());
        });
    }

    protected void resetScrollListener() {
        if (scrollListener != null) scrollListener.resetState(loadedPages - 1);
    }

    protected abstract List<T> getItems(int page);

    protected abstract DiffUtil.Callback getDiffUtilCallback(List<T> oldItems, List<T> newItems);

    /** Has to end with {@link #setRefreshing}. */
    protected abstract void onSwipeRefresh();

    /** @return where the sign for refreshing is */
    View getRefreshView() {
        return refreshLayout;
    }

    public void setRefreshing(boolean refreshing) {
        if (refreshLayout != null) refreshLayout.setRefreshing(refreshing);
    }

}
