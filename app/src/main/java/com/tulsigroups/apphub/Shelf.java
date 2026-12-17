package com.tulsigroups.apphub;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What stands on the shelf, in order. */
final class Shelf {
    static final String WIDGET = "widget", GROUP = "group", NOTES = "notes", NOTE = "note",
            CLOCK = "clock", STORAGE = "storage", ASK = "ask";
    /** Half a row, a whole row, a whole row of double height. */
    static final int HALF = 0, WIDE = 1, LARGE = 2;

    static final int[] GROUNDS = {0xFFF6F5F2, 0xFFFFFFFF, 0xFFFBF7EE, 0xFFECEDEF, 0xFFEFE7DA, 0xFFE7ECF2, 0xFFF5ECEA, 0xFF17181B};
    static final int[] TONES = {0xFFFFFFFF, 0xFFF4F1EA, 0xFFEFE4D0, 0xFFE9EBEE, 0xFFF5E6E2, 0xFFE4EBF2, 0xFFDCD7CE, 0xFF1A1B1F};

    static final class Card {
        final String type;
        /** The group, the number of the widget, or the words of the note. */
        String value;
        int size;
        int tone;

        Card(String type, String value, int size, int tone) {
            this.type = type;
            this.value = value;
            this.size = size;
            this.tone = tone;
        }
    }

    private Shelf() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("shelf", Context.MODE_PRIVATE);
    }

    static List<Card> load(Context context) {
        List<Card> cards = new ArrayList<>();
        String saved = prefs(context).getString("cards", null);
        if (saved == null) return first(context);
        try {
            JSONArray list = new JSONArray(saved);
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.getJSONObject(i);
                cards.add(new Card(one.getString("type"), one.optString("value"),
                        Math.max(HALF, Math.min(LARGE, one.optInt("size"))), Math.abs(one.optInt("tone")) % TONES.length));
            }
        } catch (JSONException e) {
            return first(context);
        }
        // The colors of the first shelf were dark. An old card comes over in white.
        if (!prefs(context).getBoolean("white", false)) for (Card card : cards) card.tone = 0;
        return cards;
    }

    static void save(Context context, List<Card> cards) {
        JSONArray list = new JSONArray();
        try {
            for (Card card : cards)
                list.put(new JSONObject().put("type", card.type).put("value", card.value).put("size", card.size).put("tone", card.tone));
        } catch (JSONException e) {
            return;
        }
        prefs(context).edit().putString("cards", list.toString()).putBoolean("white", true).apply();
    }

    static List<Card> first(Context context) {
        List<Card> cards = new ArrayList<>();
        cards.add(new Card(GROUP, Groups.MY, WIDE, 0));
        cards.add(new Card(CLOCK, "", HALF, 0));
        cards.add(new Card(STORAGE, "", HALF, 0));
        cards.add(new Card(NOTES, Groups.SOCIAL, WIDE, 0));
        for (Groups.Group group : Groups.ALL) {
            if (group.id.equals(Groups.MY) || Apps.picked(context, group.id).isEmpty()) continue;
            cards.add(new Card(GROUP, group.id, HALF, 0));
        }
        cards.add(new Card(ASK, "", HALF, 0));
        cards.add(new Card(NOTE, "", HALF, 0));
        return cards;
    }

    static int ground(Context context) {
        return prefs(context).getInt("ground2", GROUNDS[0]);
    }

    static void setGround(Context context, int color) {
        prefs(context).edit().putInt("ground2", color).apply();
    }
}
