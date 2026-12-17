package com.tulsigroups.apphub;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Adds a widget (group, view, size), or changes the one whose settings key was tapped. */
public class MainActivity extends Activity {
    static final String GROUP = "group";

    private final List<Apps.App> all = new ArrayList<>();
    private final List<Apps.App> shown = new ArrayList<>();
    private final Rows rows = new Rows();
    private List<String> picked = new ArrayList<>();
    private String search = "";
    private int widget;
    private String group = Groups.SOCIAL;
    private String view = Groups.MIX;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        Ui.bars(this, Ui.WHITE);

        ListView list = (ListView) findViewById(R.id.list);
        list.setAdapter(rows);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View row, int position, long id) {
                String app = shown.get(position).id();
                if (!picked.remove(app)) picked.add(app);
                changed(false);
            }
        });
        tap(R.id.allow, new Runnable() {
            @Override
            public void run() {
                allow();
            }
        });
        tap(R.id.info, new Runnable() {
            @Override
            public void run() {
                show(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            }
        });
        tap(R.id.pin, new Runnable() {
            @Override
            public void run() {
                if (widget != AppWidgetManager.INVALID_APPWIDGET_ID) finish();
                else if (!pin()) Toast.makeText(MainActivity.this, R.string.pin_failed, Toast.LENGTH_LONG).show();
            }
        });
        ((EditText) findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                search = s.toString().trim().toLowerCase(Locale.ROOT);
                filter();
            }
        });

        List<String> titles = new ArrayList<>();
        for (Groups.Group one : Groups.ALL) titles.add(one.title);
        fill(R.id.group, titles, new Choice() {
            @Override
            public void take(int position) {
                String chosen = Groups.ALL.get(position).id;
                if (chosen.equals(group)) return;
                group = chosen;
                view = Groups.usualView(group);
                spinner(R.id.view).setSelection(Arrays.asList(Groups.VIEWS).indexOf(view));
                picked = Apps.picked(MainActivity.this, group);
                filter();
                keep();
            }
        });
        fill(R.id.view, Arrays.asList(getString(R.string.view_mix), getString(R.string.view_apps), getString(R.string.view_notes)), new Choice() {
            @Override
            public void take(int position) {
                if (Groups.VIEWS[position].equals(view)) return;
                view = Groups.VIEWS[position];
                keep();
            }
        });
        fill(R.id.size, Arrays.asList(getString(R.string.size_small), getString(R.string.size_medium),
                getString(R.string.size_large), getString(R.string.size_full)), null);
        spinner(R.id.size).setSelection(Store.lastSizeIndex(this));
        open(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        open(intent);
    }

    private void open(Intent intent) {
        widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        boolean editing = widget != AppWidgetManager.INVALID_APPWIDGET_ID;
        if (editing) {
            // If the launcher opened this while it places a widget, any way out of here keeps the widget.
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget));
            String[] shows = Groups.of(this, widget);
            group = shows[0];
            view = shows[1];
        } else if (intent.getStringExtra(GROUP) != null) {
            group = Groups.get(intent.getStringExtra(GROUP)).id;
            view = Groups.usualView(group);
        }
        picked = Apps.picked(this, group);
        spinner(R.id.group).setSelection(Groups.ALL.indexOf(Groups.get(group)));
        spinner(R.id.view).setSelection(Math.max(0, Arrays.asList(Groups.VIEWS).indexOf(view)));
        findViewById(R.id.size_row).setVisibility(editing ? View.GONE : View.VISIBLE);
        ((Button) findViewById(R.id.pin)).setText(editing ? R.string.finish : R.string.add_widget);
        filter();
    }

    @Override
    protected void onResume() {
        super.onResume();
        findViewById(R.id.setup).setVisibility(Apps.canReadNotifications(this) ? View.GONE : View.VISIBLE);
        NotifyService.reconnect(this);
        HubWidget.refresh(this);
        load();
    }

    /** Reads labels and icons off the main thread. */
    private void load() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Apps.App> apps = Apps.installed(getApplicationContext());
                for (Apps.App app : apps)
                    app.icon = Apps.icon(getApplicationContext(), app.component.getPackageName(), app.component, 40);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        all.clear();
                        all.addAll(apps);
                        filter();
                    }
                });
            }
        }).start();
    }

    /** The picked apps first, in their order, then the others by name. */
    private void filter() {
        shown.clear();
        for (String id : picked) for (Apps.App app : all) if (app.id().equals(id) && fits(app)) shown.add(app);
        for (Apps.App app : all) if (!picked.contains(app.id()) && fits(app)) shown.add(app);
        rows.notifyDataSetChanged();
    }

    private boolean fits(Apps.App app) {
        return search.isEmpty() || app.label.toLowerCase(Locale.ROOT).contains(search);
    }

    private void changed(boolean sort) {
        Apps.save(this, group, picked);
        // A tick leaves the rows where they are. They are sorted at the next visit, or by the arrow.
        if (sort) filter();
        else rows.notifyDataSetChanged();
        HubWidget.refresh(this);
    }

    /** Saves group and view of the widget that is being changed. */
    private void keep() {
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) return;
        Groups.set(this, widget, group, view);
        HubWidget.refresh(this);
    }

    private void allow() {
        try {
            // The page of this app alone, since Android 11.
            startActivity(new Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
                    .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME",
                            new ComponentName(this, NotifyService.class).flattenToString()));
        } catch (RuntimeException e) {
            show(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        }
    }

    private void show(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private boolean pin() {
        HubWidget.refresh(this); // the widgets that stand there take their own choice first
        Groups.setNext(this, group, view);
        Store.setLastSize(this, spinner(R.id.size).getSelectedItemPosition());
        try {
            // Public since API 26, by reflection so that the project also builds with the SDK 23.
            Object asked = AppWidgetManager.class
                    .getMethod("requestPinAppWidget", ComponentName.class, Bundle.class, PendingIntent.class)
                    .invoke(AppWidgetManager.getInstance(this),
                            new ComponentName(this, HubWidget.SIZES[spinner(R.id.size).getSelectedItemPosition()]), null, null);
            return Boolean.TRUE.equals(asked);
        } catch (Exception e) {
            return false;
        }
    }

    private interface Choice {
        void take(int position);
    }

    private Spinner spinner(int id) {
        return (Spinner) findViewById(id);
    }

    private void fill(int id, List<String> words, final Choice choice) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, words);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner(id).setAdapter(adapter);
        if (choice == null) return;
        spinner(id).setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View row, int position, long rowId) {
                choice.take(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void tap(int id, final Runnable what) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View tapped) {
                what.run();
            }
        });
    }

    private final class Rows extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View old, ViewGroup parent) {
            View row = old != null ? old : getLayoutInflater().inflate(R.layout.row, parent, false);
            final Apps.App app = shown.get(position);
            final int place = picked.indexOf(app.id());
            ((ImageView) row.findViewById(R.id.icon)).setImageBitmap(app.icon);
            ((TextView) row.findViewById(R.id.name)).setText(app.label);
            ((CheckBox) row.findViewById(R.id.check)).setChecked(place >= 0);
            View up = row.findViewById(R.id.up);
            up.setVisibility(place > 0 ? View.VISIBLE : View.INVISIBLE);
            up.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View tapped) {
                    int from = picked.indexOf(app.id());
                    if (from < 1) return;
                    picked.add(from - 1, picked.remove(from));
                    changed(true);
                }
            });
            return row;
        }
    }
}
