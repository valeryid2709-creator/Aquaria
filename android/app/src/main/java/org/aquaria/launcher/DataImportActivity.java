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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Switch;

import org.libsdl.app.SDLActivity;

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
        title.setText("Aquaria 2.10 — диагностика");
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

        Button back = new Button(this);
        back.setText("Назад");
        back.setOnClickListener(v -> showMainScreen());
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(-1, -2);
        backParams.topMargin = dp(20);
        layout.addView(back, backParams);
        setContentView(layout);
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
        if (!logFile.isFile()) {
            android.widget.Toast.makeText(this, "Журнал пока не создан. Сначала запустите игру.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
            ArrayList<String> lines = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);

            // Keep the report bounded while preserving the crash signature,
            // recent engine milestones, errors, and the final log tail.
            boolean[] keep = new boolean[lines.size()];
            int n = lines.size();
            int selected = 0;
            int tailStart = Math.max(0, n - 24);
            for (int i = tailStart; i < n; i++) keep[i] = true;

            String[] crashMarkers = {
                    "=== AQUARIA FATAL NATIVE CRASH ===", "Signal:", "Fault address:",
                    "PC:", "LR:", "SP:", "PC module offset:", "=== END NATIVE CRASH ==="
            };
            for (int i = Math.max(0, n - 500); i < n; i++) {
                String value = lines.get(i);
                for (String marker : crashMarkers) {
                    if (value.contains(marker)) { keep[i] = true; break; }
                }
            }

            String[] phaseMarkers = {
                    "Aquaria startup:", "Aquaria loading stage:", "ANDROID_DIAG:",
                    "SDL", "EGL", "OpenGL", "Lua", "lua", "ERROR", "Error"
            };
            int phaseAdded = 0;
            for (int i = n - 1; i >= Math.max(0, n - 500) && phaseAdded < 14; i--) {
                String value = lines.get(i);
                for (String marker : phaseMarkers) {
                    if (value.contains(marker)) {
                        if (!keep[i]) phaseAdded++;
                        keep[i] = true;
                        break;
                    }
                }
            }

            String[] detailMarkers = {
                    "FAILED TO LOAD", "Could not find", "Line:", "loading wavy",
                    "FATAL", "abort", "ABORT", "SIG"
            };
            int detailAdded = 0;
            for (int i = n - 1; i >= Math.max(0, n - 320) && detailAdded < 10; i--) {
                String value = lines.get(i);
                for (String marker : detailMarkers) {
                    if (value.contains(marker)) {
                        if (!keep[i]) detailAdded++;
                        keep[i] = true;
                        break;
                    }
                }
            }

            // Include the complete most recent native crash block if present.
            for (int i = n - 1; i >= Math.max(0, n - 500); i--) {
                if (lines.get(i).contains("=== AQUARIA FATAL NATIVE CRASH ===")) {
                    for (int k = i; k < Math.min(n, i + 12); k++) keep[k] = true;
                    break;
                }
            }

            for (boolean include : keep) if (include) selected++;
            content.append("AQUARIA DIAGNOSTIC v3\n");
            content.append("Device: ").append(android.os.Build.MANUFACTURER).append(' ')
                    .append(android.os.Build.MODEL).append("; Android ")
                    .append(android.os.Build.VERSION.SDK_INT).append("; ABI ")
                    .append(java.util.Arrays.toString(android.os.Build.SUPPORTED_ABIS)).append('\n');
            content.append("Log lines: ").append(n).append("; included: ").append(selected).append('\n');
            content.append("--- SELECTED LOG ---\n");
            for (int i = 0; i < n; i++) {
                if (keep[i]) content.append(lines.get(i)).append('\n');
            }
            content.append("--- END REPORT ---\n");
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Не удалось прочитать журнал: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Aquaria Android diagnostic v3");
        send.putExtra(Intent.EXTRA_TEXT, content.toString());
        startActivity(Intent.createChooser(send, "Отправить журнал Aquaria"));
    }

    private void showImportScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Aquaria 2.10");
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
        startActivity(new Intent(this, SDLActivity.class));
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
