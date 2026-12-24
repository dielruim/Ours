package com.dielruim.ours;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

/** Универсальная запись: заметка, фильм, желание, место, событие, пара в расписании. */
public class Item {
    public String type = "";
    public String parentId = "";
    public String body = "";
    public String spans = "";
    public long updatedAt;
    public String id;
    public String title = "";
    public String note = "";
    public String owner = "";
    public String link = "";
    public String imageUrl = "";
    public String photoB64 = "";
    public String price = "";          // старое текстовое поле (и копия для совместимости)
    public double priceValue = -1;     // число; -1 = не задано
    public String currency = "";       // ₽ $ € ...
    public int want;                   // желанность 0..5
    public String author = "";
    public boolean done;
    public List<String> tags = new ArrayList<>();
    public long createdAt;
    public long start;
    public long end;
    public String address = "";
    public double lat, lng;
    public boolean hasGeo;
    public int rating;
    public int remind = -2;   // минут до события; -1 = без напоминания; -2 = не задано (системное по умолчанию)

    @SuppressWarnings("unchecked")
    public static Item from(DocumentSnapshot d) {
        Item i = new Item();
        i.id = d.getId();
        i.title = str(d, "title");
        i.note = str(d, "note");
        i.link = str(d, "link");
        i.imageUrl = str(d, "imageUrl");
        i.owner = str(d, "owner");
        i.photoB64 = str(d, "photoB64");
        i.price = str(d, "price");
        Double pv = d.getDouble("priceValue");
        i.priceValue = pv == null ? -1 : pv;
        i.currency = str(d, "currency");
        Long w = d.getLong("want");
        i.want = w == null ? 0 : w.intValue();
        i.author = str(d, "author");
        Boolean b = d.getBoolean("done");
        i.done = b != null && b;
        Object t = d.get("tags");
        if (t instanceof List) {
            for (Object o : (List<Object>) t) if (o != null) i.tags.add(o.toString());
        }
        Long c = d.getLong("createdAt");
        i.createdAt = c == null ? 0 : c;
        Long s = d.getLong("start");
        i.start = s == null ? 0 : s;
        Long e = d.getLong("end");
        i.end = e == null ? 0 : e;
        i.type = str(d, "type");
        i.parentId = str(d, "parentId");
        i.body = str(d, "body");
        i.spans = str(d, "spans");
        Long u = d.getLong("updatedAt");
        i.updatedAt = u == null ? 0 : u;
        i.address = str(d, "address");
        Double la = d.getDouble("lat"), lo = d.getDouble("lng");
        i.hasGeo = la != null && lo != null;
        i.lat = la == null ? 0 : la;
        i.lng = lo == null ? 0 : lo;
        Long rt = d.getLong("rating");
        i.rating = rt == null ? 0 : rt.intValue();
        Long rm = d.getLong("remind");
        i.remind = rm == null ? -2 : rm.intValue();
        return i;
    }

    private static String str(DocumentSnapshot d, String key) {
        Object o = d.get(key);
        return o == null ? "" : o.toString();
    }
}
