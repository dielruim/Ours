package com.dielruim.ours;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityDrawBinding;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/** Экран рисования: кисти, фигуры, эмодзи, текст, фон, свой цвет, назад/вперёд. */
public class DrawActivity extends AppCompatActivity {
    private static final int[] COLORS = {
            0xFF212121, 0xFFFFFFFF, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047,
            0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF6D4C41
    };
    private static final String[] EMOJI = {
            "❤️", "💕", "💖", "😍", "🥰", "😘", "😊", "😂", "🥺", "😴", "🤗", "😎",
            "🌹", "🌸", "🌼", "🍀", "⭐", "✨", "🔥", "☀️", "🌙", "🌈", "☁️", "❄️",
            "🎁", "🎂", "🍕", "☕", "🍓", "🍰", "🐱", "🐶", "🐻", "🦋", "👑", "💌"
    };
    private static final String[] TOOL_NAMES = {
            "Кисть", "Маркер", "Неон", "Точки", "Ластик", "Линия", "Рамка", "Круг", "Сердце", "Эмодзи", "Текст"
    };
    private static final DrawView.Tool[] TOOLS = {
            DrawView.Tool.PEN, DrawView.Tool.MARKER, DrawView.Tool.NEON, DrawView.Tool.DOTS,
            DrawView.Tool.ERASER, DrawView.Tool.LINE, DrawView.Tool.RECT, DrawView.Tool.OVAL,
            DrawView.Tool.HEART, DrawView.Tool.STAMP, DrawView.Tool.STAMP
    };

    private ActivityDrawBinding b;
    private int currentColor = COLORS[0];
    private int customColor = Color.TRANSPARENT;   // прозрачный = ещё не выбирали
    private View customDot;
    private final List<View> dots = new ArrayList<>();
    private final List<Integer> dotColors = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityDrawBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        // история
        b.draw.setListener(this::updateHistoryButtons);
        updateHistoryButtons();
        b.btnUndo.setOnClickListener(v -> b.draw.undo());
        b.btnRedo.setOnClickListener(v -> b.draw.redo());
        b.btnClear.setOnClickListener(v -> b.draw.clear());

        // инструменты
        for (int i = 0; i < TOOL_NAMES.length; i++) {
            Chip chip = new Chip(this);
            chip.setText(TOOL_NAMES[i]);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            final int idx = i;
            chip.setOnClickListener(v -> selectTool(idx));
            b.tools.addView(chip);
        }

        // цвета: сначала «свой цвет», потом готовые
        customDot = makeDot(0, true);
        b.colors.addView(customDot);
        for (int c : COLORS) {
            View d = makeDot(c, false);
            dots.add(d);
            dotColors.add(c);
            b.colors.addView(d);
        }
        applyColor(COLORS[0]);

        // размер
        b.sizeBar.setProgress(6);
        b.draw.setWidth(Ui.dp(this, 8));
        b.sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                b.draw.setWidth(Ui.dp(DrawActivity.this, p + 2));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });

        b.fillCheck.setOnCheckedChangeListener((v, on) -> b.draw.setFill(on));
        b.btnBg.setOnClickListener(v -> ColorPick.show(this, Color.WHITE, b.draw::setBackgroundFill));
        b.btnSend.setOnClickListener(v -> send());
    }

    private void updateHistoryButtons() {
        b.btnUndo.setEnabled(b.draw.canUndo());
        b.btnRedo.setEnabled(b.draw.canRedo());
    }

    private void selectTool(int idx) {
        b.draw.setTool(TOOLS[idx]);
        String name = TOOL_NAMES[idx];
        if (name.equals("Эмодзи")) {
            pickEmoji();
        } else if (name.equals("Текст")) {
            askText();
        }
    }

    private void pickEmoji() {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        int pad = Ui.dp(this, 12);
        grid.setPadding(pad, pad, pad, pad);
        AlertDialog[] dlg = new AlertDialog[1];
        for (String e : EMOJI) {
            TextView t = new TextView(this);
            t.setText(e);
            t.setTextSize(28);
            t.setGravity(android.view.Gravity.CENTER);
            t.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
            t.setOnClickListener(v -> {
                b.draw.setStamp(e);
                Ui.toast(this, "Нажимай на рисунок, чтобы поставить");
                dlg[0].dismiss();
            });
            grid.addView(t);
        }
        dlg[0] = new MaterialAlertDialogBuilder(this)
                .setTitle("Выбери эмодзи")
                .setView(grid)
                .setNegativeButton("Отмена", null)
                .create();
        dlg[0].show();
    }

    private void askText() {
        EditText in = new EditText(this);
        in.setHint("Надпись");
        in.setSingleLine(true);
        LinearLayout box = new LinearLayout(this);
        int pad = Ui.dp(this, 24);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(in, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Текст")
                .setView(box)
                .setPositiveButton("Готово", (d, w) -> {
                    String s = in.getText().toString().trim();
                    if (s.isEmpty()) return;
                    b.draw.setStamp(s);
                    Ui.toast(this, "Нажимай на рисунок, чтобы поставить. Размер: ползунок");
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ---------- цвета ----------

    private View makeDot(int color, boolean custom) {
        View v = new View(this);
        int size = Ui.dp(this, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 4), Ui.dp(this, 5), Ui.dp(this, 4));
        v.setLayoutParams(lp);
        if (custom) {
            customDot = v;
            paintCustomDot(false);
            v.setOnClickListener(x -> ColorPick.show(this,
                    customColor == Color.TRANSPARENT ? currentColor : customColor, c -> {
                        customColor = c;
                        applyColor(c);
                    }));
        } else {
            v.setOnClickListener(x -> applyColor(color));
        }
        return v;
    }

    private void paintCustomDot(boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (customColor == Color.TRANSPARENT) {
            g.setGradientType(GradientDrawable.SWEEP_GRADIENT);
            g.setColors(new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
                    0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
        } else {
            g.setColor(customColor);
        }
        g.setStroke(Ui.dp(this, selected ? 3 : 1), selected ? 0xFF888888 : 0x33000000);
        customDot.setBackground(g);
    }

    private void applyColor(int c) {
        currentColor = c;
        b.draw.setColor(c);
        for (int i = 0; i < dots.size(); i++) {
            boolean sel = dotColors.get(i) == c;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(dotColors.get(i));
            g.setStroke(Ui.dp(this, sel ? 3 : 1), sel ? 0xFF888888 : 0x33000000);
            dots.get(i).setBackground(g);
        }
        paintCustomDot(customColor != Color.TRANSPARENT && customColor == c);
    }

    // ---------- отправка ----------

    private void send() {
        if (b.draw.isEmpty()) {
            Ui.toast(this, "Сначала нарисуй что-нибудь");
            return;
        }
        b.btnSend.setEnabled(false);
        String b64 = Bmp.toB64(b.draw.toBitmap(640), 88);
        Postcards.sendB64(this, b64, "drawing", err -> {
            if (err == null) {
                Ui.toast(this, "Отправлено! Партнёр увидит рисунок на виджете");
                finish();
            } else {
                b.btnSend.setEnabled(true);
                Ui.toast(this, err);
            }
        });
    }
}
