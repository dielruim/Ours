package com.dielruim.ours;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LinkParser {
    private LinkParser() {}

    private static final Pattern URL = Pattern.compile("https?://\\S+");

    public static String extractUrl(String text) {
        if (text == null) return null;
        Matcher m = URL.matcher(text);
        return m.find() ? m.group() : null;
    }
}