package com.dielruim.ours;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * «Открытки»: каждый может отправить партнёру одну картинку (фото или рисунок),
 * новая заменяет старую. Лежит в couples/{id}/postcards/{uid отправителя}, Base64 JPEG
 * (до ~100 КБ, бесплатно, без Firebase Storage). Открытка партнёра кэшируется для виджета.
 */
public final class Postcards {
    private Postcards() {}

    public static class Card {
        public String uid = "";
        public String b64 = "";
        public String kind = "";
        public String fromName = "";
        public long at;
    }

    public interface Done { void done(String errorOrNull); }

    private static final Map<String, Card> cards = new HashMap<>();
    private static final List<Runnable> listeners = new ArrayList<>();
    private static ListenerRegistration reg;
    private static String startedFor;

    // ---------- подписка (пока живёт процесс приложения) ----------

    public static void start(Context c) {
        String cid = Prefs.getCoupleId(c);
        if (cid == null) return;
        if (reg != null && cid.equals(startedFor)) return;
        stop();
        startedFor = cid;
        Context app = c.getApplicationContext();
        reg = Repo.col(app, "postcards").addSnapshotListener((snap, e) -> {
            if (snap == null) return;
            apply(app, snap);
            for (Runnable r : new ArrayList<>(listeners)) r.run();
        });
    }

    public static void stop() {
        if (reg != null) reg.remove();
        reg = null;
        startedFor = null;
        cards.clear();
    }

    public static void addListener(Runnable r) { if (!listeners.contains(r)) listeners.add(r); }

    public static void removeListener(Runnable r) { listeners.remove(r); }

    /** Разовая загрузка для фонового воркера. Вызывать НЕ на главном потоке. */
    public static void fetchBlocking(Context c) throws Exception {
        Context app = c.getApplicationContext();
        QuerySnapshot snap = Tasks.await(Repo.col(app, "postcards").get(), 20, TimeUnit.SECONDS);
        apply(app, snap);
    }

    private static void apply(Context app, QuerySnapshot snap) {
        cards.clear();
        for (DocumentSnapshot d : snap.getDocuments()) {
            Card k = new Card();
            k.uid = d.getId();
            k.b64 = str(d, "b64");
            k.kind = str(d, "kind");
            k.fromName = str(d, "fromName");
            Long at = d.getLong("updatedAt");
            k.at = at == null ? 0 : at;
            cards.put(k.uid, k);
        }
        Card p = partner();
        SharedPreferences sp = prefs(app);
        long old = sp.getLong("at", -1);
        long now = p == null ? 0 : p.at;
        if (old != now) {
            if (p == null) sp.edit().clear().apply();
            else sp.edit().putString("b64", p.b64).putString("name", p.fromName).putLong("at", p.at).apply();
            PostcardWidget.refreshAll(app);
        }
    }

    // ---------- чтение ----------

    public static Card mine() {
        return cards.get(Repo.uid());
    }

    /** Самая свежая открытка не от меня. */
    public static Card partner() {
        Card best = null;
        for (Card k : cards.values()) {
            if (k.uid.equals(Repo.uid()) || k.b64.isEmpty()) continue;
            if (best == null || k.at > best.at) best = k;
        }
        return best;
    }

    /** Последняя открытка партнёра из локального кэша (для виджета). */
    public static Card cached(Context c) {
        SharedPreferences sp = prefs(c);
        String b = sp.getString("b64", "");
        if (b.isEmpty()) return null;
        Card k = new Card();
        k.b64 = b;
        k.fromName = sp.getString("name", "");
        k.at = sp.getLong("at", 0);
        return k;
    }

    // ---------- отправка ----------

    public static void sendB64(Context c, String b64, String kind, Done cb) {
        Context app = c.getApplicationContext();
        String uid = Repo.uid();
        if (uid == null || Prefs.getCoupleId(app) == null) {
            cb.done("Сначала создай пару");
            return;
        }
        if (b64.length() > 900_000) {
            cb.done("Картинка слишком большая, выбери другую");
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("b64", b64);
        m.put("kind", kind);
        m.put("updatedAt", System.currentTimeMillis());
        m.put("fromName", Profiles.myRealName());
        Repo.col(app, "postcards").document(uid).set(m)
                .addOnSuccessListener(x -> cb.done(null))
                .addOnFailureListener(e -> cb.done(e.getMessage() == null ? "Ошибка отправки" : e.getMessage()));
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("ours_postcard", Context.MODE_PRIVATE);
    }

    private static String str(DocumentSnapshot d, String key) {
        Object o = d.get(key);
        return o == null ? "" : o.toString();
    }
}
