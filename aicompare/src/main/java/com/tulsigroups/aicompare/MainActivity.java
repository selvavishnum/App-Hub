package com.tulsigroups.aicompare;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One question to each AI, the answers one under the other, and a comparison of them on top. */
public class MainActivity extends Activity {
    private final ExecutorService pool = Executors.newFixedThreadPool(Ai.values().length);
    private final Map<Ai, View> cards = new EnumMap<>(Ai.class);
    private final Map<Ai, String> answers = new EnumMap<>(Ai.class);
    private EditText question;
    private String asked = "";
    /** A new question makes late replies to an old one void. */
    private int round;
    private int waiting;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10); // dark signs on white
        question = (EditText) findViewById(R.id.question);
        LinearLayout list = (LinearLayout) findViewById(R.id.cards);
        for (final Ai ai : Ai.values()) {
            View card = getLayoutInflater().inflate(R.layout.card, list, false);
            ((TextView) card.findViewById(R.id.name)).setText(ai.title);
            list.addView(card);
            cards.put(ai, card);
            tap(card.findViewById(R.id.key), new Runnable() {
                @Override
                public void run() {
                    editKey(ai);
                }
            });
            tap(card.findViewById(R.id.open), new Runnable() {
                @Override
                public void run() {
                    String words = words();
                    if (words != null) hand(Ai.researchPrompt(words), ai.app);
                }
            });
            tap(card.findViewById(R.id.paste), new Runnable() {
                @Override
                public void run() {
                    paste(ai);
                }
            });
            showKey(ai);
        }
        tap(findViewById(R.id.ask), new Runnable() {
            @Override
            public void run() {
                askAll();
            }
        });
        tap(findViewById(R.id.compare), new Runnable() {
            @Override
            public void run() {
                compare();
            }
        });
        tap(findViewById(R.id.copy), new Runnable() {
            @Override
            public void run() {
                copy(((TextView) findViewById(R.id.result)).getText().toString());
            }
        });
        take(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        take(intent);
    }

    @Override
    protected void onDestroy() {
        round++;
        pool.shutdownNow();
        super.onDestroy();
    }

    /** A text shared from another app becomes the question. It is asked only at a tap. */
    private void take(Intent intent) {
        String text = Intent.ACTION_SEND.equals(intent.getAction()) ? intent.getStringExtra(Intent.EXTRA_TEXT) : null;
        if (text != null) question.setText(text);
    }

    private String words() {
        String words = question.getText().toString().trim();
        if (!words.isEmpty()) return words;
        say(R.string.write_first);
        return null;
    }

    private void askAll() {
        final String words = words();
        if (words == null) return;
        List<Ai> keyed = keyed();
        if (keyed.isEmpty()) {
            say(R.string.none_keyed);
            return;
        }
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(question.getWindowToken(), 0);
        asked = words;
        answers.clear();
        for (Ai ai : Ai.values()) showKey(ai);
        findViewById(R.id.final_card).setVisibility(View.GONE);
        final int now = ++round;
        waiting = keyed.size();
        busy(true);
        for (final Ai ai : keyed) {
            status(ai, getString(R.string.working));
            final String key = Keys.get(this, ai), model = Keys.model(this, ai);
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    final Client.Reply reply = Client.ask(ai, key, model, Ai.researchPrompt(words), true);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (now != round) return;
                            if (reply.error != null) status(ai, reply.error);
                            else if (reply.text.isEmpty()) status(ai, getString(R.string.no_answer));
                            else {
                                String text = reply.searched ? reply.text : reply.text + "\n" + getString(R.string.no_search);
                                answers.put(ai, text);
                                status(ai, text);
                            }
                            if (--waiting > 0) return;
                            busy(false);
                            if (answers.size() > 1) compare();
                        }
                    });
                }
            });
        }
    }

    private void compare() {
        if (answers.size() < 2) {
            say(R.string.need_two);
            return;
        }
        if (asked.isEmpty()) asked = question.getText().toString().trim();
        final List<Ai> order = new ArrayList<>(answers.keySet());
        List<String> texts = new ArrayList<>();
        final StringBuilder legend = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            texts.add(answers.get(order.get(i)));
            legend.append(i == 0 ? "" : "   ").append((char) ('A' + i)).append(" = ").append(order.get(i).title);
        }
        final String prompt = Ai.comparePrompt(asked, texts);
        List<Ai> keyed = keyed();
        if (keyed.isEmpty()) {
            hand(prompt, null); // no key: the person picks an AI app to compare them
            return;
        }
        // One that has just answered is sure to work.
        Ai first = keyed.get(0);
        for (Ai ai : keyed)
            if (answers.containsKey(ai)) {
                first = ai;
                break;
            }
        final Ai judge = first;
        final String key = Keys.get(this, judge), model = Keys.model(this, judge);
        final int now = round;
        busy(true);
        result(getString(R.string.comparing), legend.toString());
        pool.execute(new Runnable() {
            @Override
            public void run() {
                final Client.Reply reply = Client.ask(judge, key, model, prompt, false);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (now != round) return;
                        busy(false);
                        result(reply.error != null ? reply.error : reply.text.isEmpty() ? getString(R.string.no_answer) : reply.text,
                                legend + "\n" + getString(R.string.judge, judge.title));
                    }
                });
            }
        });
    }

    /** Gives the text to an app by its share entry. The clipboard has it too, if the app does not take it. */
    private void hand(String text, String app) {
        copy(text);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(app == null ? Intent.createChooser(send, getString(R.string.compare)) : send.setPackage(app));
        } catch (RuntimeException e) {
            Intent launch = app == null ? null : getPackageManager().getLaunchIntentForPackage(app);
            if (launch != null) startActivity(launch);
            else say(R.string.not_installed);
        }
    }

    private void paste(Ai ai) {
        ClipData clip = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        // Our own question is still on the clipboard: the answer was not copied yet.
        if (text == null || text.toString().trim().isEmpty()
                || text.toString().equals(Ai.researchPrompt(question.getText().toString().trim()))) {
            say(R.string.empty_clip);
            return;
        }
        String answer = text.toString().trim();
        if (answer.length() > 12000) answer = answer.substring(0, 12000);
        asked = question.getText().toString().trim();
        answers.put(ai, answer);
        status(ai, answer);
    }

    private void editKey(final Ai ai) {
        final EditText key = field(R.string.key_hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText model = field(R.string.model_hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        model.setText(Keys.model(this, ai));
        final boolean has = Keys.get(this, ai) != null;
        if (has) key.setHint("••••••••");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int edge = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(edge, edge / 2, edge, 0);
        box.addView(key);
        box.addView(model);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(ai.title)
                .setMessage(getString(R.string.key_note, ai.keyPage)).setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String typed = key.getText().toString().trim();
                        if (!typed.isEmpty() && !Keys.save(MainActivity.this, ai, typed)) say(R.string.key_failed);
                        String name = model.getText().toString().trim();
                        if (name.matches("[A-Za-z0-9._:/-]*")) Keys.saveModel(MainActivity.this, ai, name);
                        showKey(ai);
                    }
                });
        if (has) dialog.setNeutralButton(R.string.delete, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Keys.save(MainActivity.this, ai, "");
                showKey(ai);
            }
        });
        AlertDialog shown = dialog.create();
        shown.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // no screenshot of a key
        shown.show();
    }

    private EditText field(int hint, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(type);
        field.setSingleLine(true);
        return field;
    }

    private List<Ai> keyed() {
        List<Ai> keyed = new ArrayList<>();
        for (Ai ai : Ai.values()) if (Keys.get(this, ai) != null) keyed.add(ai);
        return keyed;
    }

    private void showKey(Ai ai) {
        boolean has = Keys.get(this, ai) != null;
        ((Button) cards.get(ai).findViewById(R.id.key)).setText(has ? R.string.key_ok : R.string.key);
        if (!answers.containsKey(ai)) status(ai, has ? "" : getString(R.string.no_key));
    }

    private void status(Ai ai, String text) {
        TextView view = (TextView) cards.get(ai).findViewById(R.id.answer);
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void result(String text, String note) {
        findViewById(R.id.final_card).setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.result)).setText(text);
        ((TextView) findViewById(R.id.note)).setText(note + "\n" + getString(R.string.check));
    }

    private void busy(boolean on) {
        findViewById(R.id.ask).setEnabled(!on);
        findViewById(R.id.ask).setAlpha(on ? 0.5f : 1);
        findViewById(R.id.compare).setEnabled(!on);
        findViewById(R.id.compare).setAlpha(on ? 0.5f : 1);
        findViewById(R.id.progress).setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void copy(String text) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("AI Compare", text));
        say(R.string.copied);
    }

    private void say(int words) {
        Toast.makeText(this, words, Toast.LENGTH_LONG).show();
    }

    private static void tap(View view, final Runnable what) {
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View tapped) {
                what.run();
            }
        });
    }
}
