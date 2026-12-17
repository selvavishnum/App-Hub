package com.tulsigroups.apphub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A shelf of cards that the person arranges: own cards, and real widgets of other apps. */
public class ShelfActivity extends Activity {
    private static final int HOST = 7001, BIND = 1, CONFIGURE = 2, NO_ID = AppWidgetManager.INVALID_APPWIDGET_ID;
    private static final int WHITE = Ui.WHITE, RED = Ui.RED;
    /** What the settings page asks of the shelf. */
    static final String DO = "do", ARRANGE = "arrange", SECTIONS = "sections", STEPS = "steps", ADD = "add", RESET = "reset", ALL_WHITE = "white";

    private AppWidgetManager manager;
    private AppWidgetHost host;
    private ShelfLayout shelf;
    private ScrollView scroll;
    private View ground;
    private EditText search;
    private TextView plus;
    private ImageView gear;
    private TextView bin;
    /** The inks for what is being drawn now: dark on a light card, light on a dark one. */
    private int ink = Ui.INK, soft = Ui.SOFT;
    private float dragX, dragY;
    private boolean moved;
    private GridView found;
    private final List<Apps.App> all = new ArrayList<>();
    /** What the notification service calls while this screen is open. Cleared only by the screen that set it. */
    private Runnable watching;
    private Steps.Watch stepWatch;
    private static final int ASK_STEPS = 41;
    private final List<Dialog> open = new ArrayList<>();
    private final Map<String, Bitmap> icons = new HashMap<>();
    private boolean editing;
    /** The widget that waits for an answer of another screen. */
    private int pending = NO_ID;
    private ShelfLayout.Holder dragged;
    private ShelfLayout.Holder over;

    // ---- The screen

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        manager = AppWidgetManager.getInstance(this);
        host = new AppWidgetHost(getApplicationContext(), HOST);
        if (state != null) pending = state.getInt("pending", NO_ID);

        LinearLayout page = column();
        page.setFitsSystemWindows(true);
        page.setFocusableInTouchMode(true); // or the keyboard opens with the shelf
        ground = page;

        LinearLayout bar = row();
        bar.setPadding(dp(16), dp(10), dp(16), dp(10));
        gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        gear.setPadding(dp(11), dp(11), dp(11), dp(11));
        gear.setContentDescription(getString(R.string.shelf_settings));
        bar.addView(gear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        search = new EditText(this);
        search.setHint(R.string.search);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setTextSize(16);
        search.setPadding(dp(20), 0, dp(20), 0);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, dp(48), 1);
        middle.setMargins(dp(12), 0, dp(12), 0);
        bar.addView(search, middle);
        plus = words("+", 26, ink, false);
        plus.setGravity(Gravity.CENTER);
        plus.setContentDescription(getString(R.string.shelf_add));
        bar.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.addView(bar);

