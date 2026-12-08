package com.dielruim.ours;

public class Lesson {
    public String title = "";
    public String note = "";
    public long start;
    public long end;

    public String docId() {
        return Long.toHexString(start) + "_" + Integer.toHexString(title.hashCode());
    }
}
