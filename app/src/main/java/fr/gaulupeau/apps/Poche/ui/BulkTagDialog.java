package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;

/**
 * Adds tags to several articles, or removes them.
 * A tag is checked if all of the articles have it. Those that aren't touched stay as they are.
 */
class BulkTagDialog {

    private BulkTagDialog() {}

    static void show(Context context, List<Article> articles, Runnable onChanged) {
        List<Integer> ids = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Article article : articles) {
            ids.add(article.getArticleId());
            article.resetTags();
            for (Tag tag : article.getTags()) {
                Integer count = counts.get(tag.getLabel());
                counts.put(tag.getLabel(), count == null ? 1 : count + 1);
            }
        }

        List<String> labels = new ArrayList<>();
        for (Tag tag : DbConnection.getSession().getTagDao().loadAll()) labels.add(tag.getLabel());
        // the ones in use first
        Collections.sort(labels, (a, b) -> {
            int result = Boolean.compare(counts.containsKey(b), counts.containsKey(a));
            return result != 0 ? result : a.compareToIgnoreCase(b);
        });

        CharSequence[] items = new CharSequence[labels.size()];
        boolean[] before = new boolean[items.length];
        for (int i = 0; i < items.length; i++) {
            Integer count = counts.get(labels.get(i));
            before[i] = count != null && count == articles.size();
            items[i] = count == null || before[i] ? labels.get(i)
                    : context.getString(R.string.bulkTag_some, labels.get(i), count, articles.size());
        }
        boolean[] checked = before.clone();

        View view = LayoutInflater.from(context).inflate(R.layout.dialog_bulk_tag, null);
        EditText newTags = view.findViewById(R.id.bulk_tag_new);

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(context.getResources().getQuantityString(
                        R.plurals.bulkTag_title, articles.size(), articles.size()))
                .setView(view)
                .setPositiveButton(R.string.bulkTag_apply, (dialog, which) -> {
                    Set<String> add = parse(newTags.getText().toString());
                    Set<String> remove = new LinkedHashSet<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i] && !before[i]) add.add(labels.get(i));
                        if (!checked[i] && before[i]) remove.add(labels.get(i));
                    }
                    remove.removeAll(add);
                    if (add.isEmpty() && remove.isEmpty()) return;

                    OperationsHelper.changeTags(App.getInstance(), ids, add, remove);
                    onChanged.run();
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (items.length > 0) {
            builder.setMultiChoiceItems(items, checked, (dialog, which, isChecked) -> checked[which] = isChecked);
        }
        builder.show();
    }

    /** The server takes tags separated by commas, so they can't contain any. */
    static Set<String> parse(String text) {
        Set<String> result = new LinkedHashSet<>();
        for (String tag : text.split(",")) {
            tag = tag.trim();
            if (!tag.isEmpty()) result.add(tag);
        }
        return result;
    }

}
