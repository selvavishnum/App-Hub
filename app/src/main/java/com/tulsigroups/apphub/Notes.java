package com.tulsigroups.apphub;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The words that the person wrote, as a list. They live in the NOTE cards of the shelf (see Shelf):
 * one place of truth. Adding, editing, pinning and deleting happen on the shelf, which saves through
 * Shelf.save, and that redraws the widgets.
 */
final class Notes {
    static final class Note {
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
