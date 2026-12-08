package com.dielruim.ours;

import android.content.Context;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Вся работа с Firestore: данные пары лежат в couples/{coupleId}/... */
public final class Repo {
    private Repo() {}

    public static FirebaseFirestore db() { return FirebaseFirestore.getInstance(); }

    public static String uid() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u == null ? null : u.getUid();
    }

    public static DocumentReference couple(Context c) {
        return db().collection("couples").document(Prefs.getCoupleId(c));
    }

    public static CollectionReference col(Context c, String name) {
        return couple(c).collection(name);
    }

    public static void save(Context c, String coll, String id, Map<String, Object> data) {
        CollectionReference col = col(c, coll);
        if (id == null) {
            data.put("createdAt", System.currentTimeMillis());
            data.put("author", uid());
            col.add(data);
        } else {
            col.document(id).set(data, SetOptions.merge());
        }
    }

    public static void delete(Context c, String coll, String id) {
        col(c, coll).document(id).delete();
    }

    public static List<Item> items(QuerySnapshot snap) {
        List<Item> out = new ArrayList<>();
        for (DocumentSnapshot d : snap.getDocuments()) out.add(Item.from(d));
        return out;
    }
}
