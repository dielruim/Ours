package com.dielruim.ours;

/** Строка в списке дня: событие или пара. kind: 0 — общее событие, 1 — моё расписание, 2 — расписание партнёра. */
public class Entry {
    public long start;
    public long end;
    public String title;
    public String sub;
    public int kind;
    public Item item;
}
