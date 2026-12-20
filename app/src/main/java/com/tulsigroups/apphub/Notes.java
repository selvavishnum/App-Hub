package com.tulsigroups.apphub;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words that the person wrote, as a list. They live in the NOTE cards of the shelf (see Shelf):
 * one place of truth. Adding, editing, pinning and deleting happen on the shelf, which saves through
 * Shelf.save, and that redraws the widgets.
 */
public final class Notes {
    public static final class Note {
        final long id;
        final String text;
        final boolean pinned;
        /** Of the last edit or pin. 0 if the note is older than this field. */
        final long time;

        Note(long id, String text, boolean pinned, long time) {
            this.id = id;
            this.text = text;
            this.pinned = pinned;
            this.time = time;
        }
    }

    private Notes() {
    }

    // ---- Checklists: a note is plain words. A line that starts with [ ] or [x] is a to-do.

    private static final Pattern TODO = Pattern.compile("^\\[([ xX])\\](?: (.*))?$");

    static boolean isChecklist(String text) {
        if (text == null) return false;
        for (String line : text.split("\n", -1)) if (TODO.matcher(line).matches()) return true;
        return false;
    }

    /** Flips the to-do on that line. Other lines and wrong numbers leave the text as it was. */
    static String toggle(String text, int index) {
        String[] lines = text.split("\n", -1);
        if (index < 0 || index >= lines.length) return text;
        Matcher one = TODO.matcher(lines[index]);
        if (!one.matches()) return text;
        lines[index] = (one.group(1).equals(" ") ? "[x] " : "[ ] ") + (one.group(2) == null ? "" : one.group(2));
        return join(lines);
    }

    /** Every line with words becomes a to-do. A new empty note gets one line to start on. */
    static String toChecklist(String text) {
        if (text == null || text.trim().isEmpty()) return "[ ] ";
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++)
            if (!lines[i].trim().isEmpty() && !TODO.matcher(lines[i]).matches()) lines[i] = "[ ] " + lines[i];
        return join(lines);
    }

    static String toPlain(String text) {
        if (text == null) return "";
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher one = TODO.matcher(lines[i]);
            if (one.matches()) lines[i] = one.group(2) == null ? "" : one.group(2);
        }
        return join(lines);
    }

    /** For the widget, which has no check boxes. */
    static String pretty(String text) {
        if (text == null) return "";
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher one = TODO.matcher(lines[i]);
            if (one.matches()) lines[i] = (one.group(1).equals(" ") ? "\u2610 " : "\u2611 ") + (one.group(2) == null ? "" : one.group(2));
        }
        return join(lines);
    }

    private static String join(String[] lines) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < lines.length; i++) text.append(i == 0 ? "" : "\n").append(lines[i]);
        return text.toString();
    }

    /** Pinned first, then the newest. Empty notes are left out. Never null. */
    static List<Note> all(Context context) {
        List<Note> notes = new ArrayList<>();
        for (Shelf.Card card : Shelf.load(context)) {
            if (!Shelf.NOTE.equals(card.type) || card.value == null || card.value.trim().isEmpty()) continue;
            notes.add(new Note(card.id, card.value, card.pinned, card.time));
        }
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                return a.time == b.time ? 0 : a.time < b.time ? 1 : -1;
            }
        });
        return notes;
    }

    static List<Note> pinned(Context context) {
        List<Note> pinned = new ArrayList<>();
        for (Note note : all(context)) if (note.pinned) pinned.add(note);
        return pinned;
    }
}
