package fr.gaulupeau.apps.Poche.ui;

import android.annotation.SuppressLint;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.XmlResourceParser;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Html;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;

import androidx.activity.OnBackPressedCallback;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.navigation.NavigationView;
import com.mikepenz.aboutlibraries.LibsBuilder;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.SyncSummary;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.events.EventHelper;
import fr.gaulupeau.apps.Poche.events.ActionResultEvent;
import fr.gaulupeau.apps.Poche.events.ArticlesReloadedEvent;
import fr.gaulupeau.apps.Poche.events.FeedsChangedEvent;
import fr.gaulupeau.apps.Poche.events.UpdateArticlesFinishedEvent;
import fr.gaulupeau.apps.Poche.events.UpdateArticlesProgressEvent;
import fr.gaulupeau.apps.Poche.events.UpdateArticlesStartedEvent;
import fr.gaulupeau.apps.Poche.network.WallabagConnection;
import fr.gaulupeau.apps.Poche.network.WallabagWebService;
import fr.gaulupeau.apps.Poche.network.tasks.TestApiAccessTask;
import fr.gaulupeau.apps.Poche.service.ActionRequest;
import fr.gaulupeau.apps.Poche.service.ActionResult;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.service.workers.ArticleUpdater;
import fr.gaulupeau.apps.Poche.ui.preferences.ConfigurationTestHelper;
import fr.gaulupeau.apps.Poche.ui.preferences.SettingsActivity;