        FrameLayout body = new FrameLayout(this);
        shelf = new ShelfLayout(this);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(16), dp(6), dp(16), dp(32));
        scroll.addView(shelf);
        body.addView(scroll);
        found = new GridView(this);
        found.setNumColumns(4);
        found.setPadding(dp(12), dp(8), dp(12), dp(8));
        found.setVisibility(View.GONE);
        body.addView(found);
        bin = words(getString(R.string.drop_remove), 16, WHITE, true);
        bin.setGravity(Gravity.CENTER);
        bin.setElevation(dp(8));
        bin.setVisibility(View.GONE);
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, dp(64), Gravity.BOTTOM);
        low.setMargins(dp(16), 0, dp(16), dp(16));
        body.addView(bin, low);
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        paint();

        tap(gear, new Runnable() {
            @Override
            public void run() {
                go(new Intent(ShelfActivity.this, SettingsActivity.class));
            }
        });
        tap(plus, new Runnable() {
            @Override
            public void run() {
                if (editing) edit(false);
                else choose();
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                find(s.toString().trim());
            }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView view, int action, KeyEvent event) {
                String text = search.getText().toString().trim();
                if (action != EditorInfo.IME_ACTION_SEARCH || text.isEmpty()) return false;
                go(new Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", text));
                return true;
            }
        });
        shelf.setOnDragListener(new View.OnDragListener() {
            @Override
            public boolean onDrag(View view, DragEvent event) {
                return dragging(event);
            }
        });
        bin.setOnDragListener(new View.OnDragListener() {
            @Override
            public boolean onDrag(View view, DragEvent event) {
                return binning(event);
            }
        });
        for (Shelf.Card card : Shelf.load(this)) put(card);
        keep();
        if (state == null) obey(getIntent()); // the shelf was closed when the settings asked
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            host.startListening();
        } catch (RuntimeException e) {
            // Some phones throw when a widget is too large. The others still show.
        }
        watching = new Runnable() {
            @Override
            public void run() {
                refill();
            }
        };
        NotifyService.watcher = watching;
        if (stepWatch == null) stepWatch = new Steps.Watch(this, new Runnable() {
            @Override
            public void run() {
                refillSteps();
            }
        });
        startSteps();
        Usage.warm(this); // reads the cache off the screen thread
        Usage.seed(this); // only with the access of the system, and at most twice a day
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotifyService.reconnect(this);
        paint(); // the settings may have changed
        refill();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Apps.App> apps = Apps.installed(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        all.clear();
                        all.addAll(apps);
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        for (Dialog dialog : open) if (dialog.isShowing()) dialog.dismiss();
        open.clear();
        super.onDestroy();
    }

    @Override
    protected void onStop() {
        if (NotifyService.watcher == watching) NotifyService.watcher = null;
        if (stepWatch != null) stepWatch.stop(); // the sensor is let go as the screen goes
        watching = null;
        try {
            host.stopListening();
        } catch (RuntimeException e) {
            // Nothing listens then.
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("pending", pending);
    }

    @Override
    public void onBackPressed() {
        if (search.length() > 0) search.setText("");
        else if (editing) edit(false);
        else super.onBackPressed();
    }

    private void paint() {
        int color = Shelf.ground(this), key = Ui.dark(color) ? 0xFF2A2C31 : WHITE;
        ground.setBackgroundColor(color);
        Ui.bars(this, color);
        gear.setColorFilter(Ui.ink(key));
        plus.setTextColor(Ui.ink(key));
        search.setTextColor(Ui.ink(key));
        search.setHintTextColor(Ui.soft(key));
        for (View view : new View[]{gear, plus, search}) {
            view.setBackground(round(key, 24));
            view.setElevation(dp(2));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        obey(intent);
    }

    private void obey(Intent intent) {
        String what = intent.getStringExtra(DO);
        if (what == null) return;
        search.setText("");
        switch (what) {
            case ARRANGE:
                edit(true);
                break;
            case SECTIONS:
                sections();
                break;
            case STEPS:
                if (Steps.status(this) == Steps.NEEDS_PERMISSION) askSteps();
                break;
            case ADD:
                choose();
                break;
            case ALL_WHITE:
                for (ShelfLayout.Holder holder : shelf.order) {
                    holder.card.tone = 0;
                    dress(holder);
                }
                refill();
                keep();
                break;
            case RESET:
                for (ShelfLayout.Holder holder : new ArrayList<>(shelf.order)) forget(holder);
                for (Shelf.Card card : Shelf.first(this)) put(card);
                keep();
                break;
            default:
        }
    }

    /** Opens an app. If it is gone, says so by name, and the shelf is drawn again without it. */
    private void openApp(ComponentName app) {
        Intent launch = Apps.launchIntent(this, app);
        if (launch == null) {
            Toast.makeText(this, getString(R.string.app_gone, Apps.label(this, app.getPackageName())), Toast.LENGTH_SHORT).show();
            refill();
            return;
        }
        go(launch);
        Usage.launched(this, app.getPackageName());
    }

    /** Lists the apps that Frequent suggests, so that one tap hides one. Pinned apps stay: unpin them in "Pin apps". */
    private void hideFrequent() {
        Set<String> pinned = new HashSet<>();
        for (String id : Apps.pinned(this, Groups.FREQUENT)) {
            ComponentName component = ComponentName.unflattenFromString(id);
            if (component != null) pinned.add(component.getPackageName());
        }
        List<Ui.Choice> choices = new ArrayList<>();
        for (String id : Apps.picked(this, Groups.FREQUENT)) {
            ComponentName component = ComponentName.unflattenFromString(id);
            if (component == null || pinned.contains(component.getPackageName())) continue;
            final String pkg = component.getPackageName();
            choices.add(new Ui.Choice(Apps.label(this, pkg), Ui.INK, false, new Runnable() {
                @Override
                public void run() {
                    Usage.hide(ShelfActivity.this, pkg);
                    refill();
                }
            }));
        }
        if (choices.isEmpty()) {
            Toast.makeText(this, R.string.frequent_hide_none, Toast.LENGTH_SHORT).show();
            return;
        }
        Ui.sheet(this, getString(R.string.frequent_hide), choices);
    }

    private void appMenu(final ComponentName app) {
        final boolean pinned = Apps.picked(this, Groups.MY).contains(app.flattenToString());
        List<Ui.Choice> choices = new ArrayList<>();
        choices.add(new Ui.Choice(getString(R.string.app_open), Ui.INK, false, new Runnable() {
            @Override
            public void run() {
                openApp(app);
            }
        }));
        choices.add(new Ui.Choice(getString(pinned ? R.string.app_unpin : R.string.app_pin), Ui.INK, pinned, new Runnable() {
            @Override
            public void run() {
                pinApp(app, !pinned);
            }
        }));
        Ui.sheet(this, Apps.label(this, app.getPackageName()), choices);
    }

    /** The favorites are the apps of "My apps". Pinning makes sure that its card stands on the shelf. */
    private void pinApp(ComponentName app, boolean pin) {
        List<String> ids = Apps.picked(this, Groups.MY);
        String id = app.flattenToString();
        if (pin && !ids.contains(id)) ids.add(id);
        else if (!pin) ids.remove(id);
        Apps.save(this, Groups.MY, ids);
        if (pin) {
            ShelfLayout.Holder mine = null;
            for (ShelfLayout.Holder holder : shelf.order)
                if (holder.card.type.equals(Shelf.GROUP) && holder.card.value.equals(Groups.MY)) mine = holder;
            if (mine == null) place(new Shelf.Card(Shelf.GROUP, Groups.MY, Shelf.WIDE, 0));
            else if (mine.card.hidden) {
                shelf.setHidden(mine, false);
                keep();
            }
        }
        refill();
        Toast.makeText(this, getString(pin ? R.string.app_pinned : R.string.app_unpinned,
                Apps.label(this, app.getPackageName())), Toast.LENGTH_SHORT).show();
    }

    private void find(String text) {
        boolean on = !text.isEmpty();
        found.setVisibility(on ? View.VISIBLE : View.GONE);
        scroll.setVisibility(on ? View.GONE : View.VISIBLE);
        if (!on) return;
        final List<ComponentName> hits = new ArrayList<>();
        for (Apps.App app : all)
            if (app.label.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT))) hits.add(app.component);
        ink = Ui.ink(Shelf.ground(this));
        icons(found, hits, 48, new HashMap<String, Integer>());
        found.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= hits.size()) return false;
                appMenu(hits.get(position));
                return true;
            }
        });
    }

    // ---- The cards

    private void put(Shelf.Card card) {
        final ShelfLayout.Holder holder = new ShelfLayout.Holder(this, card);
        holder.setClipToOutline(true);
        holder.setElevation(dp(2));
        holder.held = new Runnable() {
            @Override
            public void run() {
                lift(holder);
            }
        };
        dress(holder);
        shelf.add(holder);
        fill(holder);
    }

    private void dress(ShelfLayout.Holder holder) {
        holder.setBackground(round(Shelf.TONES[holder.card.tone], Look.CORNERS[Look.step(this, Look.CORNER)]));
    }

    /** Own cards are built anew. A widget of another app stays: it keeps itself fresh. */
    private void refill() {
        if (dragged != null) return;
        for (ShelfLayout.Holder holder : shelf.order) dress(holder);
        for (ShelfLayout.Holder holder : new ArrayList<>(shelf.order))
            if (!holder.card.type.equals(Shelf.WIDGET)) fill(holder);
    }

    private void fill(ShelfLayout.Holder holder) {
        Shelf.Card card = holder.card;
        holder.removeAllViews();
        dress(holder);
        ink = Ui.ink(Shelf.TONES[card.tone]);
        soft = Ui.soft(Shelf.TONES[card.tone]);
        View content;
        switch (card.type) {
            case Shelf.WIDGET:
                content = widget(holder);
                break;
            case Shelf.GROUP:
                content = group(card);
                break;
            case Shelf.NOTES:
                content = notes(card);
                break;
            case Shelf.NOTE:
                content = note(holder);
                break;
            case Shelf.CLOCK:
                content = clock(card);
                break;
            case Shelf.STEPS:
                content = steps(holder);
                break;
            case Shelf.STORAGE:
                content = storage();
                break;
            default:
                content = new View(this); // a type that is not known draws nothing
        }
        holder.addView(content, new FrameLayout.LayoutParams(-1, -1));
        if (editing) holder.addView(tools(holder), new FrameLayout.LayoutParams(-1, -1));
    }

    /** The number of the widget of a card, or -1 if the saved value is damaged. */
    private static int widgetId(Shelf.Card card) {
        try {
            return Integer.parseInt(card.value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private View widget(final ShelfLayout.Holder holder) {
        int id = widgetId(holder.card);
        AppWidgetProviderInfo info = id < 0 ? null : manager.getAppWidgetInfo(id);
        try {
            if (info != null) {
                final AppWidgetHostView view = host.createView(this, id, info);
                // The widget picks its own layout by the room that it is told.
                view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                        if (r - l == or - ol && b - t == ob - ot) return;
                        float density = getResources().getDisplayMetrics().density;
                        final int w = Math.round((r - l) / density), h = Math.round((b - t) / density);
                        view.post(new Runnable() {
                            @Override
                            public void run() {
                                view.updateAppWidgetSize(null, w, h, w, h);
                            }
                        });
                    }
                });
                return view;
            }
        } catch (RuntimeException e) {
            // Falls through to the words below.
        }
        TextView gone = words(getString(R.string.widget_gone), 14, soft, false);
        gone.setGravity(Gravity.CENTER);
        gone.setPadding(dp(12), dp(12), dp(12), dp(12));
        return gone;
    }

    private LinearLayout titled(String title, Runnable open) {
        LinearLayout box = column();
        box.setPadding(dp(14), dp(12), dp(14), dp(10));
        TextView head = words(title, 16, ink, true);
        head.setPadding(dp(4), 0, 0, dp(6));
        head.setMaxLines(1);
        head.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(head);
        if (open != null) tap(head, open);
        return box;
    }

    private Runnable editGroup(final String group) {
        return new Runnable() {
            @Override
            public void run() {
                go(new Intent(ShelfActivity.this, MainActivity.class).putExtra(MainActivity.GROUP, group));
            }
        };
    }

    private View group(Shelf.Card card) {
        LinearLayout box = titled(Groups.get(card.value).title, editGroup(card.value));
        List<ComponentName> apps = new ArrayList<>();
        for (String id : Apps.picked(this, card.value)) {
            ComponentName app = ComponentName.unflattenFromString(id);
            if (app != null && Apps.launchIntent(this, app) != null) apps.add(app);
        }
        if (apps.isEmpty()) {
            boolean auto = card.value.equals(Groups.FREQUENT);
            box.addView(hint(auto ? R.string.frequent_empty : R.string.no_apps, auto ? null : editGroup(card.value)),
                    new LinearLayout.LayoutParams(-1, 0, 1));
            return box;
        }
        GridView grid = new GridView(this);
        grid.setNumColumns(card.size == Shelf.HALF ? 2 : 4);
        grid.setVerticalScrollBarEnabled(false);
        icons(grid, apps, Look.ICONS[Look.step(this, Look.ICON)],
                Look.on(this, Look.BADGES) ? NotifyService.counts(this, card.value) : new HashMap<String, Integer>());
        box.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        return box;
    }

    private void icons(GridView grid, final List<ComponentName> apps, final int size, final Map<String, Integer> counts) {
        final int px = dp(size), ink = this.ink;
        final boolean named = Look.on(this, Look.NAMES);
        grid.setSelector(android.R.color.transparent);
        grid.setAdapter(new Items(apps.size()) {
            @Override
            public View getView(int position, View old, ViewGroup parent) {
                ComponentName app = apps.get(position);
                FrameLayout cell = new FrameLayout(ShelfActivity.this);
                LinearLayout box = column();
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(0, dp(4), 0, dp(6));
                ImageView icon = new ImageView(ShelfActivity.this);
                icon.setImageBitmap(icon(app.getPackageName(), app));
                box.addView(icon, new LinearLayout.LayoutParams(px, px));
                String label = Apps.label(ShelfActivity.this, app.getPackageName());
                TextView name = words(label, 12, ink, false);
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setGravity(Gravity.CENTER);
                name.setPadding(dp(2), dp(3), dp(2), 0);
                if (named) box.addView(name, new LinearLayout.LayoutParams(-1, -2));
                cell.setContentDescription(label);
                cell.addView(box, new FrameLayout.LayoutParams(-1, -2));
                Integer count = counts.get(app.getPackageName());
                if (count != null) {
                    TextView badge = words(count > 99 ? "99+" : String.valueOf(count), 11, WHITE, true);
                    badge.setGravity(Gravity.CENTER);
                    badge.setMinWidth(dp(19));
                    badge.setPadding(dp(4), 0, dp(4), 0);
                    badge.setBackground(round(RED, 10));
                    FrameLayout.LayoutParams room = new FrameLayout.LayoutParams(-2, dp(19), Gravity.CENTER_HORIZONTAL);
                    room.leftMargin = px - dp(8);
                    cell.addView(badge, room);
                    cell.setContentDescription(label + ", " + count);
                }
                return cell;
            }
        });
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                openApp(apps.get(position));
            }
        });
    }

    private View notes(Shelf.Card card) {
        final List<NotifyService.Note> notes = NotifyService.notes(this, card.value);
        LinearLayout box = titled(Groups.get(card.value).title + (notes.isEmpty() ? "" : " · " + notes.size()), editGroup(card.value));
        if (notes.isEmpty()) {
            boolean allowed = Apps.canReadNotifications(this);
            box.addView(hint(allowed ? R.string.no_notifications : R.string.allow_notifications,
                    allowed ? null : new Runnable() {
                        @Override
                        public void run() {
                            if (!Apps.openAccess(ShelfActivity.this))
                                Toast.makeText(ShelfActivity.this, R.string.not_installed, Toast.LENGTH_SHORT).show();
                        }
                    }), new LinearLayout.LayoutParams(-1, 0, 1));
            if (!allowed) {
                TextView blocked = (TextView) hint(R.string.notify_restricted_more, new Runnable() {
                    @Override
                    public void run() {
                        Apps.openAppInfo(ShelfActivity.this);
                    }
                });
                blocked.setTextSize(12);
                blocked.setPadding(dp(4), dp(4), dp(4), dp(8));
                box.addView(blocked, new LinearLayout.LayoutParams(-1, -2));
            }
            return box;
        }
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        list.setSelector(android.R.color.transparent);
        final boolean half = card.size == Shelf.HALF, hidden = !Look.on(this, Look.TEXTS);
        final int ink = this.ink, soft = this.soft;
        list.setAdapter(new Items(notes.size()) {
            @Override
            public View getView(int position, View old, ViewGroup parent) {
                NotifyService.Note note = notes.get(position);
                String label = Apps.label(ShelfActivity.this, note.packageName);
                boolean bank = hidden || Groups.isBank(note.packageName, label);
                LinearLayout line = row();
                line.setPadding(dp(4), dp(6), 0, dp(6));
                ImageView icon = new ImageView(ShelfActivity.this);
                icon.setImageBitmap(icon(note.packageName, null));
                line.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
                LinearLayout two = column();
                two.setPadding(dp(10), 0, dp(6), 0);
                two.addView(single(words(bank || note.title.isEmpty() ? label : note.title, 14, ink, true)));
                two.addView(single(words(bank ? getString(R.string.bank_hidden) : note.text, 13, soft, false)));
                line.addView(two, new LinearLayout.LayoutParams(0, -2, 1));
                if (note.picture != null && !bank && !half) {
                    ImageView picture = new ImageView(ShelfActivity.this);
                    picture.setImageBitmap(note.picture);
                    picture.setAdjustViewBounds(true);
                    picture.setMaxWidth(dp(80));
                    line.addView(picture, new LinearLayout.LayoutParams(-2, dp(42)));
                }
                return line;
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                NotifyService.Note note = notes.get(position);
                go(new Intent(ShelfActivity.this, OpenActivity.class).putExtra(OpenActivity.NOTE, note.key)
                        .putExtra(OpenActivity.PACKAGE, note.packageName));
            }
        });
        box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        return box;
    }

    /** One dialog for a note. A new note opens it at once, so that writing takes one tap less. */
    private void editNote(final ShelfLayout.Holder holder) {
        final EditText text = new EditText(this);
        text.setText(holder.card.value);
        text.setHint(R.string.note_write);
        text.setMinLines(4);
        text.setMaxLines(10);
        text.setGravity(Gravity.TOP);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setSelection(text.length());
        final AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.card_note).setView(text)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(Notes.isChecklist(holder.card.value) ? R.string.note_plain : R.string.note_checklist, null)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String now = text.getText().toString().trim();
                        // A list with no words in it is an empty note.
                        if (Notes.toPlain(now).trim().isEmpty()) now = "";
                        holder.card.value = now;
                        holder.card.time = System.currentTimeMillis();
                        if (now.isEmpty()) holder.card.pinned = false;
                        keep();
                        fill(holder);
                    }
                }).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        open.add(dialog);
        dialog.show();
        // The switch changes the text in place and leaves the dialog open.
        final android.widget.Button swap = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
        swap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String now = text.getText().toString();
                boolean list = Notes.isChecklist(now);
                text.setText(list ? Notes.toPlain(now) : Notes.toChecklist(now));
                text.setSelection(text.length());
                swap.setText(list ? R.string.note_checklist : R.string.note_plain);
            }
        });
    }

    private View note(final ShelfLayout.Holder holder) {
        final Shelf.Card card = holder.card;
        LinearLayout box = titled(getString(card.pinned ? R.string.pinned_note : R.string.card_note), null);
        if (Notes.isChecklist(card.value)) {
            LinearLayout list = column();
            list.setPadding(dp(4), 0, 0, 0);
            String[] lines = card.value.split("\n", -1);
            int room = card.size == Shelf.LARGE ? 14 : 5, shown = 0;
            for (int i = 0; i < lines.length && shown < room; i++) {
                final int at = i;
                String line = lines[i];
                boolean todo = line.matches("^\\[[ xX]\\]( .*)?$");
                if (!todo && line.trim().isEmpty()) continue;
                boolean done = todo && line.charAt(1) != ' ';
                String words = todo ? (done ? "\u2611 " : "\u2610 ") + (line.length() > 4 ? line.substring(4) : "") : line;
                TextView one = words(words, 15, done ? soft : ink, false);
                one.setPadding(0, dp(3), 0, dp(3));
                one.setSingleLine(true);
                one.setEllipsize(TextUtils.TruncateAt.END);
                if (done) one.setPaintFlags(one.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                if (todo) tap(one, new Runnable() {
                    @Override
                    public void run() {
                        card.value = Notes.toggle(card.value, at);
                        card.time = System.currentTimeMillis();
                        keep();
                        fill(holder);
                    }
                });
                list.addView(one, new LinearLayout.LayoutParams(-1, -2));
                shown++;
            }
            box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
            tap(box, new Runnable() {
                @Override
                public void run() {
                    editNote(holder);
                }
            });
            return box;
        }
        boolean empty = card.value.isEmpty();
        TextView text = words(empty ? getString(R.string.note_hint) : card.value, 15, empty ? soft : ink, false);
        text.setPadding(dp(4), 0, 0, 0);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setMaxLines(card.size == Shelf.LARGE ? 14 : 5);
        box.addView(text, new LinearLayout.LayoutParams(-1, 0, 1));
        tap(box, new Runnable() {
            @Override
            public void run() {
                editNote(holder);
            }
        });
        return box;
    }

    // ---- Steps

    /** Starts reading the counter, if the phone has one and the person allowed it. */
    private void startSteps() {
        if (stepWatch != null) stepWatch.start();
        Steps.schedule(this);
    }

    private void refillSteps() {
        if (dragged != null || isDestroyed()) return;
        for (ShelfLayout.Holder holder : new ArrayList<>(shelf.order))
            if (holder.card.type.equals(Shelf.STEPS)) fill(holder);
    }

    /** Asked when the person taps the card, not at the start. After two refusals Android does not ask: App info then. */
    private void askSteps() {
        if (Steps.status(this) == Steps.NO_SENSOR) return;
        if (Steps.granted(this)) {
            startSteps();
            return;
        }
        if (Steps.asked(this) && !shouldShowRequestPermissionRationale(Steps.PERMISSION)) {
            Apps.openAppInfo(this);
            return;
        }
        Steps.setAsked(this);
        try {
            requestPermissions(new String[]{Steps.PERMISSION}, ASK_STEPS);
        } catch (RuntimeException e) {
            Apps.openAppInfo(this);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != ASK_STEPS) return;
        startSteps();
        refillSteps();
        Store.changed(this);
    }

    private View steps(final ShelfLayout.Holder holder) {
        LinearLayout box = titled(getString(R.string.card_steps), null);
        int status = Steps.status(this);
        if (status == Steps.NO_SENSOR) {
            box.addView(hint(R.string.steps_none, null), new LinearLayout.LayoutParams(-1, 0, 1));
            return box;
        }
        if (status == Steps.NEEDS_PERMISSION) {
            boolean closed = Steps.asked(this) && !shouldShowRequestPermissionRationale(Steps.PERMISSION);
            box.addView(hint(closed ? R.string.steps_denied : R.string.steps_allow, new Runnable() {
                @Override
                public void run() {
                    askSteps();
                }
            }), new LinearLayout.LayoutParams(-1, 0, 1));
            return box;
        }
        int today = Steps.today(this), goal = Steps.goal(this);
        TextView count = words(Steps.format(today), holder.card.size == Shelf.HALF ? 28 : 40, ink, true);
        count.setPadding(dp(4), dp(4), 0, 0);
        box.addView(single(count));
        TextView of = words(getString(R.string.steps_of, Steps.format(goal), Steps.percent(this)), 13, soft, false);
        of.setPadding(dp(4), 0, 0, dp(10));
        box.addView(of);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress((int) Math.min(1000, today * 1000L / goal));
        bar.setProgressTintList(ColorStateList.valueOf(0xFFB08D57)); // gold, as the storage card
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(14)));
        if (holder.card.size == Shelf.LARGE) {
            // The last seven days, today on the right.
            int[] week = Steps.week(this);
            int top = goal;
            for (int day : week) top = Math.max(top, day);
            LinearLayout bars = row();
            bars.setGravity(Gravity.BOTTOM);
            bars.setPadding(0, dp(12), 0, 0);
            for (int i = 0; i < week.length; i++) {
                View one = new View(this);
                one.setBackground(round(i == week.length - 1 ? 0xFFB08D57 : 0x66B08D57, 4));
                LinearLayout.LayoutParams room = new LinearLayout.LayoutParams(0, Math.max(dp(3), dp(56) * week[i] / top), 1);
                room.setMargins(dp(2), 0, dp(2), 0);
                bars.addView(one, room);
            }
            box.addView(bars, new LinearLayout.LayoutParams(-1, dp(68)));
        }
        tap(box, new Runnable() {
            @Override
            public void run() {
                Steps.chooseGoal(ShelfActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        refillSteps();
                    }
                });
            }
        });
        return box;
    }

    private View clock(Shelf.Card card) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("H:mm");
        time.setTextSize(card.size == Shelf.HALF ? 40 : 64);
        time.setTextColor(ink);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, d MMM");
        date.setFormat24Hour("EEE, d MMM");
        date.setTextSize(15);
        date.setTextColor(soft);
        box.addView(time, new LinearLayout.LayoutParams(-2, -2));
        box.addView(date, new LinearLayout.LayoutParams(-2, -2));
        tap(box, new Runnable() {
            @Override
            public void run() {
                go(new Intent("android.intent.action.SHOW_ALARMS"));
            }
        });
        return box;
    }

    private View storage() {
        long total = 0, free = 0;
        try {
            StatFs disk = new StatFs(Environment.getDataDirectory().getPath());
            total = disk.getTotalBytes();
            free = disk.getAvailableBytes();
        } catch (RuntimeException e) {
            // The disk cannot be read right now: the card shows nothing rather than a wrong number.
        }
        LinearLayout box = titled(getString(R.string.card_storage), null);
        TextView left = words(Formatter.formatShortFileSize(this, free), 26, ink, true);
        left.setPadding(dp(4), dp(4), 0, 0);
        box.addView(single(left));
        TextView of = words(getString(R.string.storage_free), 13, soft, false);
        of.setPadding(dp(4), 0, 0, dp(12));
        box.addView(of);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress(total > 0 ? (int) ((total - free) * 1000 / total) : 0);
        bar.setProgressTintList(ColorStateList.valueOf(0xFFB08D57));
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(14)));
        tap(box, new Runnable() {
            @Override
            public void run() {
                go(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
            }
        });
        return box;
    }

    private View hint(int text, Runnable open) {
        TextView hint = words(getString(text), 14, soft, false);
        hint.setGravity(Gravity.CENTER);
        if (open != null) tap(hint, open);
        return hint;
    }

    // ---- Arranging

    private void edit(boolean on) {
        editing = on;
        plus.setText(on ? "✓" : "+");
        plus.setContentDescription(getString(on ? R.string.finish : R.string.shelf_add));
        for (ShelfLayout.Holder holder : shelf.order) {
            View old = holder.findViewWithTag("tools");
            if (old != null) holder.removeView(old);
            if (on) holder.addView(tools(holder), new FrameLayout.LayoutParams(-1, -1));
        }
        if (on) Toast.makeText(this, R.string.shelf_help, Toast.LENGTH_LONG).show();
    }

    /** Lies over a card, so that the card itself takes no tap meanwhile. */
    private View tools(final ShelfLayout.Holder holder) {
        FrameLayout cover = new FrameLayout(this);
        cover.setTag("tools");
        cover.setBackgroundColor(0xB3F6F5F2);
        cover.setClickable(true);
        key(cover, "✕", R.string.card_remove, Gravity.TOP | Gravity.START, new Runnable() {
            @Override
            public void run() {
                remove(holder);
            }
        });
        key(cover, "⤢", R.string.card_size, Gravity.TOP | Gravity.END, new Runnable() {
            @Override
            public void run() {
                resize(holder, (holder.card.size + 1) % 3);
            }
        });
        key(cover, "‹", R.string.card_back, Gravity.BOTTOM | Gravity.START, new Runnable() {
            @Override
            public void run() {
                shelf.step(holder, -1);
                keep();
            }
        });
        key(cover, "›", R.string.card_next, Gravity.BOTTOM | Gravity.END, new Runnable() {
            @Override
            public void run() {
                shelf.step(holder, 1);
                keep();
            }
        });
        key(cover, "◐", R.string.card_color, Gravity.CENTER, new Runnable() {
            @Override
            public void run() {
                recolor(holder, (holder.card.tone + 1) % Shelf.TONES.length);
            }
        });
        return cover;
    }

    private void key(FrameLayout cover, String sign, int says, int where, Runnable what) {
        TextView key = words(sign, 20, WHITE, true);
        key.setGravity(Gravity.CENTER);
        key.setBackground(round(Ui.INK, 22));
        key.setContentDescription(getString(says));
        FrameLayout.LayoutParams room = new FrameLayout.LayoutParams(dp(44), dp(44), where);
        room.setMargins(dp(8), dp(8), dp(8), dp(8));
        cover.addView(key, room);
        tap(key, what);
    }

    private void resize(ShelfLayout.Holder holder, int size) {
        holder.card.size = size;
        if (!holder.card.type.equals(Shelf.WIDGET)) fill(holder);
        shelf.requestLayout();
        keep();
    }

    private void recolor(ShelfLayout.Holder holder, int tone) {
        holder.card.tone = tone;
        if (holder.card.type.equals(Shelf.WIDGET)) dress(holder);
        else fill(holder);
        keep();
    }

    private void forget(ShelfLayout.Holder holder) {
        if (holder.card.type.equals(Shelf.WIDGET) && widgetId(holder.card) >= 0) host.deleteAppWidgetId(widgetId(holder.card));
        shelf.remove(holder);
    }

    private void remove(final ShelfLayout.Holder holder) {
        Runnable now = new Runnable() {
            @Override
            public void run() {
                forget(holder);
                keep();
            }
        };
        if (!holder.card.type.equals(Shelf.NOTE) || holder.card.value.isEmpty()) {
            now.run();
            return;
        }
        // Words that the person wrote are gone for good: ask first.
        List<Ui.Choice> sure = new ArrayList<>();
        sure.add(new Ui.Choice(getString(R.string.card_remove), RED, false, now));
        sure.add(new Ui.Choice(getString(R.string.cancel), Ui.INK, false, new Runnable() {
            @Override
            public void run() {
            }
        }));
        Ui.sheet(this, getString(R.string.note_ask), sure);
    }

    /** A hold lifts the card. Dragged, it moves. Let go where it was, it shows its menu. */
    @SuppressWarnings("deprecation")
    private void lift(ShelfLayout.Holder holder) {
        if (dragged != null) return;
        dragged = holder;
        over = holder;
        moved = false;
        dragX = -1;
        bin.setBackground(round(Ui.INK, 24));
        bin.setVisibility(View.VISIBLE); // before the drag starts, or it would not be told of it
        if (holder.startDrag(ClipData.newPlainText("card", ""), new View.DragShadowBuilder(holder), holder, 0)) {
            holder.setAlpha(0.3f);
        } else {
            dragged = null;
            bin.setVisibility(View.GONE);
            options(holder);
        }
    }

    private void options(final ShelfLayout.Holder holder) {
        final Shelf.Card card = holder.card;
        List<Ui.Choice> choices = new ArrayList<>();
        if (card.type.equals(Shelf.NOTE))
            choices.add(new Ui.Choice(getString(R.string.card_edit), Ui.INK, false, new Runnable() {
                @Override
                public void run() {
                    editNote(holder);
                }
            }));
        choices.add(new Ui.Choice(getString(R.string.card_move), Ui.INK, false, new Runnable() {
            @Override
            public void run() {
                edit(true);
            }
        }));
        choices.add(new Ui.Choice(getString(R.string.card_size), Ui.INK, false, new Runnable() {
            @Override
            public void run() {
                int[] names = {R.string.half, R.string.wide, R.string.large};
                List<Ui.Choice> sizes = new ArrayList<>();
                for (int i = 0; i < names.length; i++) {
                    final int size = i;
                    sizes.add(new Ui.Choice(getString(names[i]), Ui.INK, i == card.size, new Runnable() {
                        @Override
                        public void run() {
                            resize(holder, size);
                        }
                    }));
                }
                Ui.sheet(ShelfActivity.this, getString(R.string.card_size), sizes);
            }
        }));
        choices.add(new Ui.Choice(getString(R.string.card_color), Ui.INK, false, new Runnable() {
            @Override
            public void run() {
                String[] names = getResources().getStringArray(R.array.tones);
                List<Ui.Choice> tones = new ArrayList<>();
                for (int i = 0; i < names.length; i++) {
                    final int tone = i;
                    tones.add(new Ui.Choice(names[i], Ui.INK, i == card.tone, new Runnable() {
                        @Override
                        public void run() {
                            recolor(holder, tone);
                        }
                    }));
                }
                Ui.sheet(ShelfActivity.this, getString(R.string.card_color), tones);
            }
        }));
        if (card.type.equals(Shelf.GROUP) || card.type.equals(Shelf.NOTES))
            choices.add(new Ui.Choice(getString(card.value.equals(Groups.FREQUENT) ? R.string.frequent_pin : R.string.card_apps),
                    Ui.INK, false, editGroup(card.value)));
        if (card.type.equals(Shelf.GROUP) && card.value.equals(Groups.FREQUENT)) {
            choices.add(new Ui.Choice(getString(R.string.frequent_hide), Ui.INK, false, new Runnable() {
                @Override
                public void run() {
                    hideFrequent();
                }
            }));
            if (!Usage.hidden(this).isEmpty())
                choices.add(new Ui.Choice(getString(R.string.frequent_show), Ui.INK, false, new Runnable() {
                    @Override
                    public void run() {
                        Usage.showAll(ShelfActivity.this);
                        refill();
                    }
                }));
        }
        // Banking never shows notifications on the shelf, so it has no other view.
        if ((card.type.equals(Shelf.GROUP) || card.type.equals(Shelf.NOTES)) && !card.value.equals(Groups.BANKING))
            choices.add(new Ui.Choice(getString(R.string.card_view), Ui.INK, false, new Runnable() {
                @Override
                public void run() {
                    List<Ui.Choice> views = new ArrayList<>();
                    views.add(new Ui.Choice(getString(R.string.view_apps), Ui.INK, card.type.equals(Shelf.GROUP), view(holder, Shelf.GROUP)));
                    views.add(new Ui.Choice(getString(R.string.view_notes), Ui.INK, card.type.equals(Shelf.NOTES), view(holder, Shelf.NOTES)));
                    Ui.sheet(ShelfActivity.this, getString(R.string.card_view), views);
                }
            }));
        if (card.type.equals(Shelf.NOTE) && !card.value.isEmpty())
            choices.add(new Ui.Choice(getString(card.pinned ? R.string.card_unpin : R.string.card_pin), Ui.INK, card.pinned, new Runnable() {
                @Override
                public void run() {
                    card.pinned = !card.pinned;
                    card.time = System.currentTimeMillis();
                    if (card.pinned) shelf.move(holder, 0); // a pinned note stands first on the shelf
                    fill(holder);
                    keep();
                }
            }));
        choices.add(new Ui.Choice(getString(R.string.card_remove), RED, false, new Runnable() {
            @Override
            public void run() {
                remove(holder);
            }
        }));
        Ui.sheet(this, title(card), choices);
    }

    /** The same group, shown as its apps or as its notifications. */
    private Runnable view(final ShelfLayout.Holder holder, final String type) {
        return new Runnable() {
            @Override
            public void run() {
                if (holder.card.type.equals(type)) return;
                holder.card.type = type;
                // A list of notifications needs the width.
                if (type.equals(Shelf.NOTES) && holder.card.size == Shelf.HALF) holder.card.size = Shelf.WIDE;
                fill(holder);
                shelf.requestLayout();
                keep();
            }
        };
    }

    // ---- Sections: show, hide and order, as a list

    private void sections() {
        open.add(Arranger.show(this, new Arranger.Host() {
            @Override
            public List<Shelf.Card> cards() {
                List<Shelf.Card> cards = new ArrayList<>();
                for (ShelfLayout.Holder holder : shelf.order) cards.add(holder.card);
                return cards;
            }

            @Override
            public String title(Shelf.Card card) {
                switch (card.type) {
                    case Shelf.GROUP:
                        return Groups.get(card.value).title + " · " + getString(R.string.view_apps);
                    case Shelf.NOTES:
                        return Groups.get(card.value).title + " · " + getString(R.string.view_notes);
                    case Shelf.NOTE:
                        String first = card.value.trim().split("\\n")[0];
                        return first.isEmpty() ? getString(R.string.card_note) : getString(R.string.card_note) + " · " + first;
                    default:
                        return ShelfActivity.this.title(card);
                }
            }

            @Override
            public void move(Shelf.Card card, int to) {
                for (ShelfLayout.Holder holder : shelf.order)
                    if (holder.card == card) {
                        shelf.move(holder, to);
                        break;
                    }
                keep();
            }

            @Override
            public void hide(Shelf.Card card, boolean hidden) {
                for (ShelfLayout.Holder holder : shelf.order)
                    if (holder.card == card) {
                        shelf.setHidden(holder, hidden);
                        break;
                    }
                keep();
            }
        }));
    }

    private String title(Shelf.Card card) {
        switch (card.type) {
            case Shelf.WIDGET:
                AppWidgetProviderInfo info = widgetId(card) < 0 ? null : manager.getAppWidgetInfo(widgetId(card));
                return info == null ? getString(R.string.widget_gone) : info.loadLabel(getPackageManager());
            case Shelf.NOTE:
                return getString(R.string.card_note);
            case Shelf.CLOCK:
                return getString(R.string.card_clock);
            case Shelf.STEPS:
                return getString(R.string.card_steps);
            case Shelf.STORAGE:
                return getString(R.string.card_storage);
            default:
                return Groups.get(card.value).title;
        }
    }

    /** The target for a card that shall go. */
    private boolean binning(DragEvent event) {
        if (dragged == null) return false;
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_ENTERED) {
            moved = true;
            bin.setBackground(round(RED, 24));
        } else if (action == DragEvent.ACTION_DRAG_EXITED) {
            bin.setBackground(round(Ui.INK, 24));
        } else if (action == DragEvent.ACTION_DROP) {
            final ShelfLayout.Holder gone = dragged;
            gone.post(new Runnable() {
                @Override
                public void run() {
                    remove(gone); // after the drag has ended
                }
            });
        }
        return true;
    }

    private boolean dragging(DragEvent event) {
        if (dragged == null) return false;
        if (event.getAction() == DragEvent.ACTION_DRAG_LOCATION) {
            if (dragX < 0) {
                dragX = event.getX();
                dragY = event.getY();
            }
            if (Math.hypot(event.getX() - dragX, event.getY() - dragY) > dp(14)) moved = true;
            if (!moved) return true;
            float seen = event.getY() - scroll.getScrollY();
            if (seen < dp(90)) scroll.scrollBy(0, -dp(14));
            else if (seen > scroll.getHeight() - dp(150)) scroll.scrollBy(0, dp(14));
            ShelfLayout.Holder now = shelf.at(event.getX(), event.getY());
            // Once per card, or two cards of unlike size would swap to and fro under the finger.
            if (now != null && now != over) {
                over = now;
                if (now != dragged) shelf.move(dragged, shelf.order.indexOf(now));
            }
        } else if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) {
            ShelfLayout.Holder put = dragged;
            put.setAlpha(1);
            dragged = null;
            over = null;
            bin.setVisibility(View.GONE);
            keep();
            if (!moved && !editing) options(put);
        }
        return true;
    }

    private void keep() {
        List<Shelf.Card> cards = new ArrayList<>();
        for (ShelfLayout.Holder holder : shelf.order) cards.add(holder.card);
        Shelf.save(this, cards);
    }

    // ---- Adding

    private abstract static class Entry {
        final String title;
        final String more;
        final Drawable icon;

        Entry(String title, String more, Drawable icon) {
            this.title = title;
            this.more = more;
            this.icon = icon;
        }

        abstract void take();
    }

    private void choose() {
        List<Entry> entries = new ArrayList<>();
        Drawable own = getDrawable(R.mipmap.ic_launcher);
        entries.add(new Entry(getString(R.string.other_widgets), getString(R.string.other_widgets_more), getDrawable(android.R.drawable.ic_menu_add)) {
            @Override
            void take() {
                chooseApp();
            }
        });
        entries.add(new Entry(getString(R.string.shelf_groups), getString(R.string.shelf_groups_more),
                getDrawable(android.R.drawable.ic_menu_sort_by_size)) {
            @Override
            void take() {
                sections();
            }
        });
        for (final Groups.Group group : Groups.ALL) {
            entries.add(card(group.title, getString(R.string.view_apps), own, Shelf.GROUP, group.id, Shelf.HALF));
            if (!group.id.equals(Groups.BANKING))
                entries.add(card(group.title, getString(R.string.view_notes), own, Shelf.NOTES, group.id, Shelf.WIDE));
        }
        entries.add(card(getString(R.string.card_note), null, own, Shelf.NOTE, "", Shelf.HALF));
        entries.add(card(getString(R.string.card_clock), null, own, Shelf.CLOCK, "", Shelf.HALF));
        entries.add(card(getString(R.string.card_storage), null, own, Shelf.STORAGE, "", Shelf.HALF));
        entries.add(card(getString(R.string.card_steps), null, own, Shelf.STEPS, "", Shelf.HALF));
        list(getString(R.string.shelf_add), entries);
    }

    private Entry card(String title, String more, Drawable icon, final String type, final String value, final int size) {
        return new Entry(title, more, icon) {
            @Override
            void take() {
                place(new Shelf.Card(type, value, size, 0));
            }
        };
    }

    private void place(Shelf.Card card) {
        put(card);
        keep();
        if (card.type.equals(Shelf.NOTE))
            for (ShelfLayout.Holder holder : shelf.order) if (holder.card == card) editNote(holder);
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    /** The apps that have widgets, by name. */
    private void chooseApp() {
        Map<String, List<AppWidgetProviderInfo>> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (AppWidgetProviderInfo info : manager.getInstalledProviders()) {
            if (info.provider.getPackageName().equals(getPackageName())) continue;
            String label = Apps.label(this, info.provider.getPackageName());
            if (!apps.containsKey(label)) apps.put(label, new ArrayList<AppWidgetProviderInfo>());
            apps.get(label).add(info);
        }
        List<Entry> entries = new ArrayList<>();
        for (final Map.Entry<String, List<AppWidgetProviderInfo>> app : apps.entrySet()) {
            Drawable icon;
            try {
                icon = getPackageManager().getApplicationIcon(app.getValue().get(0).provider.getPackageName());
            } catch (Exception e) {
                icon = null;
            }
            entries.add(new Entry(app.getKey(), getString(R.string.widget_count, app.getValue().size()), icon) {
                @Override
                void take() {
                    chooseWidget(app.getKey(), app.getValue());
                }
            });
        }
        list(getString(R.string.other_widgets), entries);
    }

    private void chooseWidget(String app, List<AppWidgetProviderInfo> widgets) {
        List<Entry> entries = new ArrayList<>();
        for (final AppWidgetProviderInfo info : widgets) {
            Drawable picture = null;
            try {
                picture = info.loadPreviewImage(this, 0);
                if (picture == null) picture = info.loadIcon(this, 0);
            } catch (RuntimeException e) {
                // No picture then.
            }
            entries.add(new Entry(info.loadLabel(getPackageManager()), null, picture) {
                @Override
                void take() {
                    bind(info);
                }
            });
        }
        list(app, entries);
    }

    private void list(String title, final List<Entry> entries) {
        ListView list = new ListView(this);
        list.setDivider(null);
        final AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(list).setNegativeButton(R.string.cancel, null).create();
        list.setAdapter(new Items(entries.size()) {
            @Override
            public View getView(int position, View old, ViewGroup parent) {
                Entry entry = entries.get(position);
                LinearLayout line = row();
                line.setMinimumHeight(dp(64));
                line.setPadding(dp(20), dp(6), dp(20), dp(6));
                ImageView icon = new ImageView(ShelfActivity.this);
                icon.setImageDrawable(entry.icon);
                line.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
                LinearLayout two = column();
                two.setPadding(dp(16), 0, 0, 0);
                int ink = getColor(R.color.ink), soft = getColor(R.color.soft);
                two.addView(words(entry.title, 16, ink, true));
                if (entry.more != null) two.addView(words(entry.more, 13, soft, false));
                line.addView(two, new LinearLayout.LayoutParams(0, -2, 1));
                return line;
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                dialog.dismiss();
                entries.get(position).take();
            }
        });
        dialog.show();
    }

    private void bind(AppWidgetProviderInfo info) {
        pending = host.allocateAppWidgetId();
        boolean bound;
        try {
            bound = manager.bindAppWidgetIdIfAllowed(pending, info.provider);
        } catch (RuntimeException e) {
            bound = false;
        }
        if (bound) {
            configure();
            return;
        }
        // Android itself asks the person once whether this app may show widgets.
        try {
            startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), BIND);
        } catch (RuntimeException e) {
            drop();
        }
    }

    private void configure() {
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(pending);
        if (info == null) {
            drop();
            return;
        }
        if (info.configure != null && !optional(info)) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, pending, 0, CONFIGURE, null);
                return;
            } catch (RuntimeException e) {
                // Its settings do not open from here: show it as it is.
            }
        }
        finishWidget();
    }

    /** Since API 28 a widget can say that it works with no settings. */
    private static boolean optional(AppWidgetProviderInfo info) {
        try {
            return (AppWidgetProviderInfo.class.getField("widgetFeatures").getInt(info) & 4) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != BIND && request != CONFIGURE || pending == NO_ID) return;
        if (result != RESULT_OK) drop();
        else if (request == BIND) configure();
        else finishWidget();
    }

    private void finishWidget() {
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(pending);
        int size = Shelf.HALF;
        if (info != null) {
            float density = getResources().getDisplayMetrics().density;
            if (info.minHeight / density > 200) size = Shelf.LARGE;
            else if (info.minWidth / density > 190) size = Shelf.WIDE;
        }
        Shelf.Card card = new Shelf.Card(Shelf.WIDGET, String.valueOf(pending), size, 0);
        pending = NO_ID;
        place(card);
    }

    private void drop() {
        if (pending != NO_ID) host.deleteAppWidgetId(pending);
        pending = NO_ID;
        Toast.makeText(this, R.string.widget_failed, Toast.LENGTH_LONG).show();
    }

    // ---- Small helpers

    private abstract static class Items extends BaseAdapter {
        private final int count;

        Items(int count) {
            this.count = count;
        }

        @Override
        public int getCount() {
            return count;
        }

        @Override
        public Object getItem(int position) {
            return position;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }
    }

    private Bitmap icon(String packageName, ComponentName app) {
        String key = app == null ? packageName : app.flattenToString();
        Bitmap icon = icons.get(key);
        if (icon == null) icons.put(key, icon = Apps.icon(this, packageName, app, 48));
        return icon;
    }

    private void go(Intent intent) {
        try {
            startActivity(intent);
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.not_installed, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout row() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView words(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private static TextView single(TextView view) {
        view.setMaxLines(1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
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
