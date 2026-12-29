package dev.ash.ruboot;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Start screen: game folder, resolution and Vulkan driver, by touch or gamepad. */
final class Launcher extends LinearLayout {
    static final int FOLDER = 71, DRIVER = 72;
    private static final int ACCENT = 0xffd0fa47, DARK = 0xff0d1217, PANEL = 0xff1a222b,
            TEXT = 0xfff0f3f5, DIM = 0xff98a5b3, WARN = 0xffffb45e;
    private static final String[] SECTIONS = {"Игра", "Графика", "Драйвер"};

    private final Activity owner;
    private final Runnable play;
    private final SharedPreferences prefs;
    private final LinearLayout page;
    private final ScrollView scroll;
    private final Button[] tabs = new Button[SECTIONS.length];
    private final Button start;
    private int section;
    private String notice;
    private boolean pickAfterPermission;

    Launcher(Activity owner, String notice, boolean driver, Runnable play) {
        super(owner);
        this.owner = owner;
        this.play = play;
        this.notice = notice;
        prefs = prefs(owner);
        setBackgroundColor(DARK);
        setPadding(dp(20), dp(14), dp(20), dp(14));

        LinearLayout menu = column(this, new LayoutParams(dp(190), -1));
        TextView title = text(menu, "PROSTREET", 22, TEXT);
        title.setTypeface(null, android.graphics.Typeface.BOLD_ITALIC);
        text(menu, version(), 12, DIM);
        for (int i = 0; i < SECTIONS.length; ++i) {
            final int n = i;
            tabs[i] = button(menu, SECTIONS[i], () -> show(n));
        }
        menu.addView(new Space(owner), new LayoutParams(1, 0, 1));
        start = button(menu, "ИГРАТЬ", this::start);
        paint(start, true);
        start.setTextSize(18);

        scroll = new ScrollView(owner);
        LayoutParams rest = new LayoutParams(0, -1, 1);
        rest.leftMargin = dp(20);
        addView(scroll, rest);
        page = new LinearLayout(owner);
        page.setOrientation(VERTICAL);
        scroll.addView(page);
        show(driver ? 2 : 0);
        start.requestFocus();
    }