public class MainActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener,
        TagListFragment.OnFragmentInteractionListener {

    public static final String PARAM_TAG_LABEL = "tag_label";

    private static final String TAG = MainActivity.class.getSimpleName();

    private static final String STATE_SAVED_FRAGMENT_STATES = "saved_fragment_states";
    private static final String STATE_CURRENT_FRAGMENT = "active_fragment";
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_SELECTED_TAG = "selected_tag";

    private static final String FRAGMENT_HOME = "fragment_home";
    private static final String FRAGMENT_STATS = "fragment_stats";
    private static final String FRAGMENT_ARTICLE_LISTS = "fragment_article_lists";
    private static final String FRAGMENT_TAG_LIST = "fragment_tag_list";
    private static final String FRAGMENT_TAGGED_ARTICLE_LISTS = "fragment_tagged_article_lists";

    private Settings settings;

    private ConfigurationTestHelper configurationTestHelper;

    private ProgressBar progressBar;

    private NavigationView navigationView;
    private TextView lastUpdateTimeView;

    private MenuItem searchMenuItem;
    private boolean searchMenuItemExpanded;

    private boolean checkConfigurationOnResume;
    private AlertDialog checkConfigurationDialog;
    private boolean firstSyncDone;
    private boolean tryToUpdateOnResume;


    private boolean updateRunning;
    /** The user has asked for the sync that is running, so its result is shown. */
    private boolean userSync;
    /** Of the sync that is running or was the last one, if it left changes unsent. */
    private ActionResult unsentResult;
    private final Runnable hideSyncSummary = () -> {
        View summary = findViewById(R.id.sync_summary);
        summary.animate().alpha(0).setDuration(400).withEndAction(() -> summary.setVisibility(View.GONE));
    };

    private Map<String, Fragment.SavedState> savedFragmentStates = new HashMap<>();

    private String currentFragmentType;
    private Fragment currentFragment;

    private Sortable.SortOrder sortOrder;
    private Sortable.SortOrder tagsSortOrder;
    private String searchQuery;
    private String searchQueryPrevious;
    private boolean searchUIPending;
    private String selectedTag;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Log.d(TAG, "onCreate()");
        Themes.applyTheme(this, false);
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);

        WindowInsetsControllerCompat windowInsetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        windowInsetsController.setAppearanceLightStatusBars(!Themes.getCurrentTheme().isNight());

        setDefaultKeyMode(DEFAULT_KEYS_SEARCH_LOCAL);

        settings = App.getSettings();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                DrawerLayout drawer = findViewById(R.id.drawer_layout);
                if (drawer.isDrawerOpen(GravityCompat.START)) {
                    drawer.closeDrawer(GravityCompat.START);
                } else if (!FRAGMENT_HOME.equals(currentFragmentType)) {
                    setCurrentFragment(FRAGMENT_HOME);
                } else {
                    this.setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    this.setEnabled(true);
                }
            }
        });

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        navigationView = findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);

        if (navigationView != null) {
            View headerView = navigationView.getHeaderView(0);
            if (headerView != null) {
                lastUpdateTimeView = headerView.findViewById(R.id.lastUpdateTime);
                final int originalPaddingTop = headerView.getPaddingTop();
                ViewCompat.setOnApplyWindowInsetsListener(headerView, (v, windowInsets) -> {
                    Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                    v.setPadding(v.getPaddingLeft(), insets.top + originalPaddingTop, v.getPaddingRight(), v.getPaddingBottom());
                    return windowInsets;
                });
            }

            // Set different colors for items in the navigation bar in dark (high contrast) theme
            if (Themes.getCurrentTheme() == Themes.Theme.DARK_CONTRAST) {
                @SuppressLint("ResourceType") XmlResourceParser parser = getResources().getXml(R.color.dark_contrast_menu_item);
                try {
                    navigationView.setItemTextColor(ColorStateList.createFromXml(getResources(), parser, getTheme()));
                    navigationView.setItemIconTintList(ColorStateList.createFromXml(getResources(), parser, getTheme()));
                } catch (XmlPullParserException | IOException e) {
                    Log.e(TAG, "onCreate()", e);
                }
            }
        }

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        ViewCompat.setOnApplyWindowInsetsListener(drawer, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            // Apply padding to the main content (first child) so it's not under the status bar
            View content = drawer.getChildAt(0);
            if (content != null) {
                content.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            }
            // Pass insets to other children (like NavigationView)
            return windowInsets;
        });
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawer, toolbar,
                R.string.navigation_drawer_open,
                R.string.navigation_drawer_close);
        drawer.addDrawerListener(toggle);
        toggle.syncState();

        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            boolean updated;

            @Override
            public void onDrawerSlide(View drawerView, float slideOffset) {
                updateTime();
            }

            @Override
            public void onDrawerStateChanged(int newState) {
                if (newState == DrawerLayout.STATE_IDLE) updated = false;
            }

            private void updateTime() {
                if (updated) return;
                updated = true;

                if (lastUpdateTimeView == null) return;

                Log.d(TAG, "DrawerListener.updateTime() updating time");

                updateLastUpdateTime();
            }
        });

        progressBar = findViewById(R.id.progressBar);

        findViewById(R.id.bottom_bar_home).setOnClickListener(v -> setCurrentFragment(FRAGMENT_HOME));
        findViewById(R.id.bottom_bar_stats).setOnClickListener(v -> setCurrentFragment(FRAGMENT_STATS));
        findViewById(R.id.bottom_bar_library).setOnClickListener(
                v -> setCurrentFragment(FRAGMENT_ARTICLE_LISTS));

        firstSyncDone = settings.isFirstSyncDone();


        sortOrder = settings.getListSortOrder();
        tagsSortOrder = settings.getTagListSortOrder();

        String currentFragmentType = null;

        if (savedInstanceState == null) {
            Intent intent = getIntent();

            selectedTag = intent.getStringExtra(PARAM_TAG_LABEL);

            if (!TextUtils.isEmpty(selectedTag)) {
                currentFragmentType = FRAGMENT_TAGGED_ARTICLE_LISTS;
            }

            if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
                searchQuery = intent.getStringExtra(SearchManager.QUERY);
            }
        } else {
            Log.v(TAG, "onCreate() restoring state");

            Bundle bundle = savedInstanceState.getBundle(STATE_SAVED_FRAGMENT_STATES);
            if (bundle != null) {
                for (String key : bundle.keySet()) {
                    //noinspection ConstantConditions
                    savedFragmentStates.put(key, bundle.getParcelable(key));
                }
            }

            currentFragmentType = savedInstanceState.getString(STATE_CURRENT_FRAGMENT);

            selectedTag = savedInstanceState.getString(STATE_SELECTED_TAG);

            searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
        }

        if (searchQuery == null) searchQuery = "";
        performSearch(searchQuery);

        if (currentFragmentType == null) {
            currentFragmentType = TextUtils.isEmpty(searchQuery) ? FRAGMENT_HOME : FRAGMENT_ARTICLE_LISTS;
        }

        if (savedInstanceState == null) {
            setCurrentFragment(currentFragmentType);
        } else {
            currentFragment = getSupportFragmentManager().findFragmentByTag(currentFragmentType);
            this.currentFragmentType = currentFragmentType;
            updateNavigationUI(currentFragmentType);
        }

        EventHelper.register(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Log.d(TAG, "onNewIntent()");

        String tag = intent.getStringExtra(PARAM_TAG_LABEL);
        if (!TextUtils.isEmpty(tag)) {
            openTag(tag);
        }

        if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
            String query = intent.getStringExtra(SearchManager.QUERY);
            Log.v(TAG, "onNewIntent() search intent; query: " + query);

            performSearch(query);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        Log.v(TAG, "onSaveInstanceState()");

        if (!savedFragmentStates.isEmpty()) {
            Bundle bundle = new Bundle(savedFragmentStates.size());

            for (Map.Entry<String, Fragment.SavedState> e : savedFragmentStates.entrySet()) {
                bundle.putParcelable(e.getKey(), e.getValue());
            }

            outState.putBundle(STATE_SAVED_FRAGMENT_STATES, bundle);
        }

        outState.putString(STATE_CURRENT_FRAGMENT, currentFragmentType);
        outState.putString(STATE_SELECTED_TAG, selectedTag);
        outState.putString(STATE_SEARCH_QUERY, searchQuery);
    }

    @Override
    protected void onStart() {
        super.onStart();

        Themes.checkTheme(this);

        checkConfigurationOnResume = true;

        tryToUpdateOnResume = true;
    }

    @Override
    protected void onResume() {
        super.onResume();

        AppBarLayout appBarLayout = findViewById(R.id.app_bar);
        appBarLayout.setExpanded(true, true);

        // TODO: check logic
        if (checkConfigurationOnResume) {
            checkConfigurationOnResume = false;

            if (!Settings.checkFirstRunInit(this)) {
                if (!settings.isConfigurationOk() && checkConfigurationDialog == null) {
                    AlertDialog.Builder messageBox = new AlertDialog.Builder(this);
                    messageBox.setTitle(settings.isConfigurationErrorShown()
                            ? R.string.d_configurationIsQuestionable_title
                            : R.string.d_configurationChanged_title);
                    messageBox.setMessage(settings.isConfigurationErrorShown()
                            ? R.string.d_configurationIsQuestionable_message
                            : R.string.d_configurationChanged_message);
                    messageBox.setPositiveButton(R.string.ok, (dialog, which) -> testConfiguration());
                    messageBox.setNegativeButton(R.string.d_configurationChanged_answer_decline, null);
                    messageBox.setOnDismissListener(dialog -> checkConfigurationDialog = null);
                    checkConfigurationDialog = messageBox.show();
                }
            }
        }

        if (tryToUpdateOnResume) {
            tryToUpdateOnResume = false;

            if (!firstSyncDone) {
                updateAllFeedsIfDbIsEmpty();
            } else {
                updateOnStartup();
            }
        }
    }

    @Override
    protected void onStop() {
        cancelConfigurationTest();

        super.onStop();
    }

    @Override
    protected void onDestroy() {
        EventHelper.unregister(this);

        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        Log.d(TAG, "onCreateOptionsMenu()");

        if (searchMenuItemExpanded) {
            // options menu invalidation happened when searchMenuItem was expanded
            searchMenuItemExpanded = false;
            searchMenuItem = null;

            Log.i(TAG, "onCreateOptionsMenu() searchMenuItem was not collapsed!");
            Log.v(TAG, "onCreateOptionsMenu() searchQuery: " + searchQuery
                    + ", searchQueryPrevious: " + searchQueryPrevious);

            performSearch(searchQueryPrevious);
        }

        getMenuInflater().inflate(R.menu.main, menu);

        searchMenuItem = menu.findItem(R.id.menu_main_search);
        searchMenuItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
            @Override
            public boolean onMenuItemActionExpand(MenuItem item) {
                Log.v(TAG, "searchMenuItem expanded");
                searchMenuItemExpanded = true;
                return true;
            }

            @Override
            public boolean onMenuItemActionCollapse(MenuItem item) {
                Log.v(TAG, "searchMenuItem collapsed");
                supportInvalidateOptionsMenu();
                searchMenuItemExpanded = false;
                return true;
            }
        });

        final SearchView searchView = (SearchView) searchMenuItem.getActionView();
        if (searchView != null) {
            searchView.setSearchableInfo(((SearchManager) getSystemService(Context.SEARCH_SERVICE))
                    .getSearchableInfo(getComponentName()));

            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    Log.v(TAG, "onQueryTextSubmit() query: " + query);

                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    Log.v(TAG, "onQueryTextChange() newText: " + newText);

                    setSearchQuery(newText);

                    return true;
                }
            });
        }
        checkPendingSearchUI();

        if (!FRAGMENT_TAG_LIST.equals(currentFragmentType)) {
            menu.findItem(R.id.menu_main_changeSortOrder).setTitle(R.string.display_title);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.menu_main_changeSortOrder:
                if (currentFragment instanceof ArticleListsFragment) {
                    ((ArticleListsFragment) currentFragment).showDisplayOptions(this::setListSortOrder);
                } else {
                    switchSortOrder();
                }
                return true;

            case R.id.menu_main_sync:
                onRecyclerViewListSwipeUpdate();
                return true;

            case R.id.menu_main_settings:
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
        }

        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        switch (item.getItemId()) {
            case R.id.nav_home:
                setCurrentFragment(FRAGMENT_HOME);
                break;

            case R.id.nav_stats:
                setCurrentFragment(FRAGMENT_STATS);
                break;

            case R.id.nav_mainLists:
                setCurrentFragment(FRAGMENT_ARTICLE_LISTS);
                break;

            case R.id.nav_tags:
                setCurrentFragment(FRAGMENT_TAG_LIST);
                break;

            case R.id.nav_add:
                showAddBagDialog();
                break;

            case R.id.nav_settings:
                startActivity(new Intent(getBaseContext(), SettingsActivity.class));
                break;

            case R.id.nav_about:
                CharSequence aboutCharSequence = getText(R.string.aboutText);
                String aboutString = aboutCharSequence instanceof Spanned
                        ? Html.toHtml((Spanned) aboutCharSequence)
                        : aboutCharSequence.toString();
                startActivity(new LibsBuilder()
                        .withActivityTheme(Themes.getCurrentTheme().getNoActionBarResId())
                        .withActivityTitle(getString(R.string.nav_other_about))
                        .withAboutIconShown(true)
                        .withAboutVersionShown(true)
                        .withAboutDescription(aboutString)
                        .intent(this, AboutActivity.class));
                break;
        }

        this.<DrawerLayout>findViewById(R.id.drawer_layout).closeDrawer(GravityCompat.START);
        return true;
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onFeedsChangedEvent(FeedsChangedEvent event) {
        Log.d(TAG, "onFeedsChangedEvent()");

        if (event.isInvalidateAll()) {
            firstSyncDone = settings.isFirstSyncDone();
        }

        Fragment library = getSupportFragmentManager().findFragmentByTag(FRAGMENT_ARTICLE_LISTS);
        if (library != null && library != currentFragment) {
            // reloads when it's shown again
            ((ArticleListsFragment) library).onFeedsChangedEvent(event);
        }

        if (currentFragment instanceof ArticleListsFragment) {
            ((ArticleListsFragment) currentFragment).onFeedsChangedEvent(event);
        } else if (currentFragment instanceof RecyclerViewListFragment) {
            ((RecyclerViewListFragment) currentFragment).invalidateList();
        } else if (currentFragment instanceof HomeFragment) {
            ((HomeFragment) currentFragment).refresh();
        }
    }

    @Subscribe(sticky = true, threadMode = ThreadMode.MAIN)
    public void onUpdateArticlesStartedEvent(UpdateArticlesStartedEvent event) {
        Log.d(TAG, "onUpdateArticlesStartedEvent()");

        updateStateChanged(true);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onUpdateArticlesProgressEvent(UpdateArticlesProgressEvent event) {
        Log.d(TAG, "onUpdateArticlesProgressEvent()");

        if (progressBar != null) {
            progressBar.setIndeterminate(false);
            progressBar.setMax(event.getTotal());
            progressBar.setProgress(event.getCurrent());
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onUpdateArticlesFinishedEvent(UpdateArticlesFinishedEvent event) {
        Log.d(TAG, "onUpdateArticlesFinishedEvent");

        if (event.getResult().isSuccess()) {
            firstSyncDone = true;
            tryToUpdateOnResume = false;
        }

        updateLastUpdateTime();

        updateStateChanged(false);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onActionResultEvent(ActionResultEvent event) {
        ActionRequest request = event.getRequest();
        ActionRequest next = request.getNextRequest();
        ActionRequest.Action action = request.getAction();
        if (!userSync || action == ActionRequest.Action.FETCH_IMAGES
                || action == ActionRequest.Action.DOWNLOAD_AS_FILE
                || action == ActionRequest.Action.SYNC_QUEUE && next == null) return;

        ActionResult result = event.getResult();
        if (result != null && result.getUnsentReason() != null) unsentResult = result;

        boolean success = event.getResult() != null && event.getResult().isSuccess();
        // the images don't change anything in the lists
        if (success && next != null && next.getAction() != ActionRequest.Action.FETCH_IMAGES) return;

        setUserSync(false);

        String text = success ? SyncSummary.take(this, settings)
                : getString(R.string.syncSummary_failed, getString(SyncProblem.getReason(result)));
        String details = success ? "" : SyncProblem.describe(action, result);
        if (unsentResult != null) {
            int number = (int) unsentResult.getUnsentNumber();
            String unsent = getResources().getQuantityString(R.plurals.syncSummary_unsent, number, number);
            if (success) text += " · " + unsent;
            details += (success ? "" : "\n\n") + unsent + "\n" + SyncProblem.describe(
                    ActionRequest.Action.SYNC_QUEUE, unsentResult.getUnsentReason());
        }
        showSyncSummary(text, details);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onArticlesReloadedEvent(ArticlesReloadedEvent event) {
        showSyncSummary(getResources().getQuantityString(R.plurals.redownload_finished,
                event.getTotal(), event.getFixed(), event.getTotal()), "");
    }

    private void setUserSync(boolean userSync) {
        if (userSync && !this.userSync) unsentResult = null;
        this.userSync = userSync;

        RecyclerViewListFragment<?, ?> list = getCurrentList();
        if (list != null) list.setRefreshing(userSync);
    }

    private RecyclerViewListFragment<?, ?> getCurrentList() {
        Fragment fragment = currentFragment instanceof ArticleListsFragment
                ? ((ArticleListsFragment) currentFragment).getCurrentFragment() : currentFragment;
        return fragment instanceof RecyclerViewListFragment
                ? (RecyclerViewListFragment<?, ?>) fragment : null;
    }

    /** Takes the place of what was spinning: that of the list, or the button on Home. */
    private void showSyncSummary(String text, String details) {
        RecyclerViewListFragment<?, ?> list = getCurrentList();
        View refreshLayout = list != null ? list.getRefreshView() : null;

        TextView summary = findViewById(R.id.sync_summary);
        View parent = (View) summary.getParent();
        float density = getResources().getDisplayMetrics().density;

        int top = 0;
        if (refreshLayout != null) {
            Rect rect = new Rect();
            refreshLayout.getGlobalVisibleRect(rect);
            top = rect.top;
            parent.getGlobalVisibleRect(rect);
            top -= rect.top;
        }

        CoordinatorLayout.LayoutParams params
                = (CoordinatorLayout.LayoutParams) summary.getLayoutParams();
        params.gravity = Gravity.TOP | (refreshLayout != null ? Gravity.CENTER_HORIZONTAL : Gravity.END);
        params.topMargin = top + Math.round((refreshLayout != null ? 24 : 8) * density);
        params.setMarginEnd(refreshLayout != null ? 0 : Math.round(8 * density));
        summary.setLayoutParams(params);

        boolean hasDetails = !details.isEmpty();
        summary.setText(hasDetails ? text + " · " + getString(R.string.syncSummary_details) : text);
        summary.setOnClickListener(!hasDetails ? null : v -> {
            summary.setVisibility(View.GONE);
            SyncProblem.show(this, text, details);
        });
        summary.setClickable(hasDetails);
        summary.setAlpha(0);
        summary.setScaleX(0.3f);
        summary.setVisibility(View.VISIBLE);
        summary.animate().cancel();
        summary.animate().alpha(1).scaleX(1).setDuration(220).withEndAction(null);
        // not a delay of the animation: that's skipped when animations are turned off
        summary.removeCallbacks(hideSyncSummary);
        summary.postDelayed(hideSyncSummary, hasDetails ? 9000 : 2700);
    }

    private void updateLastUpdateTime() {
        if (lastUpdateTimeView == null) return;

        Log.d(TAG, "updateLastUpdateTime() updating time");

        long timestamp = settings.getLatestUpdateRunTimestamp();
        if (timestamp != 0) {
            lastUpdateTimeView.setText(getString(R.string.lastUpdateTimeLabel,
                    DateUtils.getRelativeTimeSpanString(timestamp)));
        } else {
            lastUpdateTimeView.setVisibility(View.INVISIBLE);
        }
    }

    private void updateStateChanged(boolean started) {
        if (started == updateRunning) return;

        updateRunning = started;

        if (currentFragment instanceof HomeFragment) {
            ((HomeFragment) currentFragment).setSyncing(started);
        }

        if (progressBar != null) {
            // one sign is enough: the list has its own when the sync was asked for
            progressBar.setVisibility(started && !userSync ? View.VISIBLE : View.GONE);
            progressBar.setIndeterminate(true);
        }
    }

    private void performSearch(String query) {
        setSearchQuery(query);

        if (TextUtils.isEmpty(query)) return;

        if (FRAGMENT_HOME.equals(currentFragmentType) || FRAGMENT_STATS.equals(currentFragmentType)) {
            setCurrentFragment(FRAGMENT_ARTICLE_LISTS);
        }

        searchUIPending = true;
        checkPendingSearchUI();
    }

    private void checkPendingSearchUI() {
        if (searchMenuItem == null) return;
        if (!searchUIPending) return;

        searchUIPending = false;

        initSearchUI();
    }

    private void initSearchUI() {
        final SearchView searchView = (SearchView) searchMenuItem.getActionView();
        if (searchView == null) return;

        final String searchQueryToRestore = searchQuery;

        searchMenuItem.expandActionView();

        searchView.post(() -> {
            Log.v(TAG, "searchView.post() restoring search string: " + searchQueryToRestore);
            searchView.setQuery(searchQueryToRestore, false);
        });
    }

    private void setParametersToFragment(Fragment fragment) {
        Log.v(TAG, "setParametersToFragment() started");
        if (fragment == null) return;

        setSortOrder(fragment);
        setSearchQueryOnFragment(fragment, searchQuery);
        if (fragment instanceof HomeFragment) ((HomeFragment) fragment).setSyncing(updateRunning);
    }

    /** The end of the content is only on the screen when the toolbar is pinned or scrolled away. */
    void setToolbarPinned(boolean pinned) {
        View toolbarLayout = findViewById(R.id.toolbar_layout);
        AppBarLayout.LayoutParams params
                = (AppBarLayout.LayoutParams) toolbarLayout.getLayoutParams();
        int flags = pinned ? AppBarLayout.LayoutParams.SCROLL_FLAG_NO_SCROLL
                : AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL
                | AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
                | AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP;
        findViewById(R.id.bottom_bar).setVisibility(pinned ? View.GONE : View.VISIBLE);
        if (params.getScrollFlags() == flags) return;

        params.setScrollFlags(flags);
        toolbarLayout.setLayoutParams(params);
        this.<AppBarLayout>findViewById(R.id.app_bar).setExpanded(true, false);
    }

    private void setListSortOrder(Sortable.SortOrder sortOrder) {
        this.sortOrder = sortOrder;
        settings.setListSortOrder(sortOrder);
        setSortOrder(currentFragment);
    }

    private void switchSortOrder() {
        if (FRAGMENT_TAG_LIST.equals(currentFragmentType)) {
            tagsSortOrder = tagsSortOrder == Sortable.SortOrder.DESC
                    ? Sortable.SortOrder.ASC
                    : Sortable.SortOrder.DESC;

            settings.setTagListSortOrder(tagsSortOrder);
        } else {
            setListSortOrder(sortOrder == Sortable.SortOrder.DESC
                    ? Sortable.SortOrder.ASC
                    : Sortable.SortOrder.DESC);
            return;
        }

        setSortOrder(currentFragment);
    }

    private void setSortOrder(Fragment fragment) {
        setSortOrder(fragment, FRAGMENT_TAG_LIST.equals(currentFragmentType)
                ? tagsSortOrder : sortOrder);
    }

    private void setSortOrder(Fragment fragment, Sortable.SortOrder sortOrder) {
        if (fragment instanceof Sortable) {
            ((Sortable) fragment).setSortOrder(sortOrder);
        }
    }

    private void setSearchQuery(String searchQuery) {
        this.searchQueryPrevious = this.searchQuery;
        this.searchQuery = searchQuery;

        setSearchQueryOnFragment(currentFragment, searchQuery);
    }

    private void setSearchQueryOnFragment(Fragment fragment, String searchQuery) {
        if (fragment instanceof Searchable) {
            ((Searchable) fragment).setSearchQuery(searchQuery);
        }
    }

    private void setCurrentFragment(String type) {
        setCurrentFragment(type, false);
    }

    private void setCurrentFragment(String type, boolean force) {
        Log.d(TAG, String.format("setCurrentFragment(%s, %s)", type, force));

        if (!force && TextUtils.equals(currentFragmentType, type)) {
            Log.i(TAG, "setCurrentFragment() ignoring switch to the same type: " + type);
            return;
        }

        setCurrentFragment(getFragment(type), type);
    }

    private void setCurrentFragment(Fragment fragment, String type) {
        updateNavigationUI(type);

        if (currentFragment != null && isFragmentStateSavable(currentFragmentType)
                && !isFragmentKept(currentFragmentType)) {
            Log.d(TAG, "setCurrentFragment() saving fragment state: " + currentFragmentType);

            //noinspection ConstantConditions
            savedFragmentStates.put(currentFragmentType, getSupportFragmentManager()
                    .saveFragmentInstanceState(currentFragment));
        }

        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        for (Fragment other : getSupportFragmentManager().getFragments()) {
            if (other == fragment || other.getId() != R.id.main_content_frame) continue;

            if (isFragmentKept(other.getTag())) {
                transaction.hide(other).setMaxLifecycle(other, Lifecycle.State.STARTED);
            } else {
                transaction.remove(other);
            }
        }
        if (fragment.isAdded()) {
            transaction.show(fragment).setMaxLifecycle(fragment, Lifecycle.State.RESUMED);
        } else {
            transaction.add(R.id.main_content_frame, fragment, type);
        }
        transaction.commitNow();

        currentFragment = fragment;
        currentFragmentType = type;

        setParametersToFragment(fragment);
    }

    private Fragment getFragment(String type) {
        Log.d(TAG, "getFragment() type: " + type);

        Fragment fragment = getSupportFragmentManager().findFragmentByTag(type);

        if (fragment == null || !isFragmentReusable(type)) {
            Log.d(TAG, "getFragment() creating new instance");

            switch (type) {
                case FRAGMENT_HOME:
                    fragment = new HomeFragment();
                    break;

                case FRAGMENT_STATS:
                    fragment = new StatsFragment();
                    break;

                case FRAGMENT_ARTICLE_LISTS:
                    fragment = ArticleListsFragment.newInstance(null);
                    break;

                case FRAGMENT_TAGGED_ARTICLE_LISTS:
                    fragment = ArticleListsFragment.newInstance(selectedTag);
                    break;

                case FRAGMENT_TAG_LIST:
                    fragment = new TagListFragment();
                    break;

                default:
                    throw new IllegalArgumentException("Fragment type is not supported: " + type);
            }

            if (isFragmentStateSavable(type)) {
                Log.d(TAG, "getFragment() fragment is savable");

                Fragment.SavedState savedState = savedFragmentStates.get(type);
                if (savedState != null) {
                    Log.d(TAG, "getFragment() restoring fragment state");

                    fragment.setInitialSavedState(savedState);
                }
            }
        }

        return fragment;
    }

    private boolean isFragmentReusable(String type) {
        return !type.equals(FRAGMENT_TAGGED_ARTICLE_LISTS);
    }

    /** Building one of these takes long enough to notice, so they are only hidden. */
    private boolean isFragmentKept(String type) {
        return FRAGMENT_HOME.equals(type) || FRAGMENT_STATS.equals(type)
                || FRAGMENT_ARTICLE_LISTS.equals(type);
    }

    private boolean isFragmentStateSavable(String type) {
        if (type == null) return false;

        switch (type) {
            case FRAGMENT_ARTICLE_LISTS:
            case FRAGMENT_TAG_LIST:
                return true;
        }

        return false;
    }

    private void updateNavigationUI(String type) {
        if (type == null || navigationView == null) return;

        if (FRAGMENT_TAGGED_ARTICLE_LISTS.equals(currentFragmentType)) {
            MenuItem item = navigationView.getMenu().findItem(R.id.nav_taggedLists);
            if (item != null) {
                item.setVisible(false);
                item.setEnabled(false);
            }
        }

        boolean home = FRAGMENT_HOME.equals(type);
        boolean stats = FRAGMENT_STATS.equals(type);
        showToolbar(!home && !stats);
        findViewById(R.id.bottom_bar_home).setSelected(home);
        findViewById(R.id.bottom_bar_stats).setSelected(stats);
        findViewById(R.id.bottom_bar_library).setSelected(FRAGMENT_ARTICLE_LISTS.equals(type));

        CharSequence title = null;
        @IdRes int itemID = 0;
        switch (type) {
            case FRAGMENT_HOME:
                itemID = R.id.nav_home;
                break;

            case FRAGMENT_STATS:
                itemID = R.id.nav_stats;
                break;

            case FRAGMENT_ARTICLE_LISTS:
                itemID = R.id.nav_mainLists;
                break;

            case FRAGMENT_TAG_LIST:
                itemID = R.id.nav_tags;
                break;

            case FRAGMENT_TAGGED_ARTICLE_LISTS:
                itemID = R.id.nav_taggedLists;

                if (selectedTag != null) {
                    title = getString(R.string.title_main_tag, selectedTag);
                }

                MenuItem item = navigationView.getMenu().findItem(itemID);
                if (item != null) {
                    if (title != null) item.setTitle(title);
                    item.setVisible(true);
                    item.setEnabled(true);
                }
                break;
        }

        if (itemID != 0) {
            navigationView.setCheckedItem(itemID);

            if (title == null) {
                MenuItem item = navigationView.getMenu().findItem(itemID);
                if (item != null) {
                    title = item.getTitle();
                }
            }
        }
        if (title != null) {
            setTitle(title);
        }
    }

    /** The home and stats pages have their own buttons. */
    private void showToolbar(boolean show) {
        findViewById(R.id.app_bar).setVisibility(show ? View.VISIBLE : View.GONE);
        View content = findViewById(R.id.main_content_frame);
        ((CoordinatorLayout.LayoutParams) content.getLayoutParams())
                .setBehavior(show ? new AppBarLayout.ScrollingViewBehavior() : null);
        content.requestLayout();
    }

    void openDrawer() {
        this.<DrawerLayout>findViewById(R.id.drawer_layout).openDrawer(GravityCompat.START);
    }

    @Override
    public void onTagSelected(Tag tag) {
        openTag(tag.getLabel());
    }

    private void openTag(String tagLabel) {
        selectedTag = tagLabel;

        setCurrentFragment(FRAGMENT_TAGGED_ARTICLE_LISTS, true);
    }

    @Override
    public void onRecyclerViewListSwipeUpdate() {
        updateArticles(true, ArticleUpdater.UpdateType.FAST);
    }

    private void updateAllFeedsIfDbIsEmpty() {
        if (settings.isConfigurationOk() && !settings.isFirstSyncDone()) {
            fullUpdate(false);
        }
    }

    private void updateOnStartup() {
        long delay = TimeUnit.MINUTES.toMillis(5);
        if (settings.isAutoSyncOnStartupEnabled() && settings.isConfigurationOk()
                && settings.isFirstSyncDone()
                && settings.getLatestUpdateRunTimestamp() + delay < System.currentTimeMillis()) {
            updateArticles(false, ArticleUpdater.UpdateType.FAST);
        }
    }

    private void fullUpdate(boolean showErrors) {
        updateArticles(showErrors, ArticleUpdater.UpdateType.FULL);
    }

    private void updateArticles(boolean showErrors, ArticleUpdater.UpdateType updateType) {
        setUserSync(userSync); // the list spins by itself after a pull, even if nothing starts
        if (updateRunning) {
            if (showErrors) {
                Toast.makeText(this, R.string.previousUpdateNotFinished, Toast.LENGTH_SHORT).show();
            }
        } else if (!settings.isConfigurationOk()) {
            if (showErrors) {
                Toast.makeText(this, getString(R.string.txtConfigNotSet), Toast.LENGTH_SHORT).show();
            }
        } else if (WallabagConnection.isNetworkAvailable()) {
            Runnable update = () -> {
                if (showErrors) setUserSync(true);
                OperationsHelper.syncAndUpdate(this, settings, updateType, false);
            };
            if (showErrors) {
                LocalNetworkPermission.ensure(this, settings.getUrl(), update, () -> {});
            } else {
                update.run();
            }
        } else {
            if (showErrors) {
                Toast.makeText(this, getString(R.string.txtNetOffline), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void testConfiguration() {
        cancelConfigurationTest();

        configurationTestHelper = new ConfigurationTestHelper(
                this, new ConfigurationTestHelper.ResultHandler() {
            @Override
            public void onConfigurationTestSuccess(String url) {
                updateAllFeedsIfDbIsEmpty();
            }

            @Override
            public void onConnectionTestFail(
                    WallabagWebService.ConnectionTestResult result, String details) {}

            @Override
            public void onApiAccessTestFail(TestApiAccessTask.Result result, String details) {}
        }, null, settings, true);

        configurationTestHelper.test();
    }

    private void cancelConfigurationTest() {
        if (configurationTestHelper != null) {
            configurationTestHelper.cancel();
            configurationTestHelper = null;
        }
    }

    private void showAddBagDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_add_label);

        @SuppressLint("InflateParams")
        final View view = getLayoutInflater().inflate(R.layout.dialog_add, null);

        builder.setView(view);

        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            TextView textView = view.findViewById(R.id.page_url);
            OperationsHelper.addArticleWithUI(this, textView.getText().toString(), null);
        });
        builder.setNegativeButton(android.R.string.cancel, null);

        builder.show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (currentFragment instanceof ArticleListsFragment) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_PAGE_UP:
                case KeyEvent.KEYCODE_PAGE_DOWN:
                    ((ArticleListsFragment) currentFragment).scroll(keyCode == KeyEvent.KEYCODE_PAGE_UP);
                    return true;

                case KeyEvent.KEYCODE_VOLUME_UP:
                case KeyEvent.KEYCODE_VOLUME_DOWN:
                    if (settings.isVolumeButtonsScrollingEnabled()) {
                        ((ArticleListsFragment) currentFragment).scroll(keyCode == KeyEvent.KEYCODE_VOLUME_UP);
                        return true;
                    }
                    break;
            }
        }

        return super.onKeyDown(keyCode, event);
    }
}
