package com.dielruim.ours;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Превращает форматирование текста (жирный, размер…) в строку JSON и обратно. */
public final class NoteSpans {
    private NoteSpans() {}

    public static String write(Spanned s) {
        JSONArray arr = new JSONArray();
        try {
            for (Object o : s.getSpans(0, s.length(), Object.class)) {
                String t = null;
                double v = 0;
                if (o instanceof StyleSpan) {
                    int st = ((StyleSpan) o).getStyle();
                    if (st == Typeface.BOLD) t = "b";
                    else if (st == Typeface.ITALIC) t = "i";
                } else if (o instanceof UnderlineSpan) {
                    t = "u";
                } else if (o instanceof StrikethroughSpan) {
                    t = "s";
                } else if (o instanceof RelativeSizeSpan) {
                    t = "z";
                    v = ((RelativeSizeSpan) o).getSizeChange();
                }
                if (t == null) continue;
                int a = s.getSpanStart(o), e = s.getSpanEnd(o);
                if (e <= a) continue;
                JSONObject j = new JSONObject();
                j.put("t", t);
                j.put("a", a);
                j.put("e", e);
                if (t.equals("z")) j.put("v", v);
                arr.put(j);
            }
        } catch (JSONException ignored) {
        }
        return arr.toString();
    }

    public static void apply(Editable ed, String json) {
        if (json == null || json.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject j = arr.getJSONObject(i);
                int a = j.getInt("a");
                int e = Math.min(j.getInt("e"), ed.length());
                if (a >= e) continue;
                Object span = create(j.getString("t"), j.optDouble("v", 1));
                if (span != null) ed.setSpan(span, a, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        } catch (JSONException ignored) {
        }
    }

    private static Object create(String t, double v) {
        switch (t) {
            case "b": return new StyleSpan(Typeface.BOLD);
            case "i": return new StyleSpan(Typeface.ITALIC);
            case "u": return new UnderlineSpan();
            case "s": return new StrikethroughSpan();
            case "z": return new RelativeSizeSpan((float) v);
            default: return null;
        }
    }
}