    // ---- stored choices, also read by Boot

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("launcher", 0); }

    static File folder(Context c) {
        String custom = prefs(c).getString("folder", null);
        if (custom != null) return new File(custom);
        File external = c.getExternalFilesDir(null);
        return external == null ? null : new File(external, "ProStreet/game");
    }

    static File drivers(Context c) { return new File(c.getFilesDir(), "gpu_drivers"); }

    /** An imported driver that has disappeared falls back to the automatic choice. */
    static String driver(Context c) {
        String choice = prefs(c).getString("driver", Settings.AUTO);
        return choice.startsWith("/") && !new File(choice).isFile() ? Settings.AUTO : choice;
    }

    static void writeConfig(Context c) throws IOException {
        SharedPreferences p = prefs(c);
        String text = Settings.config(p.getInt("scene", 100), p.getString("upscale", "bilinear"), driver(c));
        Files.write(new File(c.getFilesDir(), "launcher.cfg").toPath(), text.getBytes("UTF-8"));
    }

    // ---- pages

    private void show(int n) {
        section = n;
        for (int i = 0; i < tabs.length; ++i) {
            tabs[i].setTextColor(i == n ? ACCENT : TEXT);
            tabs[i].setSelected(i == n);
        }
        page.removeAllViews();
        if (notice != null) text(page, notice, 15, WARN);
        if (n == 0) game(); else if (n == 1) graphics(); else drivers();
        scroll.scrollTo(0, 0);
    }

    void refresh() { show(section); }

    private void game() {
        File folder = folder(owner);
        String missing = folder == null ? "накопитель" : Settings.missing(folder);
        heading("Папка игры");
        text(page, folder == null ? "Накопитель недоступен" : folder.getAbsolutePath(), 14, TEXT);
        if (missing == null) text(page, "✓ Игра и обновление найдены", 15, ACCENT);
        else {
            text(page, "Не найдено: " + missing, 15, WARN);
            text(page, "В папке должны лежать NFSPS и NFSProStreetRussianTU2, по желанию 45410822 с DLC.", 13, DIM);
            if (custom() && !allowed())
                text(page, "У приложения нет доступа ко всем файлам, без него чужую папку не прочитать.", 13, WARN);
        }
        button(page, "Выбрать папку", this::pickFolder);
        if (custom()) button(page, "Вернуть обычную папку", () -> {
            prefs.edit().remove("folder").apply();
            notice = null;
            show(0);
        });
        button(page, "Проверить ещё раз", () -> { notice = null; show(0); });
    }

    private void graphics() {
        int scene = prefs.getInt("scene", 100);
        heading("Разрешение игры");
        String[] names = new String[Settings.SCENE.length];
        for (int i = 0; i < names.length; ++i)
            names[i] = 1280 * Settings.SCENE[i] / 100 + "×" + 720 * Settings.SCENE[i] / 100;
        options(names, index(Settings.SCENE, scene), i -> prefs.edit().putInt("scene", Settings.SCENE[i]).apply());
        text(page, "1280×720 — как на Xbox 360. Меньше — выше FPS, больше — чётче картинка и сильнее нагрев.", 13, DIM);

        heading("Разрешение экрана");
        Point size = new Point();
        owner.getWindowManager().getDefaultDisplay().getRealSize(size);
        String[] screens = new String[Settings.OUTPUT.length];
        for (int i = 0; i < screens.length; ++i) {
            int[] out = Settings.output(Settings.OUTPUT[i], size.x, size.y);
            screens[i] = Settings.OUTPUT[i] == 0 ? "Родное" : out == null ? null : out[0] + "×" + out[1];
        }
        options(screens, index(Settings.OUTPUT, prefs.getInt("output", 0)),
                i -> prefs.edit().putInt("output", Settings.OUTPUT[i]).apply());

        heading("Увеличение до экрана");
        options(new String[]{"Обычное", "GSR", "FSR", "CAS"},
                Math.max(0, Arrays.asList(Settings.UPSCALE).indexOf(prefs.getString("upscale", "bilinear"))),
                i -> prefs.edit().putString("upscale", Settings.UPSCALE[i]).apply());
        text(page, "GSR и FSR делают картинку резче, если игра рисует меньше экрана. CAS только добавляет резкость. FSR заметно нагружает GPU: если FPS упал, верните «Обычное».", 13, DIM);
    }

    private void drivers() {
        boolean adreno = new File("/dev/kgsl-3d0").exists();
        String soc = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE;
        String auto = Settings.driver(Settings.AUTO, soc, adreno).equals(Settings.TURNIP) ? "Turnip" : "системный";
        heading("Драйвер Vulkan");
        text(page, "Процессор: " + soc + (adreno ? ", Adreno" : ", не Adreno"), 14, TEXT);
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        ids.add(Settings.AUTO); names.add("Авто (" + auto + ")");
        ids.add(Settings.SYSTEM); names.add("Системный");
        if (adreno) {
            ids.add(Settings.TURNIP); names.add("Turnip");
            for (Map.Entry<String, String> e : Drivers.list(drivers(owner)).entrySet()) {
                ids.add(e.getValue());
                names.add(e.getKey());
            }
        }
        String now = driver(owner);
        options(names.toArray(new String[0]), Math.max(0, ids.indexOf(now)), i -> {
            prefs.edit().putString("driver", ids.get(i)).apply();
            show(2);
        });
        text(page, "Чёрный экран или вылет при запуске — попробуйте другой драйвер.", 13, DIM);
        if (!adreno) {
            text(page, "Turnip работает только на Adreno, поэтому здесь его нет.", 13, DIM);
            return;
        }
        button(page, "Добавить драйвер из .zip", () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            open(pick, DRIVER);
        });
        if (now.startsWith("/")) button(page, "Удалить выбранный драйвер", () -> {
            Drivers.remove(new File(now).getParentFile());
            prefs.edit().remove("driver").apply();
            show(2);
        });
    }

    // ---- actions

    private void start() {
        File folder = folder(owner);
        String missing = folder == null ? "накопитель" : Settings.missing(folder);
        if (missing != null) {
            notice = null;
            show(0);
            Toast.makeText(owner, "Не найдено: " + new File(missing).getName(), Toast.LENGTH_LONG).show();
            return;
        }
        play.run();
    }

    private boolean custom() { return prefs.contains("folder"); }

    private boolean allowed() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                : owner.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void pickFolder() {
        if (allowed()) {
            open(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER);
            return;
        }
        pickAfterPermission = true;
        Toast.makeText(owner, "Разрешите доступ ко всем файлам и вернитесь назад", Toast.LENGTH_LONG).show();
        if (Build.VERSION.SDK_INT < 30) {
            owner.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, FOLDER);
            return;
        }
        try {
            owner.startActivity(new Intent(ALL_FILES, Uri.parse("package:" + owner.getPackageName())));
        } catch (ActivityNotFoundException e) {
            open(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 0);
        }
    }

    private static final String ALL_FILES =
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION;

    private void open(Intent intent, int code) {
        try {
            owner.startActivityForResult(intent, code);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(owner, "На устройстве нет подходящего приложения «Файлы»", Toast.LENGTH_LONG).show();
        }
    }

    /** Back from the permission screen. */
    void resumed() {
        if (pickAfterPermission) {
            pickAfterPermission = false;
            if (allowed()) open(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER);
        }
        refresh();
    }

    void result(int code, Uri uri) {
        if (code == FOLDER) {
            File picked = null;
            if ("com.android.externalstorage.documents".equals(uri.getAuthority()))
                picked = Settings.fromTree(DocumentsContract.getTreeDocumentId(uri),
                        Environment.getExternalStorageDirectory());
            if (picked == null) notice = "Эту папку нельзя открыть напрямую. Выберите её в памяти устройства или на SD-карте.";
            else {
                File game = Settings.locate(picked);
                prefs.edit().putString("folder", (game == null ? picked : game).getAbsolutePath()).apply();
                notice = null;
            }
            show(0);
        } else if (code == DRIVER) {
            notice = "Добавляю драйвер…";
            show(2);
            new Thread(() -> {
                String message = null;
                try (InputStream in = owner.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("нет файла");
                    String name = Drivers.add(drivers(owner), in);
                    prefs.edit().putString("driver", Drivers.list(drivers(owner)).get(name)).apply();
                } catch (Exception e) {
                    android.util.Log.e("ProStreet", "Driver import failed", e);
                    message = "Не получилось добавить драйвер: нужен .zip с meta.json и файлом .so.";
                }
                final String done = message;
                post(() -> { notice = done; show(2); });
            }, "DriverImport").start();
        }
    }

    // ---- widgets

    private interface Pick { void at(int index); }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private static int index(int[] all, int value) {
        for (int i = 0; i < all.length; ++i) if (all[i] == value) return i;
        return 0;
    }

    private String version() {
        try {
            return "RU TU2  ·  " + owner.getPackageManager().getPackageInfo(owner.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) { return "RU TU2"; }
    }

    private LinearLayout column(ViewGroup parent, LayoutParams size) {
        LinearLayout v = new LinearLayout(owner);
        v.setOrientation(VERTICAL);
        parent.addView(v, size);
        return v;
    }

    private void heading(String s) {
        TextView v = text(page, s, 18, TEXT);
        v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(8), 0, dp(2));
    }

    private TextView text(LinearLayout parent, String s, int size, int color) {
        TextView v = new TextView(owner);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setPadding(0, dp(2), 0, dp(4));
        parent.addView(v, new LayoutParams(-1, -2));
        return v;
    }

    private Drawable shape(int fill, int edge) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(8));
        d.setStroke(dp(2), edge);
        return d;
    }

    /** The white outline is the gamepad focus. */
    private void paint(Button b, boolean on) {
        StateListDrawable d = new StateListDrawable();
        int fill = on ? ACCENT : PANEL;
        d.addState(new int[]{android.R.attr.state_focused}, shape(on ? ACCENT : 0xff2b3744, 0xffffffff));
        d.addState(new int[]{android.R.attr.state_pressed}, shape(on ? ACCENT : 0xff2b3744, fill));
        d.addState(new int[0], shape(fill, fill));
        b.setBackground(d);
        b.setTextColor(on ? DARK : TEXT);
    }

    private Button button(LinearLayout parent, String s, Runnable action) {
        Button b = new Button(owner);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setMinHeight(0);
        b.setMinimumHeight(dp(42));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setStateListAnimator(null);
        paint(b, false);
        b.setOnClickListener(v -> action.run());
        LayoutParams p = new LayoutParams(parent == page ? -2 : -1, -2);
        p.topMargin = dp(6);
        parent.addView(b, p);
        return b;
    }

    /** One choice out of several, null names are left out. */
    private void options(String[] names, int chosen, Pick pick) {
        LinearLayout row = null;
        Button[] all = new Button[names.length];
        for (int i = 0, shown = 0; i < names.length; ++i) {
            if (names[i] == null) continue;
            if (shown++ % 4 == 0) {
                row = new LinearLayout(owner);
                page.addView(row, new LayoutParams(-1, -2));
            }
            final int n = i;
            Button b = button(row, names[i], () -> {
                for (int k = 0; k < all.length; ++k) if (all[k] != null) paint(all[k], k == n);
                pick.at(n);
            });
            LayoutParams p = new LayoutParams(-2, -2);
            p.topMargin = p.rightMargin = dp(6);
            b.setLayoutParams(p);
            paint(b, i == chosen);
            all[i] = b;
        }
    }
}
