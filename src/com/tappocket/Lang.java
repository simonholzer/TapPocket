package com.tappocket;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** App language: follows the phone unless the user picked one. */
final class Lang {
    static final String[] TAGS = {"", "en", "de"};

    /** The chosen language as a configuration, or null to follow the phone. */
    static Configuration override(Context c) {
        String tag = new Prefs(c).language();
        if (tag.isEmpty()) return null;
        Configuration f = new Configuration();
        f.setLocale(Locale.forLanguageTag(tag));
        return f;
    }
    /** For the service, which has to pick up a change while running. */
    static Context wrap(Context c) {
        Configuration f = override(c);
        return f == null ? c : c.createConfigurationContext(f);
    }
    /** The language the texts are really in; phones set to other languages get English. */
    static Locale locale(Context c) {
        if (c.getString(R.string.lang).equals("de")) return Locale.GERMANY;
        Locale phone = c.getResources().getConfiguration().getLocales().get(0);
        return phone.getLanguage().equals("en") && !phone.getCountry().isEmpty() ? phone : Locale.US;
    }
}
