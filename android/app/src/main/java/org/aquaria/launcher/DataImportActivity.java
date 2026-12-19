package org.aquaria.launcher;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Switch;

import org.libsdl.app.SDLActivity;
import androidx.core.content.FileProvider;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class DataImportActivity extends Activity {
    private static final int REQUEST_GAME_FOLDER = 4102;
    private static final int MAX_SEARCH_DEPTH = 3;
    private TextView status;
    private TextView launchStatus;
    private boolean gameWasLaunched = false;
    private static final String PREFS = "aquaria_launcher";
    private static final String PREF_SHOW_SPLASH = "show_splash";
    public static final String EXTRA_SHARE_REPORT = "org.aquaria.launcher.SHARE_REPORT";

    @Override
    protected void onResume() {
        super.onResume();
        if (gameWasLaunched && launchStatus != null) {
            launchStatus.setText("Игровой процесс завершился. Лаунчер работает отдельно — можно посмотреть журнал или попробовать снова.");
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!recoverInterruptedInstall()) {
            showRecoveryErrorScreen();
            return;
        }
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_SHARE_REPORT, false)) {
            shareDiagnostics();
            showMainScreen();
            return;
        }
        File root = getFilesDir();
        // Older builds copied only data/. Force a full import if sibling game assets are absent.
        if (new File(root, "data").isDirectory()
                && new File(root, "gfx").isDirectory()
                && new File(root, "scripts").isDirectory()
                && new File(root, "mus").isDirectory()
                && new File(root, "sfx").isDirectory()) {
            showMainScreen();
        } else {
            showImportScreen();
        }
    }

    private void showMainScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("Aquaria 2.15 — полная диагностика");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView info = new TextView(this);
        info.setText("Ресурсы игры найдены. Если Aquaria закрывается при загрузке, отправьте журнал разработчику.");
        info.setTextSize(16);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(-1, -2);
        infoParams.topMargin = dp(18);
        layout.addView(info, infoParams);
        launchStatus = new TextView(this);
        launchStatus.setText("Игровой движок запускается отдельно: при его аварийном завершении лаунчер останется открыт.");
        launchStatus.setTextSize(14);
        launchStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams launchStatusParams = new LinearLayout.LayoutParams(-1, -2);
        launchStatusParams.topMargin = dp(14);
        layout.addView(launchStatus, launchStatusParams);
        Button start = new Button(this);
        start.setText("Запустить Aquaria");
        start.setOnClickListener(v -> launchGame());
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(-1, -2);
        startParams.topMargin = dp(22);
        layout.addView(start, startParams);
        Button settings = new Button(this);
        settings.setText("Настройки");
        settings.setOnClickListener(v -> showSettingsScreen());
        LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(-1, -2);
        settingsParams.topMargin = dp(10);
        layout.addView(settings, settingsParams);
        Button logs = new Button(this);
        logs.setText("Поделиться журналом запуска");
        logs.setOnClickListener(v -> shareDiagnostics());
        LinearLayout.LayoutParams logParams = new LinearLayout.LayoutParams(-1, -2);
        logParams.topMargin = dp(10);
        layout.addView(logs, logParams);
        setContentView(layout);
    }


    private void showSettingsScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Настройки запуска");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView description = new TextView(this);
        description.setText("По умолчанию заставка отключена. Изменение применяется при следующем запуске игры.");
        description.setTextSize(15);
        description.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = dp(16);
        layout.addView(description, descParams);

        Switch splash = new Switch(this);
        splash.setText("Показывать заставку");
        splash.setTextSize(17);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        splash.setChecked(prefs.getBoolean(PREF_SHOW_SPLASH, false));
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(-1, -2);
        switchParams.topMargin = dp(24);
        layout.addView(splash, switchParams);
        splash.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(PREF_SHOW_SPLASH, checked).apply());

        Button controls = new Button(this);
        controls.setText("Настроить управление");
        controls.setOnClickListener(v -> showControlEditor());
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(-1, -2);
        controlsParams.topMargin = dp(14);
        layout.addView(controls, controlsParams);

        Button back = new Button(this);
        back.setText("Назад");
        back.setOnClickListener(v -> showMainScreen());
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(-1, -2);
        backParams.topMargin = dp(20);
        layout.addView(back, backParams);
        setContentView(layout);
    }

    private static final String[] CONTROL_IDS = {"stick", "sing", "boost", "action", "menu"};
    private static final String[] CONTROL_LABELS = {"Джойстик", "Пение", "Ускорение", "Действие", "Меню"};
    private JSONObject readControlLayout() {
        File file = new File(getFilesDir(), "aquaria_controls.json");
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            StringBuilder data = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) data.append(line);
            return new JSONObject(data.toString());
        } catch (Exception ignored) {
            JSONObject root = new JSONObject();
            try {
                for (int i = 0; i < CONTROL_IDS.length; i++) {
                    JSONObject item = new JSONObject();
                    item.put("x", i == 0 ? 0.16 : 0.78);
                    item.put("y", i == 0 ? 0.72 : 0.25 + (i - 1) * 0.16);
                    item.put("scale", 1.0);
                    item.put("visible", true);
                    root.put(CONTROL_IDS[i], item);
                }
            } catch (Exception ignoredAgain) { }
            return root;
        }
    }

    private void saveControlLayout(JSONObject layout) {
        File file = new File(getFilesDir(), "aquaria_controls.json");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(layout.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            android.widget.Toast.makeText(this, "Раскладка сохранена", android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Ошибка сохранения: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void showControlEditor() {
        JSONObject config = readControlLayout();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView heading = new TextView(this);
        heading.setText("Редактор сенсорного управления");
        heading.setTextSize(20);
        heading.setGravity(Gravity.CENTER);
        root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(0xff142633);
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(-1, 0, 1);
        stageParams.topMargin = dp(8);
        stageParams.bottomMargin = dp(8);
        root.addView(stage, stageParams);

        TextView hint = new TextView(this);
        hint.setText("Выбери элемент, затем перетаскивай его. Размер меняется ползунком.");
        hint.setTextSize(13);
        root.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        SeekBar sizeBar = new SeekBar(this);
        sizeBar.setMax(180);
        sizeBar.setProgress(80);
        LinearLayout selectors = new LinearLayout(this);
        selectors.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < CONTROL_IDS.length; i++) {
            final int index = i;
            Button choose = new Button(this);
            choose.setText(CONTROL_LABELS[i]);
            choose.setTextSize(10);
            selectors.addView(choose, new LinearLayout.LayoutParams(0, dp(46), 1));
            choose.setOnClickListener(v -> {
                selectedControlIndex[0] = index;
                updateEditorSelection(stage, config, selectedViews, sizeBar);
            });
        }
        root.addView(selectors);

        root.addView(sizeBar, new LinearLayout.LayoutParams(-1, -2));
        TextView sizeLabel = new TextView(this);
        sizeLabel.setText("Размер: 100%");
        sizeLabel.setGravity(Gravity.CENTER);
        root.addView(sizeLabel);
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                double scale = (20 + progress) / 100.0;
                try {
                    JSONObject item = config.getJSONObject(CONTROL_IDS[selectedControlIndex[0]]);
                    item.put("scale", scale);
                    View view = selectedViews[selectedControlIndex[0]];
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)view.getLayoutParams();
                    int base = dp(selectedControlIndex[0] == 0 ? 92 : 64);
                    lp.width = Math.max(dp(24), (int)(base * scale));
                    lp.height = lp.width;
                    view.setLayoutParams(lp);
                    sizeLabel.setText("Размер: " + (20 + progress) + "%");
                } catch (Exception ignored) { }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        View[] views = new View[CONTROL_IDS.length];
        for (int i = 0; i < CONTROL_IDS.length; i++) {
            final int index = i;
            Button control = new Button(this);
            control.setText(i == 0 ? "✥" : new String[]{"", "♪", "»", "●", "Ⅱ"}[i]);
            control.setTextSize(20);
            control.setAllCaps(false);
            JSONObject item = config.optJSONObject(CONTROL_IDS[i]);
            if (item == null) item = new JSONObject();
            double scale = item.optDouble("scale", 1.0);
            float nx = (float)item.optDouble("x", i == 0 ? 0.16 : 0.78);
            float ny = (float)item.optDouble("y", i == 0 ? 0.72 : 0.25 + (i - 1) * 0.16);
            int base = dp(i == 0 ? 92 : 64);
            int side = Math.max(dp(24), (int)(base * scale));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(side, side);
            control.setX(Math.max(0, nx * getResources().getDisplayMetrics().widthPixels - side / 2f));
            control.setY(Math.max(0, ny * getResources().getDisplayMetrics().heightPixels * 0.65f - side / 2f));
            control.setBackgroundTintList(android.content.res.ColorStateList.valueOf(i == 0 ? 0xff426d82 : 0xff31566a));
            stage.addView(control, lp);
            views[i] = control;
            control.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY, startX, startY;
                public boolean onTouch(View view, MotionEvent event) {
                    selectedControlIndex[0] = index;
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        downX = event.getRawX(); downY = event.getRawY();
                        startX = view.getX(); startY = view.getY();
                        updateEditorSelection(stage, config, selectedViews, sizeBar);
                        return true;
                    }
                    if (event.getAction() == MotionEvent.ACTION_MOVE) {
                        float maxX = Math.max(0, stage.getWidth() - view.getWidth());
                        float maxY = Math.max(0, stage.getHeight() - view.getHeight());
                        view.setX(Math.max(0, Math.min(maxX, startX + event.getRawX() - downX)));
                        view.setY(Math.max(0, Math.min(maxY, startY + event.getRawY() - downY)));
                        try {
                            JSONObject item = config.getJSONObject(CONTROL_IDS[index]);
                            item.put("x", (view.getX() + view.getWidth()/2f) / Math.max(1, stage.getWidth()));
                            item.put("y", (view.getY() + view.getHeight()/2f) / Math.max(1, stage.getHeight()));
                        } catch (Exception ignored) {}
                        return true;
                    }
                    return event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL;
                }
            });
        }
        selectedViews[0] = views[0];
        // Keep references for selection and size updates in this editor instance.
        editorViews = views;
        Button save = new Button(this);
        save.setText("Сохранить раскладку");
        save.setOnClickListener(v -> { saveControlLayout(config); showSettingsScreen(); });
        root.addView(save, new LinearLayout.LayoutParams(-1, -2));
        Button reset = new Button(this);
        reset.setText("Сбросить стандартную раскладку");
        reset.setOnClickListener(v -> {
            new File(getFilesDir(), "aquaria_controls.json").delete();
            showControlEditor();
        });
        root.addView(reset, new LinearLayout.LayoutParams(-1, -2));
        Button back = new Button(this);
        back.setText("Назад");
        back.setOnClickListener(v -> showSettingsScreen());
        root.addView(back, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        stage.post(() -> updateEditorSelection(stage, config, selectedViews, sizeBar));
    }

    private final int[] selectedControlIndex = {0};
    private View[] editorViews;
    private View[] selectedViews = new View[5];
    private void updateEditorSelection(FrameLayout stage, JSONObject config, View[] views, SeekBar sizeBar) {
        if (editorViews != null) System.arraycopy(editorViews, 0, views, 0, Math.min(views.length, editorViews.length));
        try {
            JSONObject item = config.getJSONObject(CONTROL_IDS[selectedControlIndex[0]]);
            sizeBar.setProgress(Math.max(0, Math.min(180, (int)Math.round(item.optDouble("scale", 1.0) * 100) - 20)));
        } catch (Exception ignored) {}
        if (views[selectedControlIndex[0]] != null) views[selectedControlIndex[0]].bringToFront();
    }

    private void writeSplashPreferenceForNative() {
        File marker = new File(getFilesDir(), "aquaria_show_splash");
        boolean show = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_SHOW_SPLASH, false);
        try {
            if (show) {
                try (FileOutputStream out = new FileOutputStream(marker)) {
                    out.write('1');
                }
            } else if (marker.exists() && !marker.delete()) {
                android.util.Log.w("AquariaLauncher", "Could not remove splash marker");
            }
        } catch (Exception e) {
            android.util.Log.e("AquariaLauncher", "Could not save splash setting for native game", e);
        }
    }

    private void shareDiagnostics() {
        File logFile = new File(getFilesDir(), "debug.log");
        StringBuilder report = new StringBuilder(256 * 1024);
        report.append("AQUARIA FULL DIAGNOSTIC v4\n");
        report.append("Report time: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", java.util.Locale.US).format(new java.util.Date())).append('\n');
        report.append("\n=== DEVICE / ANDROID ===\n");
        report.append("Manufacturer: ").append(android.os.Build.MANUFACTURER).append('\n');
        report.append("Brand: ").append(android.os.Build.BRAND).append('\n');
        report.append("Model: ").append(android.os.Build.MODEL).append('\n');
        report.append("Device: ").append(android.os.Build.DEVICE).append('\n');
        report.append("Product: ").append(android.os.Build.PRODUCT).append('\n');
        report.append("Hardware: ").append(android.os.Build.HARDWARE).append('\n');
        report.append("Board: ").append(android.os.Build.BOARD).append('\n');
        report.append("Bootloader: ").append(android.os.Build.BOOTLOADER).append('\n');
        report.append("Android release: ").append(android.os.Build.VERSION.RELEASE).append('\n');
        report.append("SDK: ").append(android.os.Build.VERSION.SDK_INT).append('\n');
        report.append("Build ID: ").append(android.os.Build.ID).append('\n');
        report.append("Fingerprint: ").append(android.os.Build.FINGERPRINT).append('\n');
        report.append("Supported ABIs: ").append(java.util.Arrays.toString(android.os.Build.SUPPORTED_ABIS)).append('\n');
        report.append("32-bit ABIs: ").append(java.util.Arrays.toString(android.os.Build.SUPPORTED_32_BIT_ABIS)).append('\n');
        report.append("64-bit ABIs: ").append(java.util.Arrays.toString(android.os.Build.SUPPORTED_64_BIT_ABIS)).append('\n');
        report.append("Processors: ").append(Runtime.getRuntime().availableProcessors()).append('\n');
        report.append("Java VM: ").append(System.getProperty("java.vm.name")).append(' ').append(System.getProperty("java.vm.version")).append('\n');
        report.append("Java version: ").append(System.getProperty("java.version")).append('\n');

        report.append("\n=== APP / PROCESS ===\n");
        report.append("Package: ").append(getPackageName()).append('\n');
        report.append("App process: ").append(android.os.Build.VERSION.SDK_INT >= 28 ? android.app.Application.getProcessName() : getPackageName()).append('\n');
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            report.append("Version name: ").append(pi.versionName).append('\n');
            report.append("Version code: ").append(android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode).append('\n');
            report.append("First install: ").append(pi.firstInstallTime).append('\n');
            report.append("Last update: ").append(pi.lastUpdateTime).append('\n');
        } catch (Exception e) {
            report.append("Package metadata error: ").append(e).append('\n');
        }
        report.append("Native library dir: ").append(getApplicationInfo().nativeLibraryDir).append('\n');
        report.append("Files dir: ").append(getFilesDir().getAbsolutePath()).append('\n');
        report.append("Cache dir: ").append(getCacheDir().getAbsolutePath()).append('\n');

        report.append("\n=== MEMORY / DISPLAY ===\n");
        Runtime rt = Runtime.getRuntime();
        report.append("Java heap total: ").append(rt.totalMemory()).append(" bytes\n");
        report.append("Java heap free: ").append(rt.freeMemory()).append(" bytes\n");
        report.append("Java heap max: ").append(rt.maxMemory()).append(" bytes\n");
        report.append("Native allocated: ").append(android.os.Debug.getNativeHeapAllocatedSize()).append(" bytes\n");
        report.append("Native heap free: ").append(android.os.Debug.getNativeHeapFreeSize()).append(" bytes\n");
        report.append("Native heap size: ").append(android.os.Debug.getNativeHeapSize()).append(" bytes\n");
        try {
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            ((android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mi);
            report.append("System RAM total: ").append(mi.totalMem).append(" bytes\n");
            report.append("System RAM available: ").append(mi.availMem).append(" bytes\n");
            report.append("Low memory: ").append(mi.lowMemory).append('\n');
            report.append("Memory threshold: ").append(mi.threshold).append(" bytes\n");
        } catch (Exception e) { report.append("System memory query failed: ").append(e).append('\n'); }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        report.append("Display: ").append(dm.widthPixels).append('x').append(dm.heightPixels)
                .append(" density=").append(dm.density).append(" dpi=").append(dm.densityDpi)
                .append(" scaledDensity=").append(dm.scaledDensity).append('\n');

        report.append("\n=== STORAGE ===\n");
        appendStorage(report, getFilesDir());
        appendStorage(report, getCacheDir());
        appendStorage(report, android.os.Environment.getDataDirectory());

        report.append("\n=== GAME FILE INVENTORY ===\n");
        String[] gameDirs = {"data", "gfx", "scripts", "mus", "sfx", "vox", "fonts", "shaders"};
        for (String name : gameDirs) {
            File dir = new File(getFilesDir(), name);
            report.append(name).append(": exists=").append(dir.exists()).append(" directory=").append(dir.isDirectory());
            if (dir.isDirectory()) {
                long[] stats = countFiles(dir);
                report.append(" files=").append(stats[0]).append(" bytes=").append(stats[1]);
            }
            report.append('\n');
        }

        report.append("\n=== COMPLETE PRIVATE GAME DIRECTORY INVENTORY ===\n");
        appendFileInventory(report, getFilesDir(), "");

        report.append("\n=== COMPLETE ENGINE LOG ===\n");
        if (logFile.isFile()) {
            report.append("Log path: ").append(logFile.getAbsolutePath()).append('\n');
            report.append("Log bytes: ").append(logFile.length()).append('\n');
            try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
                String line;
                long lineNo = 0;
                while ((line = reader.readLine()) != null) {
                    report.append(String.format(java.util.Locale.US, "%06d ", ++lineNo)).append(line).append('\n');
                }
                report.append("Total log lines: ").append(lineNo).append('\n');
            } catch (Exception e) {
                report.append("LOG READ ERROR: ").append(e).append('\n');
            }
        } else {
            report.append("debug.log does not exist.\n");
        }
        appendLogcat(report);

        report.append("\n=== DIAGNOSTIC LIMITATIONS ===\n");
        report.append("Android launcher cannot read another process' private memory or unrestricted system logcat.\n");
        report.append("Native crash handler appends signal context, CPU registers, /proc/self/status and /proc/self/maps when permitted.\n");
        report.append("A true native stack trace requires successful unwinding or an OS tombstone; register dumps alone are not a backtrace.\n");
        report.append("=== END FULL DIAGNOSTIC ===\n");

        File reportFile = new File(getFilesDir(), "diagnostic-report.txt");
        try (FileOutputStream out = new FileOutputStream(reportFile)) {
            out.write(report.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Не удалось сохранить полный отчёт: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
            return;
        }

        try {
            Uri reportUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", reportFile);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Aquaria full diagnostic v4");
            send.putExtra(Intent.EXTRA_TEXT, "Полный отчёт запуска Aquaria приложен отдельным TXT-файлом без обрезания.");
            send.putExtra(Intent.EXTRA_STREAM, reportUri);
            send.setClipData(android.content.ClipData.newUri(getContentResolver(), "Aquaria diagnostic", reportUri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Отправить полный отчёт Aquaria"));
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Отчёт сохранён, но не удалось открыть отправку: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void appendLogcat(StringBuilder out) {
        out.append("\n=== ANDROID LOGCAT (ACCESSIBLE TO THIS APP) ===\n");
        Process process = null;
        try {
            process = new ProcessBuilder("logcat", "-d", "-v", "threadtime").redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) out.append(line).append('\n');
            }
            out.append("logcat exit code: ").append(process.waitFor()).append('\n');
        } catch (Exception e) {
            out.append("LOGCAT UNAVAILABLE: ").append(e).append('\n');
            if (process != null) process.destroy();
        }
    }
    private void appendStorage(StringBuilder out, File path) {
        try {
            android.os.StatFs stat = new android.os.StatFs(path.getAbsolutePath());
            out.append(path.getAbsolutePath()).append(": total=").append(stat.getTotalBytes())
                    .append(" available=").append(stat.getAvailableBytes())
                    .append(" free=").append(stat.getFreeBytes()).append(" bytes\n");
        } catch (Exception e) {
            out.append(path).append(": storage query failed: ").append(e).append('\n');
        }
    }

    private void appendFileInventory(StringBuilder out, File dir, String relativePath) {
        File[] children = dir.listFiles();
        if (children == null) {
            out.append("UNREADABLE: ").append(relativePath).append('\n');
            return;
        }
        java.util.Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File child : children) {
            String path = relativePath.length() == 0 ? child.getName() : relativePath + "/" + child.getName();
            if (child.isDirectory()) {
                out.append("DIR  ").append(path).append('\n');
                appendFileInventory(out, child, path);
            } else {
                out.append("FILE ").append(path).append(" bytes=").append(child.length())
                        .append(" modified=").append(child.lastModified()).append('\n');
            }
        }
    }
    private long[] countFiles(File dir) {
        long files = 0;
        long bytes = 0;
        File[] children = dir.listFiles();
        if (children == null) return new long[] {0, 0};
        for (File child : children) {
            if (child.isDirectory()) {
                long[] nested = countFiles(child);
                files += nested[0];
                bytes += nested[1];
            } else if (child.isFile()) {
                files++;
                bytes += child.length();
            }
        }
        return new long[] {files, bytes};
    }

    private void showImportScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Aquaria 2.15");
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setText("Выберите корневую папку распакованной Aquaria. Лаунчер скопирует всю папку игры: data, gfx, scripts, музыку, звуки и остальные ресурсы.");
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-1, -2);
        textParams.topMargin = dp(20);
        layout.addView(status, textParams);

        Button choose = new Button(this);
        choose.setText("Выбрать папку Aquaria");
        choose.setOnClickListener(v -> chooseGameFolder());
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = dp(24);
        layout.addView(choose, buttonParams);
        Button logs = new Button(this);
        logs.setText("Поделиться журналом запуска");
        logs.setOnClickListener(v -> shareDiagnostics());
        layout.addView(logs, new LinearLayout.LayoutParams(-1, -2));
        setContentView(layout);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void chooseGameFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_GAME_FOLDER);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_GAME_FOLDER || resultCode != RESULT_OK || data == null) return;
        Uri treeUri = data.getData();
        if (treeUri == null) return;

        try {
            getContentResolver().takePersistableUriPermission(
                    treeUri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) { }

        ProgressDialog progress = new ProgressDialog(this);
        progress.setTitle("Установка Aquaria");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setMessage("Поиск папки игры… 0%");
        progress.setIndeterminate(false);
        progress.setCancelable(false);
        progress.show();

        new Thread(() -> {
            String error = null;
            File staging = new File(getFilesDir(), "game.importing");
            try {
                deleteRecursively(staging);
                String selectedId = DocumentsContract.getTreeDocumentId(treeUri);
                GameFolder game = findGameFolder(treeUri, selectedId, MAX_SEARCH_DEPTH);
                if (game == null) {
                    throw new Exception("Не найдена папка data. Выберите папку Aquaria или папку, внутри которой она находится.");
                }

                // Copy the directory containing data/, not data/ alone. Aquaria loads
                // gfx/, scripts/, mus/, sfx/, vox/ and other paths relative to its root.
                CopyStats stats = calculateStats(treeUri, game.rootDocumentId);
                if (stats.totalFiles == 0) throw new Exception("В найденной папке игры нет файлов.");
                int[] lastPercent = new int[] { -1 };
                publishProgress(progress, 0, lastPercent);
                copyDirectory(treeUri, game.rootDocumentId, staging, stats,
                        new long[] { 0 }, new long[] { 0 }, lastPercent, progress);

                if (!new File(staging, "data").isDirectory()
                        || !new File(staging, "gfx").isDirectory()
                        || !new File(staging, "scripts").isDirectory()
                        || !new File(staging, "mus").isDirectory()
                        || !new File(staging, "sfx").isDirectory()) {
                    throw new Exception("Скопирована не полная папка игры: нужны каталоги data/, gfx/, scripts/, mus/ и sfx/. Выберите корневую папку Aquaria.");
                }

                publishProgress(progress, 99, lastPercent);
                installStagedGame(staging);
                publishProgress(progress, 100, lastPercent);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
                deleteRecursively(staging);
            }

            final String resultError = error;
            runOnUiThread(() -> {
                progress.dismiss();
                if (resultError != null) {
                    status.setText("Не удалось импортировать игру:\n" + resultError
                            + "\n\nНужна полностью распакованная папка Aquaria, а не архив.");
                } else {
                    launchGame();
                }
            });
        }, "AquariaFullGameImport").start();
    }

    private GameFolder findGameFolder(Uri treeUri, String documentId, int depth) throws Exception {
        List<DocumentEntry> children = listChildren(treeUri, documentId);
        for (DocumentEntry entry : children) {
            if ("data".equalsIgnoreCase(entry.name)
                    && DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                return new GameFolder(documentId);
            }
        }
        if (depth <= 0) return null;
        for (DocumentEntry entry : children) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                GameFolder found = findGameFolder(treeUri, entry.documentId, depth - 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private List<DocumentEntry> listChildren(Uri treeUri, String documentId) throws Exception {
        List<DocumentEntry> entries = new ArrayList<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
        String[] columns = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
        };
        try (Cursor cursor = getContentResolver().query(childrenUri, columns, null, null, null)) {
            if (cursor == null) throw new Exception("Android не смог прочитать содержимое выбранной папки.");
            int idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE);
            int sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
            while (cursor.moveToNext()) {
                long size = sizeColumn < 0 || cursor.isNull(sizeColumn) ? -1 : cursor.getLong(sizeColumn);
                entries.add(new DocumentEntry(cursor.getString(idColumn), cursor.getString(nameColumn),
                        cursor.getString(mimeColumn), size));
            }
        }
        return entries;
    }

    private CopyStats calculateStats(Uri treeUri, String documentId) throws Exception {
        CopyStats stats = new CopyStats();
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                CopyStats child = calculateStats(treeUri, entry.documentId);
                stats.totalBytes += child.totalBytes;
                stats.totalFiles += child.totalFiles;
                stats.hasUnknownSize |= child.hasUnknownSize;
            } else {
                stats.totalFiles++;
                if (entry.size < 0) stats.hasUnknownSize = true;
                else stats.totalBytes += entry.size;
            }
        }
        return stats;
    }

    private void copyDirectory(Uri treeUri, String documentId, File target, CopyStats stats,
                               long[] copiedBytes, long[] copiedFiles, int[] lastPercent,
                               ProgressDialog progress) throws Exception {
        if (!target.exists() && !target.mkdirs())
            throw new Exception("Не удалось создать папку " + target.getAbsolutePath());
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            String name = entry.name == null ? "" : entry.name;
            if (name.length() == 0 || ".".equals(name) || "..".equals(name)
                    || name.contains("/") || name.contains("\\"))
                throw new Exception("Недопустимое имя файла в игровой папке.");
            File output = new File(target, name);
            Uri source = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.documentId);
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                copyDirectory(treeUri, entry.documentId, output, stats, copiedBytes,
                        copiedFiles, lastPercent, progress);
            } else {
                copyFile(source, output, stats, copiedBytes, copiedFiles, lastPercent, progress);
            }
        }
    }

    private void copyFile(Uri source, File destination, CopyStats stats, long[] copiedBytes,
                          long[] copiedFiles, int[] lastPercent, ProgressDialog progress) throws Exception {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs())
            throw new Exception("Не удалось создать папку для " + destination.getName());
        InputStream raw = getContentResolver().openInputStream(source);
        if (raw == null) throw new Exception("Не удалось открыть файл " + destination.getName());
        try (InputStream input = new BufferedInputStream(raw);
             OutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
                copiedBytes[0] += count;
                if (!stats.hasUnknownSize && stats.totalBytes > 0) {
                    int percent = (int) Math.min(99, copiedBytes[0] * 100L / stats.totalBytes);
                    publishProgress(progress, percent, lastPercent);
                }
            }
        }
        copiedFiles[0]++;
        if (stats.hasUnknownSize || stats.totalBytes <= 0) {
            int percent = (int) Math.min(99, copiedFiles[0] * 100L / Math.max(1, stats.totalFiles));
            publishProgress(progress, percent, lastPercent);
        }
    }

    private void publishProgress(ProgressDialog progress, int percent, int[] lastPercent) {
        if (lastPercent[0] == percent) return;
        lastPercent[0] = percent;
        runOnUiThread(() -> {
            if (!isFinishing() && progress.isShowing()) {
                progress.setProgress(percent);
                progress.setMessage("Копирование всех игровых файлов: " + percent + "%");
            }
        });
    }

    // Recover a previous install if Android killed the process during the final
    // directory swap. A present destination wins; a missing one is restored.
    private boolean recoverInterruptedInstall() {
        File destination = getFilesDir();
        File backup = new File(destination, "game.backup");
        if (!backup.exists()) return true;
        if (!backup.isDirectory()) {
            android.util.Log.e("AquariaLauncher", "Recovery backup path is not a directory: " + backup);
            return false;
        }
        File[] saved = backup.listFiles();
        if (saved == null) {
            android.util.Log.e("AquariaLauncher", "Cannot list recovery backup: " + backup);
            return false;
        }
        for (File old : saved) {
            File target = new File(destination, old.getName());
            if (target.exists()) {
                // The destination may be a partially copied replacement from
                // the interrupted import. Prefer restoring the saved original.
                deleteRecursively(target);
                if (target.exists()) {
                    android.util.Log.e("AquariaLauncher", "Cannot clear interrupted install entry: " + target);
                    return false;
                }
            }
            if (!old.renameTo(target)) {
                // Preserve the remaining backup; it may be the only complete
                // copy of the user's previous game installation.
                android.util.Log.e("AquariaLauncher", "Cannot restore recovery entry: " + old);
                return false;
            }
        }
        deleteRecursively(backup);
        return !backup.exists();
    }

    private void showRecoveryErrorScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);
        TextView message = new TextView(this);
        message.setText("Не удалось восстановить предыдущую установку Aquaria. Резервная папка сохранена, чтобы не потерять игровые файлы. Освободите место в памяти устройства и повторите восстановление.");
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        layout.addView(message, new LinearLayout.LayoutParams(-1, -2));
        Button retry = new Button(this);
        retry.setText("Повторить восстановление");
        retry.setOnClickListener(v -> {
            if (recoverInterruptedInstall()) recreate();
            else message.setText("Восстановление всё ещё не удалось. Резервные файлы сохранены: проверьте свободное место и доступность памяти устройства.");
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(18);
        layout.addView(retry, params);
        setContentView(layout);
    }

    // Install only after a complete staging copy. Keep old resources until each
    // replacement is in place, and roll back if any rename fails.
    private void installStagedGame(File staging) throws Exception {
        File destination = getFilesDir();
        File backup = new File(destination, "game.backup");
        deleteRecursively(backup);
        if (!backup.mkdirs()) throw new Exception("Не удалось подготовить резервную папку установки.");

        List<String> installed = new ArrayList<>();
        try {
            File[] children = staging.listFiles();
            if (children == null || children.length == 0)
                throw new Exception("Папка временной установки пуста.");
            for (File child : children) {
                File target = new File(destination, child.getName());
                File old = new File(backup, child.getName());
                if (target.exists() && !target.renameTo(old))
                    throw new Exception("Не удалось сохранить прежний ресурс " + child.getName());
                if (!child.renameTo(target)) {
                    if (old.exists()) old.renameTo(target);
                    throw new Exception("Не удалось установить ресурс " + child.getName());
                }
                installed.add(child.getName());
            }
            deleteRecursively(backup);
            deleteRecursively(staging);
        } catch (Exception failure) {
            for (String name : installed) deleteRecursively(new File(destination, name));
            File[] oldFiles = backup.listFiles();
            if (oldFiles != null) {
                for (File old : oldFiles) old.renameTo(new File(destination, old.getName()));
            }
            deleteRecursively(backup);
            throw failure;
        }
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }

    private void launchGame() {
        writeSplashPreferenceForNative();
        gameWasLaunched = true;
        if (launchStatus != null) launchStatus.setText("Aquaria запущена в отдельном процессе. Если движок аварийно завершится, лаунчер останется доступен.");
        startActivity(new Intent(this, AquariaGameActivity.class));
        // Keep the launcher underneath SDLActivity. The game runs in :game,
        // so a native crash cannot terminate this launcher process.
    }

    private static final class GameFolder {
        final String rootDocumentId;
        GameFolder(String rootDocumentId) { this.rootDocumentId = rootDocumentId; }
    }

    private static final class DocumentEntry {
        final String documentId, name, mimeType;
        final long size;
        DocumentEntry(String documentId, String name, String mimeType, long size) {
            this.documentId = documentId; this.name = name; this.mimeType = mimeType; this.size = size;
        }
    }

    private static final class CopyStats {
        long totalBytes, totalFiles;
        boolean hasUnknownSize;
    }
}
