package com.dielruim.ours;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ScheduleStore {
    private ScheduleStore() {}

    private static <T> T await(Task<T> t) throws Exception {
        return Tasks.await(t, 40, TimeUnit.SECONDS);
    }

    /** uid второго участника пары, null если партнёр ещё не подключился. */
    public static String partnerUid(Context c) throws Exception {
        DocumentSnapshot s = await(Repo.couple(c).get());
        Object m = s.get("members");
        String me = Repo.uid();
        if (m instanceof List) {
            for (Object o : (List<?>) m) {
                if (o != null && !o.toString().equals(me)) return o.toString();
            }
        }
        return null;
    }

    /** Заменяет расписание владельца ownerUid новым списком. Вызывать не на главном потоке. */
    public static void replaceFor(Context c, String ownerUid, List<Lesson> lessons) throws Exception {
        CollectionReference col = Repo.col(c, "lessons");
        QuerySnapshot all = await(col.get());

        WriteBatch b = Repo.db().batch();
        int n = 0;
        for (DocumentSnapshot d : all.getDocuments()) {
            String owner = d.getString("owner");
            if (owner == null || owner.isEmpty()) owner = d.getString("author"); // старые записи
            if (!ownerUid.equals(owner)) continue;
            b.delete(d.getReference());
            if (++n == 400) {
                await(b.commit());
                b = Repo.db().batch();
                n = 0;
            }
        }
        for (Lesson l : lessons) {
            Map<String, Object> m = new HashMap<>();
            m.put("title", l.title);
            m.put("note", l.note);
            m.put("start", l.start);
            m.put("end", l.end);
            m.put("owner", ownerUid);
            m.put("author", Repo.uid());
            m.put("createdAt", System.currentTimeMillis());
            b.set(col.document(ownerUid + "_" + l.docId()), m);
            if (++n == 400) {
                await(b.commit());
                b = Repo.db().batch();
                n = 0;
            }
        }
        if (n > 0) await(b.commit());
    }
}