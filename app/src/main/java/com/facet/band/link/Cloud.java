// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Asks Xiaomi's health service for the pairing keys of the owner's bands, after they signed in on Xiaomi's own page.
 * Nothing about the account is kept. How the service works was found out by huami-token (MIT).
 */
public final class Cloud {
    public static final String SIGN_IN = "https://account.xiaomi.com/pass/serviceLogin?sid=miothealth";

    public static final class Device {
        public final String name, mac, key;
        Device(String name, String mac, String key) { this.name = name; this.mac = mac; this.key = key; }
    }
    /** The sign-in on the page wasn't enough. */
    public static final class NoEntry extends IOException { NoEntry(String m) { super(m); } }

    private Cloud() { }

    public static boolean ours(String host) {
        return host != null && (host.equals("xiaomi.com") || host.endsWith(".xiaomi.com") || host.endsWith(".mi.com") || host.equals("mi.com"));
    }
    public static Map<String, String> cookies(String header) {
        Map<String, String> m = new LinkedHashMap<>();
        if (header != null) for (String c : header.split(";")) { int i = c.indexOf('='); if (i > 0) m.put(c.substring(0, i).trim(), c.substring(i + 1).trim()); }
        return m;
    }
    /** True once the page's cookies hold a finished sign-in. */
    public static boolean signedIn(String header) {
        Map<String, String> c = cookies(header);
        return !c.getOrDefault("passToken", "").isEmpty() && !c.getOrDefault("userId", "").isEmpty() && !"EXPIRED".equalsIgnoreCase(c.get("passToken"));
    }

    private static final class Reply { int code; String body, next; final Map<String, String> cookies = new LinkedHashMap<>(); String extra; }

