package org.aquaria.launcher;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.libsdl.app.SDLActivity;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class DataImportActivity extends Activity {
    private static final int REQUEST_GAME_FOLDER = 4102;
    private static final int MAX_SEARCH_DEPTH = 2;
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        File gameData = new File(getFilesDir(), "data");
        if (gameData.isDirectory() && hasChildren(gameData)) {
            launchGame();
            return;
        }
        showImportScreen();
    }

    private void showImportScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = dp(24);
        layout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Aquaria для Android");
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setText("Выберите папку Aquaria или папку, внутри которой находится папка игры. Лаунчер скопирует только игровые файлы из data, не трогая остальные папки и архивы.");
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
        if (requestCode != REQUEST_GAME_FOLDER || resultCode != RESULT_OK || data == null) {
            return;
        }

        Uri treeUri = data.getData();
        if (treeUri == null) {
            return;
        }

        try {
            getContentResolver().takePersistableUriPermission(
                    treeUri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            // The temporary read grant is sufficient for this import.
        }

        ProgressDialog progress = new ProgressDialog(this);
        progress.setTitle("Установка Aquaria");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setMessage("Поиск папки data… 0%");
        progress.setIndeterminate(false);
        progress.setCancelable(false);
        progress.show();

        new Thread(() -> {
            String error = null;
            File staging = new File(getFilesDir(), "data.importing");
            try {
                deleteRecursively(staging);
                String dataId = findDataFolder(treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri), MAX_SEARCH_DEPTH);
                if (dataId == null) {
                    throw new Exception("Папка data не найдена. Выберите распакованную папку Aquaria, а не сам архив.");
                }

                // Calculate the total first so the percentage reflects real copy progress.
                CopyStats stats = calculateStats(treeUri, dataId);
                if (stats.totalFiles == 0) {
                    throw new Exception("В папке data не найдено файлов игры.");
                }
                int[] lastPercent = new int[] { -1 };
                publishProgress(progress, 0, lastPercent);

                // Copy only the actual game data, not the selected parent or sibling files.
                copyDirectory(treeUri, dataId, staging, stats,
                        new long[] { 0 }, new long[] { 0 }, lastPercent, progress);

                if (!hasChildren(staging)) {
                    throw new Exception("Папка data оказалась пустой. Возможно, выбрана не та папка игры.");
                }

                publishProgress(progress, 99, lastPercent);
                File destination = new File(getFilesDir(), "data");
                deleteRecursively(destination);
                if (!staging.renameTo(destination)) {
                    throw new Exception("Не удалось завершить установку игровых файлов во внутреннюю память.");
                }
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
                            + "\n\nПроверьте, что архив полностью распакован и внутри data находятся файлы игры.");
                } else {
                    launchGame();
                }
            });
        }, "AquariaDataImport").start();
    }

    private String findDataFolder(Uri treeUri, String documentId, int depth) throws Exception {
        List<DocumentEntry> children = listChildren(treeUri, documentId);
        for (DocumentEntry entry : children) {
            if ("data".equalsIgnoreCase(entry.name)
                    && DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                return entry.documentId;
            }
        }
        if (depth <= 0) {
            return null;
        }
        for (DocumentEntry entry : children) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                String found = findDataFolder(treeUri, entry.documentId, depth - 1);
                if (found != null) {
                    return found;
                }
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
            if (cursor == null) {
                throw new Exception("Проводник Android не вернул содержимое выбранной папки.");
            }
            int idColumn = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameColumn = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeColumn = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_MIME_TYPE);
            int sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
            while (cursor.moveToNext()) {
                long size = sizeColumn < 0 || cursor.isNull(sizeColumn)
                        ? -1 : cursor.getLong(sizeColumn);
                entries.add(new DocumentEntry(
                        cursor.getString(idColumn),
                        cursor.getString(nameColumn),
                        cursor.getString(mimeColumn),
                        size));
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

    private void copyDirectory(Uri treeUri, String documentId, File target,
                               CopyStats stats, long[] copiedBytes, long[] copiedFiles,
                               int[] lastPercent, ProgressDialog progress) throws Exception {
        if (!target.exists() && !target.mkdirs()) {
            throw new Exception("Не удалось создать папку " + target.getAbsolutePath());
        }
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            String safeName = new File(entry.name == null ? "" : entry.name).getName();
            if (safeName.length() == 0 || ".".equals(safeName) || "..".equals(safeName)) continue;
            File destination = new File(target, safeName);
            Uri sourceUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.documentId);
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                copyDirectory(treeUri, entry.documentId, destination, stats,
                        copiedBytes, copiedFiles, lastPercent, progress);
            } else {
                copyFile(sourceUri, destination, stats, copiedBytes, copiedFiles,
                        lastPercent, progress);
            }
        }
    }

    private void copyFile(Uri sourceUri, File destination, CopyStats stats,
                          long[] copiedBytes, long[] copiedFiles, int[] lastPercent,
                          ProgressDialog progress) throws Exception {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new Exception("Не удалось создать папку для файла " + destination.getName());
        }
        InputStream rawInput = getContentResolver().openInputStream(sourceUri);
        if (rawInput == null) {
            throw new Exception("Не удалось открыть файл " + destination.getName());
        }
        try (InputStream input = new BufferedInputStream(rawInput);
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
            int percent = (int) Math.min(99,
                    copiedFiles[0] * 100L / Math.max(1, stats.totalFiles));
            publishProgress(progress, percent, lastPercent);
        }
    }

    private void publishProgress(ProgressDialog progress, int percent, int[] lastPercent) {
        if (lastPercent[0] == percent) return;
        lastPercent[0] = percent;
        runOnUiThread(() -> {
            if (!isFinishing() && progress.isShowing()) {
                progress.setProgress(percent);
                progress.setMessage("Копирование игровых файлов: " + percent + "%");
            }
        });
    }

    private boolean hasChildren(File directory) {
        File[] children = directory.listFiles();
        return children != null && children.length > 0;
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        // Best effort cleanup; a failed delete will be reported when staging is reused.
        file.delete();
    }

    private void launchGame() {
        startActivity(new Intent(this, SDLActivity.class));
        finish();
    }

    private static final class DocumentEntry {
        final String documentId;
        final String name;
        final String mimeType;
        final long size;

        DocumentEntry(String documentId, String name, String mimeType, long size) {
            this.documentId = documentId;
            this.name = name;
            this.mimeType = mimeType;
            this.size = size;
        }
    }

    private static final class CopyStats {
        long totalBytes;
        long totalFiles;
        boolean hasUnknownSize;
    }
}
