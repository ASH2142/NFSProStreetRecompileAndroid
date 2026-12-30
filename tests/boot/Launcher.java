package dev.ash.ruboot;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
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
    private final String[] sections = {Lang.t("Игра", "Game"), Lang.t("Графика", "Graphics"),
            Lang.t("Драйвер", "Driver"), Lang.t("Последняя ошибка", "Last error")};

    private final Activity owner;
    private final Runnable play;
    private final SharedPreferences prefs;
    private final LinearLayout page;
    private final ScrollView scroll;
    private final Button[] tabs = new Button[sections.length];
    private final Button start;
    private int section;
    private String notice;
    private Edition.Source source; // what the folder holds, looked up for every page
    private boolean pickAfterPermission;

    /** Rebuilds the screen in the other language. */
    private final java.util.function.IntConsumer reopen;

    private void language(String code) {
        if (code.equals(Lang.now())) return;
        prefs.edit().putString("lang", code).apply();
        reopen.accept(section);
    }

    static void loadLanguage(Context c) {
        Lang.set(prefs(c).getString("lang", null), Locale.getDefault());
    }

    Launcher(Activity owner, String notice, int section, Runnable play, java.util.function.IntConsumer reopen) {
        super(owner);
        this.owner = owner;
        this.play = play;
        this.reopen = reopen;
        this.notice = notice;
        prefs = prefs(owner);
        setBackgroundColor(DARK);
        setPadding(dp(20), dp(14), dp(20), dp(14));

        LinearLayout menu = column(this, new LayoutParams(dp(190), -1));
        TextView title = text(menu, "PROSTREET", 22, TEXT);
        title.setTypeface(null, android.graphics.Typeface.BOLD_ITALIC);
        text(menu, version(), 12, DIM);
        // On low screens the sections scroll, so that Play is always in reach.
        ScrollView sectionScroll = new ScrollView(owner);
        menu.addView(sectionScroll, new LayoutParams(-1, 0, 1));
        LinearLayout list = new LinearLayout(owner);
        list.setOrientation(VERTICAL);
        sectionScroll.addView(list);
        for (int i = 0; i < sections.length; ++i) {
            final int n = i;
            tabs[i] = button(list, sections[i], () -> show(n));
        }
        LinearLayout languages = new LinearLayout(owner);
        menu.addView(languages, new LayoutParams(-1, -2));
        String[] names = {"Русский", "English"};
        for (int i = 0; i < names.length; ++i) {
            final String code = Lang.CHOICES[i];
            Button b = button(languages, names[i], () -> language(code));
            b.setTextSize(13);
            b.setPadding(0, dp(6), 0, dp(6));
            LayoutParams half = new LayoutParams(0, -2, 1);
            if (i > 0) half.leftMargin = dp(6);
            b.setLayoutParams(half);
            paint(b, code.equals(Lang.now()));
        }
        start = button(menu, Lang.t("ИГРАТЬ", "PLAY"), this::start);
        paint(start, true);
        start.setTextSize(18);

        scroll = new ScrollView(owner);
        LayoutParams rest = new LayoutParams(0, -1, 1);
        rest.leftMargin = dp(20);
        addView(scroll, rest);
        page = new LinearLayout(owner);
        page.setOrientation(VERTICAL);
        scroll.addView(page);
        show(section);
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
        String text = Settings.config(p.getInt("scene", 100), p.getString("upscale", "bilinear"), driver(c), p.getBoolean("weak", false));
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
        if (n == 0) game(); else if (n == 1) graphics(); else if (n == 2) drivers(); else lastError();
        scroll.scrollTo(0, 0);
    }

    void refresh() { show(section); }

    private void lastError() {
        String log = CrashLog.read();
        heading(Lang.t("Последняя ошибка", "Last error"));
        if (log.isEmpty()) {
            text(page, Lang.t("Ошибок пока нет.", "No errors recorded."), 15, DIM);
            return;
        }
        button(page, Lang.t("Скопировать отчёт", "Copy report"), () -> {
            owner.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("last-error.log", log));
            if (Build.VERSION.SDK_INT < 33)
                Toast.makeText(owner, Lang.t("Отчёт скопирован", "Report copied"), Toast.LENGTH_SHORT).show();
        });
        TextView body = text(page, log, 14, TEXT);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.setTextIsSelectable(true);
    }

    private void game() {
        File folder = folder(owner);
        source = folder == null ? null : Edition.find(folder);
        String problem = source == null ? Lang.t("Игра не найдена: в папке нет default.xex",
                "Game not found: there is no default.xex in the folder") : source.problem();
        heading(Lang.t("Папка игры", "Game folder"));
        text(page, folder == null ? Lang.t("Накопитель недоступен", "Storage is not available") : folder.getAbsolutePath(), 14, TEXT);
        if (problem == null) {
            text(page, source.edition == Edition.US ? Lang.t("✓ Английская версия (США) и обновление найдены",
                    "✓ English version (USA) and its update found")
                    : Lang.t("✓ Русская версия и обновление найдены", "✓ Russian version and its update found"), 15, ACCENT);
            text(page, Lang.t("Язык игры зависит от версии в папке. Сохранения у версий отдельные.",
                    "The language of the game depends on the version in the folder. Each version has its own saves."), 13, DIM);
        }
        else {
            text(page, problem, 15, WARN);
            text(page, Lang.t("Укажите папку с копией игры: в ней default.xex, NFS, Movies и 45410822 с обновлением и DLC. Подходит и русская копия с папками NFSPS и NFSProStreetRussianTU2.",
                    "Choose the folder with your copy of the game: default.xex, NFS, Movies, and 45410822 with the title update and DLC."), 13, DIM);
            if (custom() && !allowed())
                text(page, Lang.t("У приложения нет доступа ко всем файлам, без него эту папку не прочитать.", "The app has no access to all files and cannot read this folder without it."), 13, WARN);
        }
        CheckBox dlc = new CheckBox(owner);
        dlc.setText(Lang.t("Бесплатные машины из DLC", "Free DLC cars"));
        dlc.setTextColor(TEXT);
        dlc.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        dlc.setChecked(prefs.getBoolean("dlc", true));
        dlc.setOnCheckedChangeListener((view, enabled) -> prefs.edit().putBoolean("dlc", enabled).apply());
        page.addView(dlc);
        text(page, Lang.t("Карьера и трассы сохраняются. Без пакетов машин часть автомобилей может стать недоступна.",
                "Keeps your career and tracks. Some cars may be unavailable without the car packs."), 13, DIM);
        button(page, Lang.t("Выбрать папку", "Choose folder"), this::pickFolder);
        if (custom()) button(page, Lang.t("Вернуть обычную папку", "Use the default folder"), () -> {
            prefs.edit().remove("folder").apply();
            notice = null;
            show(0);
        });
        button(page, Lang.t("Проверить ещё раз", "Check again"), () -> { notice = null; show(0); });
    }

    private void graphics() {
        int scene = prefs.getInt("scene", 100);
        heading(Lang.t("Разрешение игры", "Game resolution"));
        String[] names = new String[Settings.SCENE.length];
        for (int i = 0; i < names.length; ++i)
            names[i] = 1280 * Settings.SCENE[i] / 100 + "×" + 720 * Settings.SCENE[i] / 100;
        options(names, index(Settings.SCENE, scene), i -> prefs.edit().putInt("scene", Settings.SCENE[i]).apply());
        text(page, Lang.t("1280×720 — как на Xbox 360. Меньше — выше FPS, больше — чётче картинка и сильнее нагрев.", "1280×720 is what Xbox 360 uses. Lower gives more FPS, higher is sharper and makes the device hotter."), 13, DIM);

        CheckBox weak = new CheckBox(owner);
        weak.setText(Lang.t("Слабое устройство", "Slow device"));
        weak.setTextColor(TEXT);
        weak.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        weak.setChecked(prefs.getBoolean("weak", false));
        weak.setOnCheckedChangeListener((view, enabled) -> prefs.edit().putBoolean("weak", enabled).apply());
        page.addView(weak);
        text(page, Lang.t("Поднимает FPS за счёт картинки: проще отражения и свечение, меньше мелких объектов вдали. Лучше всего вместе с 640×360.",
                "More FPS for a simpler picture: simpler reflections and glow, fewer small objects in the distance. Works best with 640×360."), 13, DIM);

        heading(Lang.t("Разрешение экрана", "Screen resolution"));
        Point size = new Point();
        owner.getWindowManager().getDefaultDisplay().getRealSize(size);
        String[] screens = new String[Settings.OUTPUT.length];
        for (int i = 0; i < screens.length; ++i) {
            int[] out = Settings.output(Settings.OUTPUT[i], size.x, size.y);
            screens[i] = Settings.OUTPUT[i] == 0 ? Lang.t("Родное", "Native") : out == null ? null : out[0] + "×" + out[1];
        }
        options(screens, index(Settings.OUTPUT, prefs.getInt("output", 0)),
                i -> prefs.edit().putInt("output", Settings.OUTPUT[i]).apply());

        heading(Lang.t("Увеличение до экрана", "Upscaling"));
        options(new String[]{Lang.t("Обычное", "Simple"), "GSR", "FSR", "CAS"},
                Math.max(0, Arrays.asList(Settings.UPSCALE).indexOf(prefs.getString("upscale", "bilinear"))),
                i -> prefs.edit().putString("upscale", Settings.UPSCALE[i]).apply());
        text(page, Lang.t("GSR и FSR делают картинку резче, если игра рисует меньше экрана. CAS только добавляет резкость. FSR заметно нагружает GPU: если FPS упал, верните «Обычное».", "GSR and FSR make the picture sharper when the game renders below the screen resolution. CAS only sharpens. FSR loads the GPU noticeably: if FPS drops, go back to Simple."), 13, DIM);
    }

    /** GPU name from the system OpenGL ES driver, empty if it cannot be read. */
    private static String gpu() {
        EGLDisplay d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        if (!EGL14.eglInitialize(d, v, 0, v, 1)) return "";
        EGLConfig[] c = new EGLConfig[1];
        EGL14.eglChooseConfig(d, new int[] {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE}, 0, c, 0, 1, v, 0);
        if (v[0] < 1) return "";
        EGLContext x = EGL14.eglCreateContext(d, c[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface s = EGL14.eglCreatePbufferSurface(d, c[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        String name = EGL14.eglMakeCurrent(d, s, s, x) ? GLES20.glGetString(GLES20.GL_RENDERER) : null;
        EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        EGL14.eglDestroySurface(d, s);
        EGL14.eglDestroyContext(d, x);
        return name == null ? "" : name;
    }

    private void drivers() {
        boolean adreno = new File("/dev/kgsl-3d0").exists();
        String soc = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE;
        String auto = Settings.driver(Settings.AUTO, soc, adreno).equals(Settings.TURNIP) ? "Turnip" : Lang.t("системный", "system");
        heading(Lang.t("Драйвер Vulkan", "Vulkan driver"));
        String gpu = adreno ? "Adreno" : gpu();
        text(page, Lang.t("Процессор: ", "Processor: ") + soc + (gpu.isEmpty() ? "" : ", " + gpu), 14, TEXT);
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        if (adreno) {
            ids.add(Settings.AUTO); names.add(Lang.t("Авто (", "Auto (") + auto + ")");
        }
        ids.add(Settings.SYSTEM); names.add(Lang.t("Системный", "System"));
        if (adreno) {
            ids.add(Settings.TURNIP); names.add("Turnip");
        }
        for (Map.Entry<String, String> e : Drivers.list(drivers(owner)).entrySet()) {
            ids.add(e.getValue());
            names.add(e.getKey());
        }
        String now = driver(owner);
        options(names.toArray(new String[0]), Math.max(0, ids.indexOf(now)), i -> {
            prefs.edit().putString("driver", ids.get(i)).apply();
            show(2);
        });
        text(page, Lang.t("Чёрный экран или вылет при запуске — попробуйте другой драйвер.", "Black screen or a crash at the start? Try another driver."), 13, DIM);
        if (!adreno) text(page, Lang.t("Turnip работает только на Adreno. Для Mali есть экспериментальные драйверы PanVK, их можно добавить из .zip. На Mali-G57 игра с ними шла медленнее, чем с системным.",
                "Turnip only works on Adreno. For Mali there are experimental PanVK drivers, which can be added from a .zip. On Mali-G57 the game ran slower with them than with the system driver."), 13, DIM);
        button(page, Lang.t("Добавить драйвер из .zip", "Add a driver from .zip"), () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            open(pick, DRIVER);
        });
        if (now.startsWith("/")) button(page, Lang.t("Удалить выбранный драйвер", "Remove the selected driver"), () -> {
            Drivers.remove(new File(now).getParentFile());
            prefs.edit().remove("driver").apply();
            show(2);
        });
    }

    // ---- actions

    private void start() {
        File folder = folder(owner);
        source = folder == null ? null : Edition.find(folder);
        if (source == null || source.problem() != null) {
            notice = null;
            show(0);
            Toast.makeText(owner, source == null ? Lang.t("Игра не найдена", "Game not found") : source.problem(),
                    Toast.LENGTH_LONG).show();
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
        Toast.makeText(owner, Lang.t("Разрешите доступ ко всем файлам и вернитесь назад", "Allow access to all files, then go back"), Toast.LENGTH_LONG).show();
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
            Toast.makeText(owner, Lang.t("На устройстве нет подходящего приложения «Файлы»", "This device has no suitable Files app"), Toast.LENGTH_LONG).show();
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
            if (picked == null) notice = Lang.t("Эту папку нельзя открыть напрямую. Выберите её в памяти устройства или на SD-карте.", "This folder cannot be opened directly. Choose one in the device storage or on an SD card.");
            else {
                prefs.edit().putString("folder", picked.getAbsolutePath()).apply();
                notice = null;
            }
            show(0);
        } else if (code == DRIVER) {
            notice = Lang.t("Добавляю драйвер…", "Adding the driver…");
            show(2);
            new Thread(() -> {
                String message = null;
                try (InputStream in = owner.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("нет файла");
                    String name = Drivers.add(drivers(owner), in);
                    prefs.edit().putString("driver", Drivers.list(drivers(owner)).get(name)).apply();
                } catch (Drivers.Incomplete e) {
                    message = Lang.t("Драйвер не добавлен: для Android ему не хватает файла ", "Driver not added: on Android it lacks the file ") + e.getMessage()
                            + Lang.t(". Попробуйте более новую версию драйвера.", ". Try a newer version of the driver.");
                } catch (Exception e) {
                    android.util.Log.e("ProStreet", "Driver import failed", e);
                    message = Lang.t("Не получилось добавить драйвер: нужен .zip с meta.json и файлом .so.", "Could not add the driver: it must be a .zip with meta.json and a .so file.");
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
            return "TU2  ·  " + owner.getPackageManager().getPackageInfo(owner.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) { return "TU2"; }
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
