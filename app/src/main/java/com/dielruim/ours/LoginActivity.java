package com.dielruim.ours;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityLoginBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Первый экран приложения: вход через Google. Можно пропустить (тогда аккаунт анонимный и
 * данные могут пропасть при переустановке), привязать Google позже можно в «Профиле».
 */
public class LoginActivity extends AppCompatActivity {
    private ActivityLoginBinding b;

    private SharedPreferences sp() {
        return getSharedPreferences("ours_login", Context.MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if ((u != null && !u.isAnonymous()) || sp().getBoolean("skipped", false)) {
            proceed();
            return;
        }
        b = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());

        b.btnGoogle.setOnClickListener(v -> {
            busy(true);
            AuthHelper.signInWithGoogle(this, new AuthHelper.Result() {
                @Override public void ok() { proceed(); }
                @Override public void fail(String message) { error(message); }
            });
        });
        b.btnSkip.setOnClickListener(v -> {
            sp().edit().putBoolean("skipped", true).apply();
            busy(true);
            proceed();
        });
    }

    private void busy(boolean on) {
        b.progress.setVisibility(on ? View.VISIBLE : View.GONE);
        b.btnGoogle.setEnabled(!on);
        b.btnSkip.setEnabled(!on);
        if (on) b.error.setVisibility(View.GONE);
    }

    private void error(String msg) {
        busy(false);
        b.error.setText(msg);
        b.error.setVisibility(View.VISIBLE);
    }

    /** Убеждаемся, что есть пользователь Firebase, затем: есть пара -> главный экран, иначе ищем пару или создаём. */
    private void proceed() {
        if (Repo.uid() == null) {
            FirebaseAuth.getInstance().signInAnonymously()
                    .addOnSuccessListener(r -> afterAuth())
                    .addOnFailureListener(e -> {
                        if (b == null) {
                            startActivity(new Intent(this, PairActivity.class));
                            finish();
                        } else {
                            error("Не удалось войти: " + e.getMessage());
                        }
                    });
        } else {
            afterAuth();
        }
    }

    private void afterAuth() {
        if (Prefs.getCoupleId(this) != null) {
            open(MainActivity.class);
        } else {
            AuthHelper.recoverCouple(this, () -> open(MainActivity.class), () -> open(PairActivity.class));
        }
    }

    private void open(Class<?> cls) {
        startActivity(new Intent(this, cls));
        finish();
    }
}
