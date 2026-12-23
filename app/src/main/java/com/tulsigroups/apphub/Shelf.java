package com.tulsigroups.apphub;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What stands on the shelf, in order. */
public final class Shelf {
    static final String WIDGET = "widget", GROUP = "group", NOTES = "notes", NOTE = "note",
            CLOCK = "clock", STORAGE = "storage", STEPS = "steps", SHORTS = "shorts", APP = "app", WEATHER = "weather", SLOT = "slot";
    /** Half a row, a whole row, a whole row of double height. */
    static final int HALF = 0, WIDE = 1, LARGE = 2;

    static final int[] GROUNDS = {0xFFF6F5F2, 0xFFFFFFFF, 0xFFFBF7EE, 0xFFECEDEF, 0xFFEFE7DA, 0xFFE7ECF2, 0xFFF5ECEA, 0xFF17181B};
    static final int[] TONES = {0xFFFFFFFF, 0xFFF4F1EA, 0xFFEFE4D0, 0xFFE9EBEE, 0xFFF5E6E2, 0xFFE4EBF2, 0xFFDCD7CE, 0xFF1A1B1F};

    public static final class Card {
        /** Changes only between GROUP (apps) and NOTES (notifications) of one group. */
        String type;
        /** The group, the number of the widget, or the words of the note. */
        String value;
        int size;
        int tone;
        /** Stable number of the card. 0 until it is saved the first time. */
        long id;
        /** A pinned note stands on the Home screen widgets too. */
        boolean pinned;
        /** Of the last edit. 0 for a card from before this field. */
        long time;
        /** Kept, but not shown: the person can bring it back. */
        boolean hidden;

        Card(String type, String value, int size, int tone) {
            this.type = type;
            this.value = value == null ? "" : value;
            this.size = size;
            this.tone = tone;
            this.time = System.currentTimeMillis();
        }
    }

    private Shelf() {
    }

    private static boolean known(String type) {
        for (String one : new String[]{WIDGET, GROUP, NOTES, NOTE, CLOCK, STORAGE, STEPS, SHORTS, APP, WEATHER, SLOT}) if (one.equals(type)) return true;
        return false;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("shelf", Context.MODE_PRIVATE);
    }

