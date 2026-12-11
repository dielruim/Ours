package com.dielruim.ours;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityDrawBinding;

/** Экран рисования: нарисовать и отправить партнёру на виджет. */
public class DrawActivity extends AppCompatActivity {
    private static final int[] COLORS = {
            0xFF212121, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047,
            0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF6D4C41
    };

    private ActivityDrawBinding b;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityDrawBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        for (int color : COLORS) b.colors.addView(dot(color));

        b.btnThin.setOnClickListener(v -> b.draw.setWidth(Ui.dp(this, 3)));
        b.btnMid.setOnClickListener(v -> b.draw.setWidth(Ui.dp(this, 8)));
        b.btnThick.setOnClickListener(v -> b.draw.setWidth(Ui.dp(this, 20)));
        b.btnEraser.setOnClickListener(v -> b.draw.setColor(Color.WHITE));
        b.btnUndo.setOnClickListener(v -> b.draw.undo());
        b.btnClear.setOnClickListener(v -> b.draw.clear());
        b.btnSend.setOnClickListener(v -> send());
    }

    private View dot(int color) {
        View v = new View(this);
        int size = Ui.dp(this, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 4), Ui.dp(this, 5), Ui.dp(this, 4));
        v.setLayoutParams(lp);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(Ui.dp(this, 1), 0x33000000);
        v.setBackground(g);
        v.setOnClickListener(x -> b.draw.setColor(color));
        return v;
    }

    private void send() {
        if (b.draw.isEmpty()) {
            Ui.toast(this, "Сначала нарисуй что-нибудь");
            return;
        }
        b.btnSend.setEnabled(false);
        String b64 = Bmp.toB64(b.draw.toBitmap(640), 88);
        Postcards.sendB64(this, b64, "drawing", err -> {
            if (err == null) {
                Ui.toast(this, "Отправлено! " + Profiles.partnerName() + " увидит рисунок на виджете");
                finish();
            } else {
                b.btnSend.setEnabled(true);
                Ui.toast(this, err);
            }
        });
    }
}