    private static Reply http(String url, Map<String, String> cookies, Map<String, String> form, String agent, String region) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol()) || !ours(u.getHost())) throw new IOException("unexpected address");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12_000);
            c.setReadTimeout(15_000);
            c.setRequestProperty("User-Agent", agent);
            if (region != null) c.setRequestProperty("region_tag", region);
            StringBuilder s = new StringBuilder();
            for (Map.Entry<String, String> e : cookies.entrySet()) if (e.getValue() != null) s.append(s.length() > 0 ? "; " : "").append(e.getKey()).append('=').append(e.getValue());
            c.setRequestProperty("Cookie", s.toString());
            if (form != null) {
                s.setLength(0);
                for (Map.Entry<String, String> e : form.entrySet()) s.append(s.length() > 0 ? "&" : "").append(e.getKey()).append('=').append(URLEncoder.encode(e.getValue(), "UTF-8"));
                byte[] b = s.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                c.setFixedLengthStreamingMode(b.length);
                c.getOutputStream().write(b);
            }
            Reply r = new Reply();
            r.code = c.getResponseCode();
            r.next = c.getHeaderField("Location");
            r.extra = c.getHeaderField("Extension-Pragma");
            for (Map.Entry<String, List<String>> h : c.getHeaderFields().entrySet()) if ("Set-Cookie".equalsIgnoreCase(h.getKey())) for (String v : h.getValue()) { Map<String, String> one = cookies(v.split(";", 2)[0]); r.cookies.putAll(one); }
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            if (in != null) { byte[] b = new byte[8192]; for (int n; (n = in.read(b)) > 0 && o.size() < 4 << 20; ) o.write(b, 0, n); }
            r.body = o.toString("UTF-8");
            return r;
        } finally { c.disconnect(); }
    }

    /** The bands of the account and their keys. header: the cookies of account.xiaomi.com. */
    public static List<Device> devices(String header, String agent, MiBand.Log log) throws IOException {
        try {
            Map<String, String> all = cookies(header), mine = new LinkedHashMap<>();
            for (String k : new String[]{"userId", "passToken", "deviceId", "cUserId"}) if (all.containsKey(k)) mine.put(k, all.get(k));
            Reply r = http(SIGN_IN + "&_json=true&_locale=en_US", mine, null, agent, null);
            JSONObject o = new JSONObject(r.body.replaceFirst("^&&&START&&&", "").trim());
            log.line("account answers " + r.code + ", code " + o.optInt("code", -1));
            JSONObject x = r.extra == null ? new JSONObject() : new JSONObject(r.extra);
            String security = o.optString("ssecurity", x.optString("ssecurity")), nonce = String.valueOf(o.has("nonce") ? o.get("nonce") : x.opt("nonce")), next = o.optString("location"), who = o.optString("cUserId", all.getOrDefault("cUserId", ""));
            if (o.optInt("code", -1) != 0 || security.isEmpty() || next.isEmpty()) throw new NoEntry("the account wants to be asked again (" + o.optInt("code", -1) + ")");

            next += "&clientSign=" + URLEncoder.encode(Keys.b64(Keys.hash("SHA-1", ("nonce=" + nonce + "&" + security).getBytes(StandardCharsets.UTF_8))), "UTF-8");
            Map<String, String> got = new LinkedHashMap<>();
            for (int i = 0; i < 6 && next != null && !got.containsKey("serviceToken"); i++) { r = http(next, got, null, agent, null); got.putAll(r.cookies); next = r.next == null ? null : new URL(new URL(next), r.next).toString(); }
            String token = got.get("serviceToken");
            log.line("service answers " + r.code + ", " + (token == null ? "no entry" : "entry"));
            if (token == null) throw new NoEntry("the health service didn't let us in");

            Map<String, String> c = new LinkedHashMap<>();
            c.put("cUserId", got.getOrDefault("cUserId", who));
            c.put("serviceToken", token);
            c.put("locale", "en_us");
            Map<String, Device> found = new LinkedHashMap<>();
            IOException last = null;
            boolean answered = false;
            // one address knows every region; the regional ones are asked only if it has nothing
            for (String host : new String[]{"", "de.", "sg.", "us.", "ru.", "i2."}) {
                try {
                    JSONArray l = sources("https://" + host + "hlth.io.mi.com", host.isEmpty() ? "de" : host.substring(0, host.length() - 1), c, security, agent, log);
                    answered = true;
                    for (int i = 0; l != null && i < l.length(); i++) {
                        JSONObject s = l.getJSONObject(i);
                        Object d = s.opt("detail");
                        JSONObject t = d instanceof JSONObject ? (JSONObject) d : new JSONObject(d == null || String.valueOf(d).isEmpty() ? "{}" : String.valueOf(d));
                        String mac = t.optString("mac", s.optString("mac")).toUpperCase(java.util.Locale.ROOT), key = t.optString("auth_key", t.optString("encrypt_key"));
                        if (Keys.parse(key) != null) found.put(mac + key, new Device(s.optString("name", "Band").trim(), mac, key));
                    }
                } catch (IOException | JSONException | RuntimeException e) { log.line("list: " + e.getClass().getSimpleName()); last = e instanceof IOException ? (IOException) e : new IOException("unreadable answer"); }
                if (!found.isEmpty()) break;
            }
            log.line(found.size() + " keys");
            if (!answered && last != null) throw last;
            return new ArrayList<>(found.values());
        } catch (JSONException e) { throw new IOException("unreadable answer"); }
    }

    private static JSONArray sources(String base, String region, Map<String, String> cookies, String security, String agent, MiBand.Log log) throws IOException, JSONException {
        String path = "/app/v1/source/get_source_list";
        byte[] r8 = new byte[8];
        new SecureRandom().nextBytes(r8);
        String nonce = Keys.nonce(r8, System.currentTimeMillis());
        Reply r = http(base + path, cookies, Keys.request("POST", path, Collections.singletonMap("data", "{\"page_size\":50,\"status\":1}"), nonce, security), agent, region);
        if (r.code != 200) { log.line("list " + region + " answers " + r.code); throw new IOException("HTTP " + r.code); }
        String t = r.body.trim();
        JSONObject o = new JSONObject(t.startsWith("{") ? t : Keys.answer(t, nonce, security));
        JSONObject res = o.optJSONObject("result");
        log.line("list " + region + " code " + o.optInt("code", -1));
        return res == null ? null : res.optJSONArray("list");
    }
}
