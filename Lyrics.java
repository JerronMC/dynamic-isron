package com.dynamicisron.app;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fetches time-synced lyrics from lrclib.net (free, no key). */
final class Lyrics {
    static final class Data {
        long[] t = new long[0];
        String[] l = new String[0];
        boolean synced;
    }

    interface Cb { void done(Data d); }

    private static final Pattern TS = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)\\]");

    private Lyrics() { }

    static void fetch(final String title, final String artist, final long durSec, final Cb cb) {
        new Thread(() -> {
            Data out = null;
            try {
                String u = "https://lrclib.net/api/get?track_name=" + URLEncoder.encode(title, "UTF-8")
                        + "&artist_name=" + URLEncoder.encode(artist == null ? "" : artist, "UTF-8")
                        + (durSec > 0 ? "&duration=" + durSec : "");
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                c.setRequestProperty("User-Agent", "DynamicIsRon/1.0");
                if (c.getResponseCode() == 200) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String ln;
                    while ((ln = r.readLine()) != null) sb.append(ln).append('\n');
                    r.close();
                    JSONObject j = new JSONObject(sb.toString());
                    out = parse(j.optString("syncedLyrics", ""), j.optString("plainLyrics", ""), durSec * 1000L);
                }
                c.disconnect();
            } catch (Throwable ignored) { }
            cb.done(out);
        }, "lyrics").start();
    }

    private static Data parse(String synced, String plain, long durMs) {
        ArrayList<Long> ts = new ArrayList<>();
        ArrayList<String> ls = new ArrayList<>();
        Data d = new Data();
        if (synced != null && !synced.isEmpty() && !"null".equals(synced)) {
            for (String line : synced.split("\n")) {
                Matcher m = TS.matcher(line);
                ArrayList<Long> stamps = new ArrayList<>();
                int end = 0;
                while (m.find()) {
                    double sec = Double.parseDouble(m.group(2).replace(':', '.'));
                    stamps.add((long) (Integer.parseInt(m.group(1)) * 60000L + sec * 1000));
                    end = m.end();
                }
                String text = line.substring(end).trim();
                for (long s : stamps) { ts.add(s); ls.add(text); }
            }
            d.synced = true;
        } else if (plain != null && !plain.isEmpty() && !"null".equals(plain)) {
            String[] p = plain.split("\n");
            for (int i = 0; i < p.length; i++) {
                ts.add(durMs > 0 ? durMs * i / p.length : i * 4000L);
                ls.add(p[i].trim());
            }
        } else return null;
        Integer[] idx = new Integer[ts.size()];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (a, b) -> Long.compare(ts.get(a), ts.get(b)));
        d.t = new long[idx.length];
        d.l = new String[idx.length];
        for (int i = 0; i < idx.length; i++) { d.t[i] = ts.get(idx[i]); d.l[i] = ls.get(idx[i]); }
        return d.t.length == 0 ? null : d;
    }
}
