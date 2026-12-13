package core.goze.translate;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import core.goze.theme.AppLocale;
import core.goze.theme.Ui;

/**
 * Drop-down list of the languages for translation, named and sorted in the language of the interface. Emergency talk
 * adds a first entry for a language that is not known.
 */
@SuppressLint("ViewConstructor") // never created from XML
final class LanguageSpinner extends Spinner {
    private final List<AppLocale> languages = new ArrayList<>(AppLocale.ALL);

    LanguageSpinner(Context c) {
        this(c, null);
    }

    /** unknown: text of the entry that stands for no language; null if there is none. */
    LanguageSpinner(Context c, String unknown) {
        super(c, MODE_DROPDOWN);
        final Collator order = Collator.getInstance(Locale.getDefault());
        Collections.sort(languages, new Comparator<AppLocale>() {
            @Override
            public int compare(AppLocale a, AppLocale b) {
                return order.compare(TranslationLanguages.name(a), TranslationLanguages.name(b));
            }
        });
        if (unknown != null) languages.add(0, null);
        String[] names = new String[languages.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = languages.get(i) == null ? unknown : TranslationLanguages.name(languages.get(i));
        }
        setAdapter(new ArrayAdapter<String>(c, android.R.layout.simple_spinner_dropdown_item, names) {
            @Override
            public View getView(int i, View old, ViewGroup top) {
                return Ui.pickerRow(super.getView(i, old, top));
            }

            @Override
            public View getDropDownView(int i, View old, ViewGroup top) {
                return Ui.pickerRow(super.getDropDownView(i, old, top));
            }
        });
    }

    /** Null for the entry of the unknown language. */
    AppLocale selected() {
        return languages.get(getSelectedItemPosition());
    }

    void select(AppLocale l) {
        setSelection(languages.indexOf(l));
    }
}
