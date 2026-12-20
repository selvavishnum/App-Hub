package com.tulsigroups.apphub;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The groups of apps, and which group and view each widget shows. */
public final class Groups {
    static final String MY = "my";
    /** Its apps are chosen by use: see Usage. */
    static final String FREQUENT = "frequent";
    static final String SOCIAL = "social";
    static final String AI = "ai";
    static final String BANKING = "banking";

    static final String MIX = "mix";
    static final String APPS = "apps";
    static final String NOTES = "notes";
    static final String[] VIEWS = {MIX, APPS, NOTES};

    public static final class Group {
        final String id;
        final String title;
        /** Ticked on the first run, if installed. */
        final List<String> known;
        /** So are apps with one of these in their name or package. */
        final String[] words;

        Group(String id, String title, String[] words, String... known) {
            this.id = id;
            this.title = title;
            this.words = words;
            this.known = Arrays.asList(known);
        }

        boolean fits(String packageName, String label) {
            if (known.contains(packageName)) return true;
            String text = (packageName + " " + label).toLowerCase(Locale.ROOT);
            for (String word : words) if (text.contains(word)) return true;
            return false;
        }
    }

    private static final String[] NONE = {};

    static final List<Group> ALL = Arrays.asList(
            new Group(MY, "My apps", NONE, "com.facebook.katana", "com.instagram.android", "com.whatsapp",
                    "com.whatsapp.w4b", "com.google.android.youtube", "com.arthanote.app"),
            new Group(FREQUENT, "Frequent", NONE),
            new Group(SOCIAL, "Social", NONE, "com.instagram.android", "com.facebook.katana",
                    "com.google.android.youtube", "com.whatsapp", "com.whatsapp.w4b", "com.linkedin.android",
                    "com.twitter.android", "com.instagram.barcelona", "org.telegram.messenger",
                    "com.snapchat.android", "com.pinterest", "in.mohalla.sharechat"),
            new Group(AI, "AI", NONE, "com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard",
                    "ai.perplexity.app.android", "com.microsoft.copilot", "ai.x.grok", "com.deepseek.chat",
                    "com.google.android.apps.labs.language.tailwind"),
            new Group("shopping", "Shopping", NONE, "com.flipkart.android", "in.amazon.mShop.android.shopping",
                    "com.meesho.supply", "com.myntra.android", "com.ril.ajio", "com.jpl.jiomart", "com.fsn.nykaa",
                    "com.zeptoconsumerapp", "com.grofers.customerapp", "com.bigbasket.mobileapp",
                    "in.swiggy.android", "com.application.zomato"),
            new Group("music", "Music", new String[]{"music", "gaana", "saavn"}, "com.spotify.music",
                    "com.google.android.apps.youtube.music", "com.jio.media.jiobeats", "com.gaana", "com.amazon.mp3"),
            new Group(BANKING, "Banking", new String[]{"bank", " upi", ".upi", "paytm", "phonepe"},
                    "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
                    "in.org.npci.upiapp", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", "com.snapwork.hdfc",
                    "com.csam.icici.bank.imobile", "com.axis.mobile"),
            new Group("ott", "Entertainment", new String[]{"netflix", "hotstar", "primevideo", "prime video", "sonyliv", "zee5"},
                    "com.netflix.mediaclient", "in.startv.hotstar", "com.amazon.avod.thirdpartyclient",
                    "com.graymatrix.did", "com.sonyliv", "com.suntv.sunnxt", "com.jio.jioplay.tv"),
            new Group("education", "Education", new String[]{"learning", "academy", "classroom", "duolingo", "coursera"},
                    "com.duolingo", "org.khanacademy.android", "com.udemy.android", "org.coursera.android",
                    "com.google.android.apps.classroom", "xyz.penpencil.physicswala", "com.unacademyapp",
                    "com.byjus.thelearningapp"));

    private Groups() {
    }

    static Group get(String id) {
        for (Group group : ALL) if (group.id.equals(id)) return group;
        return ALL.get(0);
    }

    /** Amounts and codes of a bank do not belong on a Home screen. */
    static boolean isBank(String packageName, String label) {
        return get(BANKING).fits(packageName, label);
    }

    static String usualView(String group) {
        return BANKING.equals(group) ? APPS : MIX;
    }

    // ---- What each widget shows: {group, view}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("widgets", Context.MODE_PRIVATE);
    }

    static synchronized String[] of(Context context, int widget) {
        SharedPreferences prefs = prefs(context);
        String saved = prefs.getString("w" + widget, null);
        if (saved == null) {
            // A widget that was just added from the settings page takes what was chosen there.
            boolean fresh = System.currentTimeMillis() - prefs.getLong("pendingAt", 0) < 120000;
            saved = fresh ? prefs.getString("pending", MY + "|" + MIX) : MY + "|" + MIX;
            prefs.edit().putString("w" + widget, saved).remove("pendingAt").remove("pending").apply();
        }
        // A damaged value falls back to the usual group and view.
        String[] parts = saved.split("\\|");
        String group = parts.length > 0 ? parts[0] : MY;
        boolean known = false;
        for (Group one : ALL) if (one.id.equals(group)) known = true;
        String view = parts.length > 1 ? parts[1] : MIX;
        return new String[]{known ? group : MY, Arrays.asList(VIEWS).contains(view) ? view : MIX};
    }

    static void set(Context context, int widget, String group, String view) {
        prefs(context).edit().putString("w" + widget, group + "|" + view).apply();
        Store.changed(context);
    }

    static void setNext(Context context, String group, String view) {
        prefs(context).edit().putString("pending", group + "|" + view).putLong("pendingAt", System.currentTimeMillis()).apply();
    }

    static void forget(Context context, int[] widgets) {
        SharedPreferences.Editor edit = prefs(context).edit();
        for (int widget : widgets) edit.remove("w" + widget);
        edit.apply();
    }
}
