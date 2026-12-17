package org.aquaria.launcher;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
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
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        File gameData = new File(getFilesDir(), "data");
        if (gameData.isDirectory()) {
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
        status.setText("Для запуска нужны игровые файлы из вашей копии Aquaria. Нажмите кнопку и выберите папку игры, внутри которой находится папка data. Файлы будут скопированы во внутреннюю память приложения.");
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
            // The import itself only needs the temporary read grant.
        }

        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Копирование файлов Aquaria…");
        progress.setCancelable(false);
        progress.show();

        new Thread(() -> {
            String error = null;
            try {
                String rootId = findGameRoot(treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri), 2);
                if (rootId == null) {
                    throw new Exception("В выбранной папке не найдена папка data. Выберите папку Aquaria, а не папку загрузок или архив.");
                }
                copyDirectory(treeUri, rootId, getFilesDir());
                if (!new File(getFilesDir(), "data").isDirectory()) {
                    throw new Exception("Копирование завершилось, но папка data не появилась. Проверьте исходные файлы игры.");
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }

            final String resultError = error;
            runOnUiThread(() -> {
                progress.dismiss();
                if (resultError != null) {
                    status.setText("Не удалось импортировать игру:\n" + resultError
                            + "\n\nПопробуйте выбрать папку Aquaria, содержащую data.");
                } else {
                    launchGame();
                }
            });
        }, "AquariaDataImport").start();
    }

    private String findGameRoot(Uri treeUri, String documentId, int depth) throws Exception {
        if (hasDataFolder(treeUri, documentId)) {
            return documentId;
        }
        if (depth <= 0) {
            return null;
        }
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                String found = findGameRoot(treeUri, entry.documentId, depth - 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private boolean hasDataFolder(Uri treeUri, String documentId) throws Exception {
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            if ("data".equalsIgnoreCase(entry.name)
                    && DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                return true;
            }
        }
        return false;
    }

    private List<DocumentEntry> listChildren(Uri treeUri, String documentId) throws Exception {
        List<DocumentEntry> entries = new ArrayList<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
        String[] columns = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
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
            while (cursor.moveToNext()) {
                entries.add(new DocumentEntry(
                        cursor.getString(idColumn),
                        cursor.getString(nameColumn),
                        cursor.getString(mimeColumn)));
            }
        }
        return entries;
    }

    private void copyDirectory(Uri treeUri, String documentId, File target) throws Exception {
        if (!target.exists() && !target.mkdirs()) {
            throw new Exception("Не удалось создать папку " + target.getAbsolutePath());
        }
        for (DocumentEntry entry : listChildren(treeUri, documentId)) {
            String safeName = new File(entry.name == null ? "" : entry.name).getName();
            if (safeName.length() == 0 || ".".equals(safeName) || "..".equals(safeName)) {
                continue;
            }
            File destination = new File(target, safeName);
            Uri sourceUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, entry.documentId);
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) {
                copyDirectory(treeUri, entry.documentId, destination);
            } else {
                copyFile(sourceUri, destination);
            }
        }
    }

    private void copyFile(Uri sourceUri, File destination) throws Exception {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new Exception("Не удалось создать папку для файла " + destination.getName());
        }
        try (InputStream input = new BufferedInputStream(
                     getContentResolver().openInputStream(sourceUri));
             OutputStream output = new FileOutputStream(destination)) {
            if (input == null) {
                throw new Exception("Не удалось открыть файл " + destination.getName());
            }
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        }
    }

    private void launchGame() {
        startActivity(new Intent(this, SDLActivity.class));
        finish();
    }

    private static final class DocumentEntry {
        final String documentId;
        final String name;
        final String mimeType;

        DocumentEntry(String documentId, String name, String mimeType) {
            this.documentId = documentId;
            this.name = name;
            this.mimeType = mimeType;
        }
    }
}
