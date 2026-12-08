package com.dielruim.ours;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Достаёт название, картинку и цену со страницы товара (Open Graph / schema.org / JSON-LD).
 * Маркетплейсы часто прячут данные или отдают капчу — тогда поля заполняются вручную.
 */
public final class LinkParser {
    private LinkParser() {}

    public static class Result {
        public String title = "";
        public String imageUrl = "";
        public String price = "";
    }

    private static final Pattern URL = Pattern.compile("https?://\\S+");
    private static final Pattern JSON_PRICE = Pattern.compile("\"price\"\\s*:\\s*\"?([0-9][0-9 .,]*)");

    public static String extractUrl(String text) {
        if (text == null) return null;
        Matcher m = URL.matcher(text);
        return m.find() ? m.group() : null;
    }

    public static Result parse(String url) throws IOException {
        Document d = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                .timeout(15000)
                .followRedirects(true)
                .get();

        Result r = new Result();
        r.title = firstNonEmpty(meta(d, "og:title"), meta(d, "twitter:title"), d.title());
        r.imageUrl = firstNonEmpty(absMeta(d, "og:image"), absMeta(d, "twitter:image"));

        String price = firstNonEmpty(meta(d, "product:price:amount"), meta(d, "og:price:amount"));
        if (price.isEmpty()) {
            Element e = d.selectFirst("[itemprop=price]");
            if (e != null) price = firstNonEmpty(e.attr("content"), e.text());
        }
        if (price.isEmpty()) {
            for (Element s : d.select("script[type=application/ld+json]")) {
                Matcher m = JSON_PRICE.matcher(s.data());
                if (m.find()) {
                    price = m.group(1).trim();
                    break;
                }
            }
        }
        if (!price.isEmpty()) {
            String cur = firstNonEmpty(meta(d, "product:price:currency"), meta(d, "og:price:currency"));
            r.price = cur.isEmpty() ? price : price + " " + cur;
        }
        return r;
    }

    private static String meta(Document d, String prop) {
        Element e = d.selectFirst("meta[property=" + prop + "]");
        if (e == null) e = d.selectFirst("meta[name=" + prop + "]");
        return e == null ? "" : e.attr("content").trim();
    }

    private static String absMeta(Document d, String prop) {
        Element e = d.selectFirst("meta[property=" + prop + "]");
        if (e == null) e = d.selectFirst("meta[name=" + prop + "]");
        if (e == null) return "";
        String abs = e.absUrl("content");
        return abs.isEmpty() ? e.attr("content").trim() : abs;
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }
}