    static synchronized List<Card> load(Context context) {
        List<Card> cards = new ArrayList<>();
        boolean dropped = false;
        String saved = prefs(context).getString("cards", null);
        if (saved == null || saved.isEmpty()) return first(context);
        try {
            JSONArray list = new JSONArray(saved);
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.optJSONObject(i);
                // One damaged card is left out. It must not wipe the whole shelf.
                // The AI Compare card ("ask") is gone with its app: it is dropped from a shelf saved before.
                if (one == null || !known(one.optString("type"))) {
                    dropped = true;
                    continue;
                }
                Card card = new Card(one.optString("type"), one.optString("value"),
                        Math.max(HALF, Math.min(LARGE, one.optInt("size"))), Math.abs(one.optInt("tone")) % TONES.length);
                card.id = one.optLong("id", 0);
                card.pinned = one.optBoolean("pinned", false);
                card.time = one.optLong("time", 0);
                card.hidden = one.optBoolean("hidden", false);
                cards.add(card);
            }
        } catch (JSONException e) {
            return first(context);
        }
        // The colors of the first shelf were dark. An old card comes over in white.
        if (!prefs(context).getBoolean("white", false)) for (Card card : cards) card.tone = 0;
        // A card from before the numbers gets one now, and keeps it.
        boolean added = addSteps(context, cards);
        if (number(cards) || added || dropped) save(context, cards);
        return cards;
    }

    /**
     * A shelf that was saved before the Steps card existed gets it once, after the storage card.
     * Later the person can hide or remove it: it does not come back, because every save sets the mark.
     */
    private static boolean addSteps(Context context, List<Card> cards) {
        boolean added = false;
        if (!prefs(context).getBoolean("steps", false)) {
            int at = cards.size();
            for (int i = 0; i < cards.size(); i++) if (STORAGE.equals(cards.get(i).type)) at = i + 1;
            cards.add(at, new Card(STEPS, "", HALF, 0));
            added = true;
        }
        // The Frequent apps card stands after "My apps". Same rule: once, and it stays gone if the person removes it.
        if (!prefs(context).getBoolean("frequent", false)) {
            int at = 0;
            for (int i = 0; i < cards.size(); i++)
                if (GROUP.equals(cards.get(i).type) && Groups.MY.equals(cards.get(i).value)) at = i + 1;
            cards.add(at, new Card(GROUP, Groups.FREQUENT, WIDE, 0));
            added = true;
        }
        return added;
    }

    /** Gives each card without a number, or with a double, its own. True if any was given. */
    private static boolean number(List<Card> cards) {
        Set<Long> used = new HashSet<>();
        long next = System.currentTimeMillis();
        boolean given = false;
        for (Card card : cards) {
            if (card.id <= 0 || !used.add(card.id)) {
                while (!used.add(next)) next++;
                card.id = next++;
                given = true;
            }
        }
        return given;
    }

    static synchronized void save(Context context, List<Card> cards) {
        number(cards);
        JSONArray list = new JSONArray();
        try {
            for (Card card : cards)
                list.put(new JSONObject().put("type", card.type).put("value", card.value).put("size", card.size)
                        .put("tone", card.tone).put("id", card.id).put("pinned", card.pinned).put("time", card.time).put("hidden", card.hidden));
        } catch (JSONException e) {
            return;
        }
        prefs(context).edit().putString("cards", list.toString()).putBoolean("white", true).putBoolean("steps", true).putBoolean("frequent", true).apply();
        Store.changed(context);
    }

    /**
     * The first shelf, the owner's own layout (screenshots of 23 Dec 2026, in this order): Frequent, clock and storage,
     * Social notifications, steps and the groups of this phone, screen time and a note, weather and the calendar,
     * then the widgets of other apps. Those widgets cannot be added without the person's "allow" (Android asks once
     * for each app), so each stands as a SLOT in its place: it becomes the real widget when the person allows it.
     * A widget that this phone does not have gets no slot.
     */
    static List<Card> first(Context context) {
        List<Card> cards = new ArrayList<>();
        cards.add(new Card(GROUP, Groups.FREQUENT, WIDE, 0));
        cards.add(new Card(CLOCK, "", HALF, 0));
        cards.add(new Card(STORAGE, "", HALF, 0));
        cards.add(new Card(NOTES, Groups.SOCIAL, WIDE, 0));
        cards.add(new Card(STEPS, "", HALF, 0));
        for (String id : new String[]{Groups.SOCIAL, Groups.AI, "shopping", Groups.BANKING, "ott"}) {
            if (Apps.picked(context, id).isEmpty()) continue;
            cards.add(new Card(GROUP, id, HALF, 0));
        }
        slot(context, cards, "screentime");
        cards.add(new Card(NOTE, "", HALF, 0));
        cards.add(new Card(WEATHER, "", HALF, 0));
        for (String key : new String[]{"agenda", "music", "deals", "month", "gemini", "contacts", "amazon2", "gmail", "photos", "search"})
            slot(context, cards, key);
        return cards;
    }

    private static void slot(Context context, List<Card> cards, String key) {
        try {
            String provider = MyWidgetsKt.usualProvider(context, key);
            if (provider != null) cards.add(new Card(SLOT, provider, MyWidgetsKt.usualSize(key), 0));
        } catch (RuntimeException e) {
            // the widget list could not be read: the shelf is complete without it
        }
    }

    static int ground(Context context) {
        return prefs(context).getInt("ground2", GROUNDS[0]);
    }

    static void setGround(Context context, int color) {
        prefs(context).edit().putInt("ground2", color).apply();
        Store.changed(context);
    }
}
