package com.dielruim.ours;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityPairBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Стартовый экран: создать пару (получить код) или присоединиться по коду партнёра. */
public class PairActivity extends AppCompatActivity {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private ActivityPairBinding b;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Prefs.getCoupleId(this) != null && Repo.uid() != null) {
            go();
            return;
        }
        b = ActivityPairBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.createBtn.setOnClickListener(v -> ensureAuth(this::createCouple));
        b.joinBtn.setOnClickListener(v -> ensureAuth(this::joinCouple));
    }

    private void go() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void busy(boolean on) {
        b.progress.setVisibility(on ? View.VISIBLE : View.GONE);
        b.createBtn.setEnabled(!on);
        b.joinBtn.setEnabled(!on);
        if (on) b.errorText.setVisibility(View.GONE);
    }

    private void error(String msg) {
        busy(false);
        b.errorText.setText(msg);
        b.errorText.setVisibility(View.VISIBLE);
    }

    private void ensureAuth(Runnable next) {
        busy(true);
        if (Repo.uid() != null) {
            next.run();
            return;
        }
        FirebaseAuth.getInstance().signInAnonymously()
                .addOnSuccessListener(r -> next.run())
                .addOnFailureListener(e -> error("Не удалось войти: " + e.getMessage()
                        + "\nПроверь, что в Firebase включён анонимный вход и есть интернет."));
    }

    private String genCode() {
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(ALPHABET.charAt(r.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    private void createCouple() {
        String uid = Repo.uid();
        String code = genCode();
        DocumentReference couple = Repo.db().collection("couples").document();

        Map<String, Object> data = new HashMap<>();
        data.put("members", Collections.singletonList(uid));
        data.put("code", code);
        data.put("createdAt", System.currentTimeMillis());

        Map<String, Object> codeDoc = new HashMap<>();
        codeDoc.put("coupleId", couple.getId());

        WriteBatch wb = Repo.db().batch();
        wb.set(couple, data);
        wb.set(Repo.db().collection("codes").document(code), codeDoc);
        wb.commit()
                .addOnSuccessListener(x -> {
                    Prefs.setCoupleId(this, couple.getId());
                    go();
                })
                .addOnFailureListener(e -> error("Не удалось создать пару: " + e.getMessage()));
    }

    private void joinCouple() {
        String uid = Repo.uid();
        String code = b.codeInput.getText() == null ? "" : b.codeInput.getText().toString()
                .trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (code.length() < 6) {
            error("Введи код приглашения");
            return;
        }
        Repo.db().collection("codes").document(code).get()
                .addOnSuccessListener(doc -> {
                    String cid = doc.exists() ? doc.getString("coupleId") : null;
                    if (cid == null) {
                        error("Код не найден");
                        return;
                    }
                    DocumentReference couple = Repo.db().collection("couples").document(cid);
                    couple.update("members", FieldValue.arrayUnion(uid))
                            .addOnSuccessListener(x -> {
                                Prefs.setCoupleId(this, cid);
                                go();
                            })
                            .addOnFailureListener(e -> error("Не удалось присоединиться: в этой паре уже двое "
                                    + "или нет доступа.\n" + e.getMessage()));
                })
                .addOnFailureListener(e -> error("Ошибка: " + e.getMessage()));
    }
}
