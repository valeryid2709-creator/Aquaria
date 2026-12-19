package org.aquaria.launcher;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.libsdl.app.SDLActivity;

/** Lightweight native overlay; remains available over every game screen, including the title menu. */
public final class AquariaGameActivity extends SDLActivity {
    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().post(this::installGameMenuButton);
    }

    private void installGameMenuButton() {
        View content = findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) content;
        if (root.findViewWithTag("aquaria_game_menu") != null) return;

        TextView menu = new TextView(this);
        menu.setTag("aquaria_game_menu");
        menu.setText("☰");
        menu.setTextSize(25);
        menu.setTypeface(Typeface.DEFAULT_BOLD);
        menu.setTextColor(Color.WHITE);
        menu.setGravity(Gravity.CENTER);
        menu.setBackgroundColor(0xcc172633);
        menu.setElevation(dp(8));
        menu.setContentDescription("Меню Aquaria");
        menu.setOnClickListener(v -> showGameMenu());

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(52), dp(48), Gravity.TOP | Gravity.RIGHT);
        params.topMargin = dp(10);
        params.rightMargin = dp(10);
        root.addView(menu, params);
        menu.bringToFront();
    }

    private void showGameMenu() {
        new AlertDialog.Builder(this)
                .setTitle("Меню Aquaria")
                .setItems(new String[] {
                        "Продолжить игру",
                        "Скачать TXT-отчёт запуска",
                        "Выйти в лаунчер"
                }, (dialog, which) -> {
                    if (which == 0) {
                        dialog.dismiss();
                    } else if (which == 1) {
                        Intent report = new Intent(this, DataImportActivity.class);
                        report.putExtra(DataImportActivity.EXTRA_SHARE_REPORT, true);
                        report.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(report);
                    } else if (which == 2) {
                        finish();
                    }
                })
                .show();
    }
}
