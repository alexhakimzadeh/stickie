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
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.EditText;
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
    private static final int GOLD = Color.rgb(197, 166, 107);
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
    private String weatherLocation;
    private long lastWeatherRefresh;
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            Date now = new Date();
            timeView.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(now));
            dateView.setText(new SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now));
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
        weatherLocation = getSharedPreferences(PREFS, MODE_PRIVATE).getString(WEATHER_LOCATION, getString(R.string.weather_location_default));
        buildShell();
        refreshApps();
        refreshWeather(false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (timeView != null) clockHandler.post(clockTick);
        if (appGrid != null) refreshApps();
        refreshWeather(false);
    }

    @Override protected void onPause() {
        clockHandler.removeCallbacks(clockTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        weatherExecutor.shutdownNow();
        super.onDestroy();
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(40), dp(18), dp(40), dp(18));
        root.setBackground(new CinematicBackdrop());
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(52)));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView title = label("northstar", 22, TEXT, true);
        title.setLetterSpacing(-0.025f);
        brand.addView(title);
        TextView subtitle = label("A quieter kind of home", 10, MUTED, false);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-2, -2);
        subtitleLp.topMargin = dp(1);
        brand.addView(subtitle, subtitleLp);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        addAction(actions, "SETTINGS", this::openSettings);
        addAction(actions, "AMAZON HOME", this::openAmazonHome);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-2, -1);
        actionsLp.rightMargin = dp(24);
        header.addView(actions, actionsLp);

        LinearLayout dateBlock = new LinearLayout(this);
        dateBlock.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        dateBlock.setOrientation(LinearLayout.VERTICAL);
        timeView = label("", 22, TEXT, false);
        timeView.setGravity(Gravity.END);
        dateView = label("", 11, MUTED, false);
        dateView.setGravity(Gravity.END);
        dateBlock.addView(timeView);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(-2, -2);
        dateLp.topMargin = dp(3);
        dateBlock.addView(dateView, dateLp);
        header.addView(dateBlock);

        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(26), dp(18), dp(18), dp(18));
        GradientDrawable heroBackground = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(25, 37, 48), Color.rgb(21, 31, 41), Color.rgb(18, 27, 36)});
        heroBackground.setCornerRadius(dp(18));
        heroBackground.setStroke(dp(1), Color.argb(45, 220, 230, 236));
        hero.setBackground(heroBackground);

        LinearLayout heroCopy = new LinearLayout(this);
        heroCopy.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = label("A HOME FOR WHAT YOU LOVE", 10, GOLD, true);
        eyebrow.setLetterSpacing(0.15f);
        heroCopy.addView(eyebrow);
        TextView heroTitle = label("Make room for a good evening.", 25, TEXT, true);
        LinearLayout.LayoutParams heroTitleLp = new LinearLayout.LayoutParams(-2, -2);
        heroTitleLp.topMargin = dp(5);
        heroCopy.addView(heroTitle, heroTitleLp);
        TextView heroNote = label("Your apps, thoughtfully together.", 11, MUTED, false);
        LinearLayout.LayoutParams heroNoteLp = new LinearLayout.LayoutParams(-2, -2);
        heroNoteLp.topMargin = dp(4);
        heroCopy.addView(heroNote, heroNoteLp);
        hero.addView(heroCopy, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout weatherCard = new LinearLayout(this);
        weatherCard.setOrientation(LinearLayout.VERTICAL);
        weatherCard.setPadding(dp(18), dp(13), dp(18), dp(13));
        weatherCard.setGravity(Gravity.CENTER_VERTICAL);
        weatherCard.setFocusable(true);
        weatherCard.setClickable(true);
        weatherCard.setBackground(focusBackground(false));
        weatherCard.setOnFocusChangeListener((v, focused) -> v.setBackground(focusBackground(focused)));
        weatherCard.setOnClickListener(v -> showWeatherLocationDialog());
        weatherCard.setOnLongClickListener(v -> { showWeatherLocationDialog(); return true; });
        weatherPlace = label(getString(R.string.weather_title, "HOUSTON"), 9, GOLD, true);
        weatherPlace.setLetterSpacing(0.1f);
        weatherTemperature = label(getString(R.string.weather_loading), 22, TEXT, true);
        weatherCondition = label("Local forecast", 11, TEXT, false);
        weatherDetails = label("Tap to change location", 9, MUTED, false);
        LinearLayout weatherTop = new LinearLayout(this);
        weatherTop.setGravity(Gravity.CENTER_VERTICAL);
        weatherTop.addView(weatherTemperature);
        LinearLayout weatherCopyWeather = new LinearLayout(this);
        weatherCopyWeather.setOrientation(LinearLayout.VERTICAL);
        weatherCopyWeather.addView(weatherCondition);
        weatherCopyWeather.addView(weatherDetails);
        LinearLayout.LayoutParams weatherCopyLp = new LinearLayout.LayoutParams(-2, -2);
        weatherCopyLp.leftMargin = dp(13);
        weatherTop.addView(weatherCopyWeather, weatherCopyLp);
        weatherCard.addView(weatherPlace);
        LinearLayout.LayoutParams weatherTopLp = new LinearLayout.LayoutParams(-1, -2);
        weatherTopLp.topMargin = dp(5);
        weatherCard.addView(weatherTop, weatherTopLp);
        hero.addView(weatherCard, new LinearLayout.LayoutParams(dp(260), dp(98)));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, dp(146));
        heroLp.topMargin = dp(12);
        root.addView(hero, heroLp);

        LinearLayout favoritesHeading = sectionHeading("FAVORITES", "Hold Select to pin an app");
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(-1, dp(28));
        headingLp.topMargin = dp(12);
        root.addView(favoritesHeading, headingLp);
        HorizontalScrollView favoritesScroll = new HorizontalScrollView(this);
        favoritesScroll.setHorizontalScrollBarEnabled(false);
        favoritesScroll.setClipToPadding(false);
        favoriteRow = new LinearLayout(this);
        favoriteRow.setOrientation(LinearLayout.HORIZONTAL);
        favoriteRow.setGravity(Gravity.CENTER_VERTICAL);
        emptyFavorites = label("Choose apps below, then hold Select to pin them here.", 14, MUTED, false);
        favoriteRow.addView(emptyFavorites);
        favoritesScroll.addView(favoriteRow);
        root.addView(favoritesScroll, new LinearLayout.LayoutParams(-1, dp(92)));

        LinearLayout appsHeading = sectionHeading("YOUR APPS", "Everything installed, ready to launch");
        LinearLayout.LayoutParams appsHeadingLp = new LinearLayout.LayoutParams(-1, dp(28));
        appsHeadingLp.topMargin = dp(6);
        root.addView(appsHeading, appsHeadingLp);
        HorizontalScrollView appScroll = new HorizontalScrollView(this);
        appScroll.setHorizontalScrollBarEnabled(false);
        appScroll.setClipToPadding(false);
        appGrid = new LinearLayout(this);
        appGrid.setOrientation(LinearLayout.HORIZONTAL);
        appScroll.addView(appGrid);
        root.addView(appScroll, new LinearLayout.LayoutParams(-1, dp(94)));
    }

    private LinearLayout sectionHeading(String title, String hint) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label(title, 11, TEXT, true);
        heading.setLetterSpacing(0.12f);
        line.addView(heading);
        TextView detail = label("   " + hint, 9, MUTED, false);
        line.addView(detail);
        return line;
    }

    private void addAction(LinearLayout row, String text, Runnable action) {
        TextView button = label(text, 10, TEXT, true);
        button.setLetterSpacing(0.08f);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(13), 0, dp(13), 0);
        button.setFocusable(true);
        button.setBackground(focusBackground(false));
        button.setOnFocusChangeListener((v, focused) -> v.setBackground(focusBackground(focused)));
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(32));
        lp.rightMargin = dp(10);
        row.addView(button, lp);
    }

    private void refreshApps() {
        Map<String, Launchable> discovered = new HashMap<>();
        addCategory(discovered, Intent.CATEGORY_LAUNCHER);
        addCategory(discovered, Intent.CATEGORY_LEANBACK_LAUNCHER);
        apps.clear();
        apps.addAll(discovered.values());
        apps.sort(Comparator.comparing(a -> a.title.toString().toLowerCase(Locale.ROOT)));
        renderApps();
    }

    private void refreshWeather(boolean force) {
        if (weatherPlace == null) return;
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
        List<ResolveInfo> matches = getPackageManager().queryIntentActivities(query, PackageManager.MATCH_DEFAULT_ONLY);
        for (ResolveInfo result : matches) {
            ActivityInfo info = result.activityInfo;
            if (info == null || getPackageName().equals(info.packageName)) continue;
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

    private void renderApps() { renderApps(null); }

    private void renderApps(String focusKey) {
        favoriteRow.removeAllViews();
        boolean hasFavorites = false;
        Map<String, Launchable> byComponent = new HashMap<>();
        for (Launchable app : apps) byComponent.put(app.component.flattenToString(), app);
        for (String key : new ArrayList<>(favorites)) {
            Launchable app = byComponent.get(key);
            if (app != null) {
                favoriteRow.addView(appCard(app, true), cardLayout(true));
                hasFavorites = true;
            }
        }
        if (!hasFavorites) favoriteRow.addView(emptyFavorites);

        appGrid.removeAllViews();
        if (apps.isEmpty()) appGrid.addView(label("No launchable apps were found.", 12, MUTED, false));
        for (Launchable app : apps) appGrid.addView(appCard(app, false), cardLayout(false));
        if (focusKey != null) {
            View focused = root.findViewWithTag(focusKey);
            if (focused != null) focused.requestFocus();
        }
    }

    private LinearLayout.LayoutParams cardLayout(boolean favorite) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(favorite ? 140 : 124), dp(favorite ? 84 : 78));
        lp.rightMargin = dp(10);
        return lp;
    }

    private View appCard(Launchable app, boolean favorite) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(9), dp(7), dp(9), dp(7));
        card.setFocusable(true);
        card.setClickable(true);
        card.setTag(app.component.flattenToString());
        card.setBackground(focusBackground(false));
        card.setOnFocusChangeListener((v, focused) -> v.setBackground(focusBackground(focused)));
        card.setOnClickListener(v -> launch(app.component));
        card.setOnLongClickListener(v -> { toggleFavorite(app); return true; });
        card.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_UP && (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_BUTTON_Y)) {
                toggleFavorite(app);
                return true;
            }
            return false;
        });

        ImageView art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setImageDrawable(app.banner != null ? app.banner : app.icon);
        art.setScaleType(app.banner != null ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(dp(favorite ? 116 : 100), dp(favorite ? 40 : 34));
        card.addView(art, imageLp);
        TextView name = label(app.title.toString(), 10, TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(4);
        card.addView(name, nameLp);
        return card;
    }

    private GradientDrawable focusBackground(boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(focused ? Color.rgb(42, 57, 69) : Color.argb(178, 24, 34, 44));
        bg.setStroke(dp(focused ? 2 : 1), focused ? GOLD : Color.argb(42, 221, 232, 240));
        return bg;
    }

    private void toggleFavorite(Launchable app) {
        String key = app.component.flattenToString();
        if (favorites.contains(key)) favorites.remove(key); else favorites.add(key);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(FAVORITES, String.join("\n", favorites)).apply();
        renderApps(key);
        Toast.makeText(this, favorites.contains(key) ? "Added to favorites" : "Removed from favorites", Toast.LENGTH_SHORT).show();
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
        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(ComponentName.unflattenFromString(AMAZON_HOME)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "Amazon Home could not be opened", Toast.LENGTH_SHORT).show(); }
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

    private static final class CinematicBackdrop extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas canvas) {
            float w = getBounds().width();
            float h = getBounds().height();
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.rgb(12, 18, 25), Color.rgb(17, 26, 35), Color.rgb(7, 10, 15)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);

            paint.setShader(new RadialGradient(w * 0.76f, h * 0.35f, w * 0.58f,
                    new int[]{Color.argb(62, 93, 119, 132), Color.argb(18, 68, 89, 104), Color.TRANSPARENT},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);

            paint.setShader(null);
            paint.setColor(Color.argb(46, 77, 94, 105));
            Path distantRidge = new Path();
            distantRidge.moveTo(0, h * 0.69f);
            distantRidge.cubicTo(w * 0.18f, h * 0.61f, w * 0.31f, h * 0.72f, w * 0.48f, h * 0.65f);
            distantRidge.cubicTo(w * 0.67f, h * 0.56f, w * 0.8f, h * 0.69f, w, h * 0.59f);
            distantRidge.lineTo(w, h);
            distantRidge.lineTo(0, h);
            distantRidge.close();
            canvas.drawPath(distantRidge, paint);

            paint.setColor(Color.argb(82, 8, 13, 19));
            Path nearRidge = new Path();
            nearRidge.moveTo(0, h * 0.81f);
            nearRidge.cubicTo(w * 0.22f, h * 0.72f, w * 0.38f, h * 0.87f, w * 0.59f, h * 0.77f);
            nearRidge.cubicTo(w * 0.77f, h * 0.69f, w * 0.9f, h * 0.79f, w, h * 0.73f);
            nearRidge.lineTo(w, h);
            nearRidge.lineTo(0, h);
            nearRidge.close();
            canvas.drawPath(nearRidge, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) { paint.setColorFilter(colorFilter); invalidateSelf(); }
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
