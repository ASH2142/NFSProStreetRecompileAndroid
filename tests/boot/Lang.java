package dev.ash.ruboot;

import java.util.Locale;

/** Language of the app's own screens. The game's language depends on its version. */
final class Lang {
    static final String[] CHOICES = {"ru", "en"};
    static volatile boolean english;

    static String t(String ru, String en) { return english ? en : ru; }

    /** The saved choice, or the system language when there is none. */
    static void set(String choice, Locale system) {
        english = choice == null ? !"ru".equals(system.getLanguage()) : choice.equals("en");
    }

    static String now() { return english ? "en" : "ru"; }
}
