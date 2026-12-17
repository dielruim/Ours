package com.dielruim.ours;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import android.widget.ImageView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Профили двоих: имя и аватарка. Лежат в couples/{id}/profiles/{uid}.
 * Везде, где раньше писалось «Я» и «Партнёр», берём имя отсюда.
 */
public final class Profiles {
    private Profiles() {}

    public static class P {
        public String name = "";
        public String photo = ""; // Base64 JPEG 256x256
    }

    private static final Map<String, P> map = new HashMap<>();
    private static final List<Runnable> listeners = new ArrayList<>();
    private static ListenerRegistration reg;
    private static String startedFor;
    private static boolean ensured;

    // ---------- подписка ----------

    public static void start(Context c) {
        String cid = Prefs.getCoupleId(c);
        if (cid == null) return;
        if (reg != null && cid.equals(startedFor)) return;
        stop();
        startedFor = cid;
        reg = Repo.col(c.getApplicationContext(), "profiles").addSnapshotListener((snap, e) -> {
            if (e != null) {
                Log.e("Profiles", "listen error", e);
                return;
            }
            if (snap == null) return;
            Log.d("Profiles", "couple=" + Prefs.getCoupleId(c) + " me=" + Repo.uid() + " docs=" + snap.size());
            map.clear();
            for (DocumentSnapshot d : snap.getDocuments()) {
                P p = new P();
                Object n = d.get("name");
                Object f = d.get("photo");
                p.name = n == null ? "" : n.toString();
                p.photo = f == null ? "" : f.toString();
                map.put(d.getId(), p);
            }
            for (Runnable r : new ArrayList<>(listeners)) r.run();
        });
    }

    public static void stop() {
        if (reg != null) reg.remove();
        reg = null;
        startedFor = null;
        ensured = false;
        map.clear();
    }

    /** Вызвать из onStart/onViewCreated, чтобы перерисоваться при смене имён. Не забудь removeListener. */
    public static void addListener(Runnable r) { if (!listeners.contains(r)) listeners.add(r); }

    public static void removeListener(Runnable r) { listeners.remove(r); }

    // ---------- имена ----------

    /** Своё имя или «Я», если не задано. */
    public static String myName() {
        String real = myRealName();
        return real.isEmpty() ? "Я" : real;
    }
    public static String partnerUid() {
        String me = Repo.uid();
        for (String k : map.keySet()) if (!k.equals(me)) return k;
        return null;
    }

    /** Своё имя или пустая строка. */
    public static String myRealName() {
        String uid = Repo.uid();
        P p = uid == null ? null : map.get(uid);
        return p == null ? "" : p.name;
    }

    /** Имя партнёра или «Партнёр», если он ещё не задал. */
    public static String partnerName() {
        String real = partnerRealName();
        return real.isEmpty() ? "Партнёр" : real;
    }

    public static String partnerRealName() {
        for (Map.Entry<String, P> e : map.entrySet()) {
            if (!e.getKey().equals(Repo.uid()) && !e.getValue().name.isEmpty()) return e.getValue().name;
        }
        return "";
    }

    /** Имя автора записи по его uid: своё имя или имя партнёра. */
    public static String nameOf(String uid) {
        if (uid == null || uid.isEmpty()) return "";
        if (uid.equals(Repo.uid())) return myName();
        P p = map.get(uid);
        return p != null && !p.name.isEmpty() ? p.name : "Партнёр";
    }

    // ---------- аватарки ----------

    /** Круглая аватарка нужного размера (px): фото профиля или цветная буква. */
    public static Bitmap avatar(String uid, int sizePx) {
        P p = uid == null ? null : map.get(uid);
        if (p != null && !p.photo.isEmpty()) {
            Bitmap raw = Bmp.fromB64(p.photo, sizePx);
            if (raw != null) return Bmp.circle(Bmp.cropSquare(raw, sizePx));
        }
        return Bmp.letterAvatar(nameOf(uid), sizePx);
    }

    public static void setAvatar(ImageView iv, String uid, int sizePx) {
        iv.setImageBitmap(avatar(uid, sizePx));
    }

    // ---------- запись ----------

    public static void saveMine(Context c, String name, String photoB64OrNull) {
        String uid = Repo.uid();
        if (uid == null || Prefs.getCoupleId(c) == null) return;
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        if (photoB64OrNull != null) m.put("photo", photoB64OrNull);
        Repo.col(c.getApplicationContext(), "profiles").document(uid).set(m, SetOptions.merge());
    }

    /** Данные из привязанного Google-аккаунта: {имя, ссылка на фото, e-mail} или null. */
    public static String[] googleInfo(FirebaseUser u) {
        if (u == null) return null;
        for (UserInfo ui : u.getProviderData()) {
            if ("google.com".equals(ui.getProviderId())) {
                return new String[]{
                        ui.getDisplayName() == null ? "" : ui.getDisplayName(),
                        ui.getPhotoUrl() == null ? "" : ui.getPhotoUrl().toString(),
                        ui.getEmail() == null ? "" : ui.getEmail()};
            }
        }
        return null;
    }

    /** Один раз за запуск: если профиль пуст, заполнить из Google (ничего не затирает). */
    public static void ensureMine(Context c) {
        if (ensured) return;
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        String[] g = googleInfo(u);
        if (g == null) return;
        ensured = true;
        importGoogle(c, g[0], g[1], false);
    }

    /** Подтянуть имя и фото из Google. overwrite=true перезаписывает то, что уже есть. */
    public static void importGoogle(Context c, String name, String photoUrl, boolean overwrite) {
        Context app = c.getApplicationContext();
        String uid = Repo.uid();
        if (uid == null || Prefs.getCoupleId(app) == null) return;
        App.IO.execute(() -> {
            Map<String, Object> m = new HashMap<>();
            if (name != null && !name.isEmpty()) m.put("name", name);
            if (photoUrl != null && !photoUrl.isEmpty()) {
                Bitmap bm = download(photoUrl.replaceAll("=s\\d+-c", "=s256-c"));
                if (bm != null) m.put("photo", Bmp.toB64(Bmp.cropSquare(bm, 256), 85));
            }
            if (m.isEmpty()) return;
            DocumentReference ref = Repo.col(app, "profiles").document(uid);
            if (overwrite) {
                ref.set(m, SetOptions.merge());
                return;
            }
            ref.get().addOnSuccessListener(s -> {
                Map<String, Object> add = new HashMap<>();
                for (String k : m.keySet()) {
                    Object cur = s.get(k);
                    if (cur == null || cur.toString().isEmpty()) add.put(k, m.get(k));
                }
                if (!add.isEmpty()) ref.set(add, SetOptions.merge());
            });
        });
    }

    private static Bitmap download(String url) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            try (InputStream in = h.getInputStream()) {
                return BitmapFactory.decodeStream(in);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }
}
