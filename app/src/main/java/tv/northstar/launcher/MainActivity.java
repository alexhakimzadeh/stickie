package tv.northstar.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.GridLayout;
import java.util.TimeZone;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String AMAZON_HOME = "com.amazon.tv.launcher/.ui.HomeActivity_vNext";
    private static final String PREFS = "launcher_preferences";
    private static final String FAVORITES = "favorite_components";
    private static final String WEATHER_LOCATION = "weather_location";
    private static final long WEATHER_REFRESH_MS = 30 * 60 * 1000L;
    private static final int TEXT = Color.rgb(239, 239, 236);
    private static final int MUTED = Color.rgb(155, 163, 172);
    private final Handler clockHandler = new Handler();
    private final List<Launchable> apps = new ArrayList<>();
    private final Set<String> favorites = new LinkedHashSet<>();
    private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private LinearLayout favoriteRow;
    private LinearLayout appGrid;
    private TextView timeView;
    private TextView dateView;
    private TextView emptyFavorites;
    private TextView weatherPlace;
    private TextView weatherTemperature;
    private TextView weatherCondition;
    private TextView weatherDetails;
    private LinearLayout content;
    private String focusKey;
    private String timeZone;
    private String weatherLocation;
    private HorizontalScrollView appRail;
    private TextView focusedTitle;
    private TextView focusedSubtitle;
    private TextView settingsButton;
    private LinearLayout railView;
    private boolean active;
    private final Runnable backgroundFrame = new Runnable() {
        @Override public void run() {
            if (!active || root == null || !getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("animate_background", true)) return;
            root.invalidate();
            clockHandler.postDelayed(this, 66);
        }
    };
    private String page = "home";
    private boolean weatherVisible;
    private long lastWeatherRefresh;
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            Date now = new Date();
            timeView.setText(clockTime(now));
            SimpleDateFormat date = new SimpleDateFormat("EEE, MMM d", Locale.getDefault());
            date.setTimeZone(TimeZone.getTimeZone(timeZone));
            dateView.setText(date.format(now));
            clockHandler.postDelayed(this, 30_000L);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        String savedFavorites = getSharedPreferences(PREFS, MODE_PRIVATE).getString(FAVORITES, "");
        if (!savedFavorites.isEmpty()) {
            for (String item : savedFavorites.split("\\n")) if (!item.isEmpty()) favorites.add(item);
        }
        timeZone = getSharedPreferences(PREFS, MODE_PRIVATE).getString("time_zone", "America/Chicago");
        weatherVisible = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("weather_visible", true);
        weatherLocation = getSharedPreferences(PREFS, MODE_PRIVATE).getString(WEATHER_LOCATION, getString(R.string.weather_location_default));
        buildShell();
        refreshApps();
        refreshWeather(false);
    }

    @Override protected void onResume() {
        super.onResume();
        active = true; clockHandler.removeCallbacks(backgroundFrame); clockHandler.post(backgroundFrame);
        if (timeView != null) clockHandler.post(clockTick);
        if (appGrid != null) refreshApps();
        refreshWeather(false);
    }

    @Override protected void onPause() {
        active = false; clockHandler.removeCallbacks(backgroundFrame);
        clockHandler.removeCallbacks(clockTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        weatherExecutor.shutdownNow();
        super.onDestroy();
    }

    private String clockTime(Date now) {
        DateFormat clock = DateFormat.getTimeInstance(DateFormat.SHORT);
        clock.setTimeZone(TimeZone.getTimeZone(timeZone));
        return clock.format(now);
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(25), dp(48), dp(20));
        updateBackdrop();
        setContentView(root);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = label("stickie", 27, TEXT, true);
        brand.setLetterSpacing(-0.055f);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        weatherTemperature = label("—°", 17, TEXT, true);
        weatherCondition = label("", 11, MUTED, false);
        weatherPlace = label("", 9, MUTED, false);
        weatherDetails = label("", 9, MUTED, false);
        top.addView(weatherTemperature);
        weatherTemperature.setVisibility(weatherVisible ? View.VISIBLE : View.GONE);
        TextView separator = label("   ·   ", 15, MUTED, false);
        top.addView(separator);
        separator.setVisibility(weatherVisible ? View.VISIBLE : View.GONE);
        timeView = label("", 17, TEXT, true);
        top.addView(timeView);
        dateView = label("", 11, MUTED, false);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(-2, -2);
        dateLp.leftMargin = dp(12);
        top.addView(dateView, dateLp);
        TextView settings = action("⚙", this::showSettings);
        settingsButton = settings;
        settings.setContentDescription("Settings");
        View.OnFocusChangeListener settingsFocus = settings.getOnFocusChangeListener();
        settings.setOnFocusChangeListener((v, focused) -> {
            settingsFocus.onFocusChange(v, focused);
            if (page.equals("home") && focused && focusedTitle != null) focusedTitle.animate().alpha(0f).setDuration(100).start();
        });
        settings.setOnKeyListener((v, key, event) -> {
            if (key == KeyEvent.KEYCODE_DPAD_DOWN && event.getAction() == KeyEvent.ACTION_DOWN && page.equals("home") && railView != null && railView.getChildCount() > 0) {
                View target = focusKey == null ? null : railView.findViewWithTag(focusKey);
                (target != null ? target : railView.getChildAt(0)).requestFocus(); return true;
            }
            return false;
        });
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(dp(46), dp(42));
        settingsLp.leftMargin = dp(16);
        top.addView(settings, settingsLp);
        root.addView(top, new LinearLayout.LayoutParams(-1, dp(50)));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(-1, 0, 1);
        contentLp.topMargin = dp(32);
        root.addView(content, contentLp);
        favoriteRow = new LinearLayout(this);
        emptyFavorites = label("", 12, MUTED, false);
        appGrid = new LinearLayout(this);
    }

    private TextView action(String text, Runnable run) {
        TextView button = label(text, 15, TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setFocusable(true);
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        button.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(focused ? focusBackground(true) : null);
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(150).start();
        });
        button.setOnClickListener(v -> run.run());
        return button;
    }

    private void showHome() {
        page = "home";
        content.removeAllViews();
        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.BOTTOM);
        stage.setClipChildren(false); stage.setClipToPadding(false);
        content.addView(stage, new LinearLayout.LayoutParams(-1, -1));
        Map<String, Launchable> byId = new HashMap<>();
        for (Launchable app : apps) byId.put(app.component.flattenToString(), app);
        List<Launchable> selected = new ArrayList<>();
        for (String id : favorites) {
            Launchable app = byId.get(id);
            if (app != null) selected.add(app);
        }
        if (selected.isEmpty()) {
            LinearLayout empty = new LinearLayout(this); empty.setGravity(Gravity.CENTER); empty.setOrientation(LinearLayout.VERTICAL);
            TextView select = action("Choose apps  →", this::showManageApps);
            empty.addView(select, new LinearLayout.LayoutParams(-2, dp(55)));
            content.removeAllViews(); content.addView(empty, new LinearLayout.LayoutParams(-1, -1)); select.requestFocus(); return;
        }
        focusedSubtitle = label("", 10, Color.rgb(179, 202, 207), true);
        focusedSubtitle.setLetterSpacing(0.14f);
        stage.addView(focusedSubtitle);
        focusedTitle = label("", 33, TEXT, true);
        focusedTitle.setLetterSpacing(-0.025f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, dp(56));
        titleLp.topMargin = dp(5); stage.addView(focusedTitle, titleLp);
        appRail = new HorizontalScrollView(this);
        appRail.setHorizontalScrollBarEnabled(false); appRail.setFillViewport(false);
        appRail.setClipChildren(false); appRail.setClipToPadding(false);
        appRail.setSmoothScrollingEnabled(true);
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.HORIZONTAL); rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.setClipChildren(false); rail.setClipToPadding(false);
        rail.setPadding(dp(14), dp(20), dp(70), dp(22));
        railView = rail;
        appRail.addView(rail);
        LinearLayout.LayoutParams railLp = new LinearLayout.LayoutParams(-1, dp(166));
        railLp.bottomMargin = dp(28); stage.addView(appRail, railLp);
        for (Launchable app : selected) {
            View card = appCard(app, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(174), dp(108)); lp.rightMargin = dp(18);
            rail.addView(card, lp);
        }
        View target = focusKey == null ? null : rail.findViewWithTag(focusKey);
        if (target == null) target = rail.getChildAt(0);
        View initialTarget = target;
        initialTarget.post(() -> { if (page.equals("home")) initialTarget.requestFocus(); });
    }

    private void showSettings() {
        page = "settings";
        content.removeAllViews();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(label("Settings", 25, TEXT, true));
        addSetting(panel, "Manage apps", this::showManageApps);
        addSetting(panel, "Reorder apps", this::showReorderApps);
        addSetting(panel, "Appearance", this::showAppearance);
        addSetting(panel, "Weather location", this::showWeatherLocationDialog);
        addSetting(panel, weatherVisible ? "Hide weather" : "Show weather", () -> {
            weatherVisible = !weatherVisible;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("weather_visible", weatherVisible).apply();
            buildShell(); if (weatherVisible) refreshWeather(true); showSettings();
        });
        addSetting(panel, "Time zone", this::showTimeZone);
        addSetting(panel, "Home button configuration", this::openHomeConfiguration);
        addSetting(panel, "Open Fire TV Settings", this::openSettings);
        addSetting(panel, "Amazon Home", this::openAmazonHome);
        addSetting(panel, "About stickie", () -> new AlertDialog.Builder(this).setTitle("stickie").setMessage("Weather by Open-Meteo.").setPositiveButton("OK", null).show());
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        content.addView(scroll); panel.getChildAt(1).requestFocus();
    }

    private void showAppearance() {
        page = "appearance"; content.removeAllViews();
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(label("Appearance", 25, TEXT, true));
        addSetting(panel, "Background theme", this::showBackground);
        boolean animated = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("animate_background", true);
        addSetting(panel, animated ? "Animation  ·  On" : "Animation  ·  Off", () -> {
            boolean value = !getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("animate_background", true);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("animate_background", value).apply();
            clockHandler.removeCallbacks(backgroundFrame); if (value && active) clockHandler.post(backgroundFrame);
            showAppearance();
        });
        content.addView(panel); panel.getChildAt(1).requestFocus();
    }

    private void showBackground() {
        int current = getSharedPreferences(PREFS, MODE_PRIVATE).getInt("background", 0);
        new AlertDialog.Builder(this).setTitle("Background")
            .setSingleChoiceItems(new String[]{"Tidal", "Dusk", "Ember"}, current, (dialog, which) -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt("background", which).apply();
                updateBackdrop(); dialog.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    private void updateBackdrop() {
        root.setBackground(new CinematicBackdrop(getSharedPreferences(PREFS, MODE_PRIVATE).getInt("background", 0)));
    }

    private void openHomeConfiguration() {
        try { startActivity(new Intent().setComponent(new ComponentName("io.github.toolicious.homeonfire", "io.github.toolicious.homeonfire.MainActivity"))); }
        catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "Home on Fire is not installed", Toast.LENGTH_SHORT).show(); }
    }

    private void addSetting(LinearLayout panel, String text, Runnable run) {
        TextView button = action(text, run);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        panel.addView(button, new LinearLayout.LayoutParams(dp(420), dp(44)));
    }

    private void showTimeZone() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setText(timeZone);
        new AlertDialog.Builder(this).setTitle("Time zone").setMessage("IANA time zone, for example America/Chicago")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
                String value = input.getText().toString().trim();
                if (!java.util.Arrays.asList(TimeZone.getAvailableIDs()).contains(value)) { Toast.makeText(this, "Unknown time zone", Toast.LENGTH_SHORT).show(); return; }
                timeZone = value; getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("time_zone", value).apply();
                clockHandler.removeCallbacks(clockTick); clockHandler.post(clockTick);
            }).show();
    }

    private void showManageApps() {
        page = "manage";
        content.removeAllViews();
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(label("Manage apps", 25, TEXT, true));
        panel.addView(label("Select an app to add or remove it.", 11, MUTED, false));
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        for (Launchable app : apps) {
            String key = app.component.flattenToString();
            TextView row = action((favorites.contains(key) ? "✓   " : "+   ") + app.title, () -> {
                if (favorites.contains(key)) favorites.remove(key); else favorites.add(key);
                focusKey = key;
                saveSelection(); showManageApps();
            });
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setTag(key);
            row.setOnLongClickListener(v -> { showMoveDialog(key, app.title.toString()); return true; });
            panel.addView(row, new LinearLayout.LayoutParams(dp(520), dp(45)));
        }
        if (focusKey != null) { View focus = panel.findViewWithTag(focusKey); if (focus != null) focus.requestFocus(); }
        else if (panel.getChildCount() > 2) panel.getChildAt(2).requestFocus();
    }

    private void showReorderApps() {
        page = "reorder";
        content.removeAllViews();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(label("Reorder apps", 25, TEXT, true));
        panel.addView(label("Select an app to move it.", 11, MUTED, false));
        Map<String, Launchable> byId = new HashMap<>();
        for (Launchable app : apps) byId.put(app.component.flattenToString(), app);
        for (String key : favorites) {
            Launchable app = byId.get(key);
            if (app == null) continue;
            TextView row = action(app.title.toString(), () -> showMoveDialog(key, app.title.toString()));
            row.setTag(key);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            panel.addView(row, new LinearLayout.LayoutParams(dp(520), dp(45)));
        }
        if (panel.getChildCount() == 2) panel.addView(label("Select apps in Manage apps first.", 14, MUTED, false));
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        View focus = focusKey == null ? null : panel.findViewWithTag(focusKey);
        if (focus != null) focus.requestFocus(); else if (panel.getChildCount() > 2 && panel.getChildAt(2).isFocusable()) panel.getChildAt(2).requestFocus();
    }

    private void showMoveDialog(String key, String name) {
        if (!favorites.contains(key)) return;
        new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Move left", "Move right", "Remove from home"}, (d, which) -> {
            ArrayList<String> order = new ArrayList<>(favorites); int index = order.indexOf(key);
            if (which == 2) order.remove(index);
            else { int target = index + (which == 0 ? -1 : 1); if (target >= 0 && target < order.size()) java.util.Collections.swap(order, index, target); }
            favorites.clear(); favorites.addAll(order); focusKey = key; saveSelection();
            if (page.equals("reorder")) showReorderApps(); else showManageApps();
        }).show();
    }

    private void saveSelection() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(FAVORITES, String.join("\n", favorites)).apply();
    }

    @Override public void onBackPressed() {
        if (page.equals("manage") || page.equals("reorder") || page.equals("appearance")) showSettings(); else showHome();
    }

    private void refreshApps() {
        Map<String, Launchable> discovered = new java.util.LinkedHashMap<>();
        addCategory(discovered, Intent.CATEGORY_LEANBACK_LAUNCHER);
        addCategory(discovered, Intent.CATEGORY_LAUNCHER);
        Map<String, Launchable> unique = new HashMap<>();
        for (Launchable candidate : discovered.values()) {
            String pkg = candidate.component.getPackageName();
            Launchable existing = unique.get(pkg);
            boolean selected = favorites.contains(candidate.component.flattenToString());
            if (existing == null || (selected && !favorites.contains(existing.component.flattenToString()))) unique.put(pkg, candidate);
        }
        apps.clear();
        apps.addAll(unique.values());
        apps.sort(Comparator.comparing(a -> a.title.toString().toLowerCase(Locale.ROOT)));
        if (page.equals("home")) renderApps();
    }

    private void refreshWeather(boolean force) {
        if (weatherPlace == null || !weatherVisible) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastWeatherRefresh < WEATHER_REFRESH_MS) return;
        lastWeatherRefresh = now;
        if (weatherTemperature.getText().toString().equals(getString(R.string.weather_loading))) {
            weatherCondition.setText(R.string.weather_loading_detail);
            weatherDetails.setText(R.string.weather_location_default);
        }
        String requestedLocation = weatherLocation;
        weatherExecutor.execute(() -> {
            try {
                String encoded = URLEncoder.encode(requestedLocation, "UTF-8");
                JSONObject geocode = readJson("https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=1&language=en&format=json");
                JSONArray results = geocode.optJSONArray("results");
                if (results == null || results.length() == 0) throw new IllegalArgumentException("Location not found");
                JSONObject place = results.getJSONObject(0);
                double latitude = place.getDouble("latitude");
                double longitude = place.getDouble("longitude");
                JSONObject forecast = readJson("https://api.open-meteo.com/v1/forecast?latitude=" + latitude
                        + "&longitude=" + longitude
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
                        + "&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto");
                JSONObject current = forecast.getJSONObject("current");
                int temperature = (int) Math.round(current.getDouble("temperature_2m"));
                int feelsLike = (int) Math.round(current.getDouble("apparent_temperature"));
                int humidity = current.getInt("relative_humidity_2m");
                int wind = (int) Math.round(current.getDouble("wind_speed_10m"));
                String city = place.optString("name", requestedLocation);
                String region = place.optString("admin1", "");
                String displayPlace = region.isEmpty() ? city : city + ", " + region;
                String condition = weatherDescription(current.optInt("weather_code", -1));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !requestedLocation.equals(weatherLocation)) return;
                    weatherPlace.setText(getString(R.string.weather_title, displayPlace.toUpperCase(Locale.ROOT)));
                    weatherTemperature.setText(getString(R.string.weather_temperature, temperature));
                    weatherCondition.setText(condition);
                    weatherDetails.setText(getString(R.string.weather_details, feelsLike, humidity));
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !requestedLocation.equals(weatherLocation)) return;
                    weatherPlace.setText(getString(R.string.weather_title, requestedLocation.toUpperCase(Locale.ROOT)));
                    weatherTemperature.setText(R.string.weather_no_temperature);
                    weatherCondition.setText(R.string.weather_unavailable);
                    weatherDetails.setText(R.string.weather_retry);
                });
            }
        });
    }

    private JSONObject readJson(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(6500);
        connection.setReadTimeout(6500);
        connection.setRequestProperty("Accept", "application/json");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            return new JSONObject(body.toString());
        } finally {
            connection.disconnect();
        }
    }

    private String weatherDescription(int code) {
        if (code == 0) return "Clear sky";
        if (code == 1) return "Mostly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Foggy";
        if (code >= 51 && code <= 57) return "Light drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Rain showers";
        if (code == 85 || code == 86) return "Snow showers";
        if (code >= 95) return "Thunderstorms";
        return "Current conditions";
    }

    private void showWeatherLocationDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(weatherLocation);
        input.setSelectAllOnFocus(true);
        input.setHint(R.string.weather_location_hint);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(22), dp(8), dp(22), dp(4));
        wrap.addView(input, new LinearLayout.LayoutParams(-1, dp(48)));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.weather_dialog_title)
                .setMessage(R.string.weather_dialog_message)
                .setView(wrap)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, which) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) return;
                    weatherLocation = value;
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(WEATHER_LOCATION, value).apply();
                    weatherPlace.setText(getString(R.string.weather_title, value.toUpperCase(Locale.ROOT)));
                    weatherTemperature.setText(R.string.weather_loading);
                    refreshWeather(true);
                })
                .create();
        dialog.setOnShowListener(d -> input.requestFocus());
        dialog.show();
    }

    private void addCategory(Map<String, Launchable> into, String category) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> matches = getPackageManager().queryIntentActivities(query, 0);
        for (ResolveInfo result : matches) {
            ActivityInfo info = result.activityInfo;
            if (info == null || !info.exported || !info.enabled || !info.applicationInfo.enabled || getPackageName().equals(info.packageName)) continue;
            ComponentName component = new ComponentName(info.packageName, info.name);
            String key = component.flattenToString();
            if (!into.containsKey(key)) {
                android.graphics.drawable.Drawable banner = null;
                int bannerId = info.banner != 0 ? info.banner : info.applicationInfo.banner;
                if (bannerId != 0) {
                    try { banner = getPackageManager().getDrawable(info.packageName, bannerId, info.applicationInfo); }
                    catch (RuntimeException ignored) { banner = null; }
                }
                into.put(key, new Launchable(component, result.loadLabel(getPackageManager()), result.loadIcon(getPackageManager()), banner));
            }
        }
    }

    private void renderApps() { showHome(); }

    private View appCard(Launchable app, boolean unused) {
        android.widget.FrameLayout card = new android.widget.FrameLayout(this);
        card.setFocusable(true); card.setClickable(true); card.setTag(app.component.flattenToString());
        card.setClipChildren(false); card.setClipToPadding(false);
        card.setOnKeyListener((v, key, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN || railView == null) return false;
            int index = railView.indexOfChild(v);
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_LEFT) {
                int next = index + (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                if (next >= 0 && next < railView.getChildCount()) railView.getChildAt(next).requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP) { settingsButton.requestFocus(); return true; }
            return false;
        });
        GradientDrawable surface = new GradientDrawable(); surface.setColor(Color.rgb(25, 35, 43)); surface.setCornerRadius(dp(12));
        card.setBackground(surface); card.setClipToOutline(true);
        ImageView art = new ImageView(this);
        art.setImageDrawable(app.banner != null ? app.banner : app.icon);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        android.widget.FrameLayout.LayoutParams artLp = new android.widget.FrameLayout.LayoutParams(-1, -1);
        if (app.banner == null) { artLp.setMargins(dp(35), dp(15), dp(35), dp(15)); }
        card.addView(art, artLp);
        card.setOnFocusChangeListener((v, focused) -> {
            v.animate().scaleX(focused ? 1.09f : 1f).scaleY(focused ? 1.09f : 1f).alpha(focused ? 1f : 0.78f).setDuration(160).start();
            v.setElevation(focused ? dp(12) : 0);
            if (focused) {
                focusKey = app.component.flattenToString();
                focusedTitle.animate().alpha(0f).setDuration(70).withEndAction(() -> {
                    focusedTitle.setText(app.title); focusedTitle.animate().alpha(1f).setDuration(100).start();
                }).start();
                v.post(() -> {
                    if (appRail == null || !v.hasFocus()) return;
                    int left = v.getLeft() - dp(20);
                    int right = v.getRight() + dp(20);
                    int viewportLeft = appRail.getScrollX();
                    int viewportRight = viewportLeft + appRail.getWidth();
                    if (left < viewportLeft) appRail.smoothScrollTo(Math.max(0, left), 0);
                    else if (right > viewportRight) appRail.smoothScrollTo(right - appRail.getWidth(), 0);
                });
            }
        });
        card.setOnClickListener(v -> launch(app.component));
        return card;
    }

    private GradientDrawable focusBackground(boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(focused ? Color.rgb(42, 57, 69) : Color.argb(178, 24, 34, 44));
        bg.setStroke(dp(focused ? 2 : 1), focused ? Color.rgb(133, 177, 190) : Color.TRANSPARENT);
        return bg;
    }

    private void launch(ComponentName component) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "This app cannot be opened right now", Toast.LENGTH_SHORT).show();
        }
    }

    private void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Fire TV Settings is unavailable", Toast.LENGTH_SHORT).show(); }
    }

    private void openAmazonHome() {
        new AlertDialog.Builder(this).setTitle("Amazon Home")
                .setMessage("In Home on Fire, turn off Replace Home button, then press Home. You can turn it back on there when you return.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open Home on Fire", (dialog, which) -> openHomeConfiguration()).show();
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(sp);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private final class CinematicBackdrop extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int theme;
        CinematicBackdrop(int theme) { this.theme = theme; }
        @Override public void draw(Canvas canvas) {
            float w = getBounds().width(), h = getBounds().height();
            boolean moving = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("animate_background", true);
            double t = moving ? SystemClock.uptimeMillis() / 1000.0 : 0;
            int base = theme == 1 ? 0xff0c0c18 : theme == 2 ? 0xff120e12 : 0xff080e17;
            int middle = theme == 1 ? 0xff1b192b : theme == 2 ? 0xff27191c : 0xff102332;
            paint.setShader(new LinearGradient(0, 0, w, h, new int[]{base, middle, 0xff080b10}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            float x = (float)(w * (0.68 + 0.12 * Math.sin(t / 73.0)));
            float y = (float)(h * (0.38 + 0.10 * Math.cos(t / 89.0)));
            int glow = theme == 1 ? 0x553d517d : theme == 2 ? 0x556e4336 : 0x554a777e;
            paint.setShader(new RadialGradient(x, y, w * 0.65f, new int[]{glow, 0x172a4e58, 0x00000000}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(new LinearGradient(0, h * .55f, 0, h, new int[]{0x0004080d, 0xc0080b10}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint); paint.setShader(null);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private static final class Launchable {
        final ComponentName component;
        final CharSequence title;
        final android.graphics.drawable.Drawable icon;
        final android.graphics.drawable.Drawable banner;
        Launchable(ComponentName component, CharSequence title, android.graphics.drawable.Drawable icon, android.graphics.drawable.Drawable banner) {
            this.component = component; this.title = title; this.icon = icon; this.banner = banner;
        }
    }
}
