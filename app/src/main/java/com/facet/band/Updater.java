package com.facet.band;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntConsumer;

import javax.net.ssl.HttpsURLConnection;

/**
 * In-app updates from this app's GitHub releases (besides the Store, the only thing Facet uses
 * the internet for). Results show on the Updates page. A downloaded APK is installed only when
 * it is the same app, newer, and signed with the same key as the installed one.
 */
final class Updater {
    private Updater() {}

    private static final String API = "https://api.github.com/repos/Aem2512/Facet/releases/latest";
    private static final String ALL = "https://api.github.com/repos/Aem2512/Facet/releases?per_page=10";   // Beta Versions: pre-releases too
    private static final String WEB = "https://github.com/Aem2512/Facet";
    private static final int JOB_ID = 4242;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("facet", Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- state

    static String latest(Context c) { return sp(c).getString("updLatest", null); }
    static String notes(Context c) { return sp(c).getString("updNotes", ""); }
    static String url(Context c) { return sp(c).getString("updUrl", null); }
    static long checked(Context c) { return sp(c).getLong("updChecked", 0); }

    static String current(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "0"; }
    }

    /** Is version a newer than b? "1.0.10" > "1.0.9", "1.5.0" > "1.5.0-beta.9", "1.5.0-beta.10" > "1.5.0-beta.9". */
    static boolean newer(String a, String b) {
        if (a == null || b == null) return false;
        return compare(a, b) > 0;
    }

    static int compare(String a, String b) {
        String[] x = a.split("-", 2), y = b.split("-", 2);
        int r = numbers(x[0], y[0]);
        if (r != 0) return r;
        boolean px = x.length > 1, py = y.length > 1;   // a pre-release suffix such as -beta.2
        if (px != py) return px ? -1 : 1;                // the final release is newer than its betas
        if (!px) return 0;
        String lx = x[1].replaceAll("[^A-Za-z]", "").toLowerCase(java.util.Locale.ROOT);
        String ly = y[1].replaceAll("[^A-Za-z]", "").toLowerCase(java.util.Locale.ROOT);
        if (!lx.equals(ly)) return lx.compareTo(ly);     // alpha < beta < rc
        return numbers(x[1], y[1]);
    }

    private static int numbers(String a, String b) {
        String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length && !x[i].isEmpty() ? Long.parseLong(x[i]) : 0;
            long q = i < y.length && !y[i].isEmpty() ? Long.parseLong(y[i]) : 0;
            if (p != q) return p > q ? 1 : -1;
        }
        return 0;
    }

    /** The Beta Versions switch: a setting like the others (backed up, reset). Off by default. */
    static final String BETA = "updBeta";
    static boolean beta(Context c) { return sp(c).getBoolean(BETA, false); }
    /** The switch changed: the next Check Now asks GitHub again instead of showing the saved answer. */
    static void betaChanged(Context c) { sp(c).edit().remove("updTaps").apply(); }

    /** A pre-release, such as 1.5.0-beta.2. */
    static boolean isBeta(String v) { return v != null && v.indexOf('-') > 0; }

    /** For showing: "1.5.0-beta.2" is "1.5.0 Beta 2". */
    static String label(String v) {
        if (!isBeta(v)) return v;
        int i = v.indexOf('-');
        String s = v.substring(i + 1).replace('.', ' ').replace('-', ' ').trim();
        if (s.isEmpty()) return v.substring(0, i);
        return v.substring(0, i) + " " + Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** A newer version to install. A beta found earlier counts only while Beta Versions is on. */
    static boolean available(Context c) {
        String v = latest(c);
        return url(c) != null && newer(v, current(c)) && (!isBeta(v) || beta(c));
    }

    // ---------------------------------------------------------------- check

    /**
     * The Check Now button. GitHub answers about 60 checks an hour from one network, so after 3
     * taps within 3 minutes that found nothing new, the saved answer is shown again instead of
     * asking GitHub. An old saved answer is never shown as "Up to date".
     */
    static String checkNow(Context c) {
        SharedPreferences sp = sp(c);
        long now = System.currentTimeMillis();
        String last = latest(c);
        StringBuilder keep = new StringBuilder();
        int recent = 0;
        for (String t : sp.getString("updTaps", "").split(",")) {
            try {
                long v = Long.parseLong(t);
                if (now - v < 3 * 60_000L) { recent++; keep.append(v).append(','); }
            } catch (Exception ignored) {}
        }
        if (recent >= 3 && last != null && !newer(last, current(c))) return last;
        sp.edit().putString("updTaps", keep.toString() + now).apply();
        String r = check(c);
        return r;
    }

    /**
     * When GitHub's API says no (it answers about 60 checks an hour from one network), the public
     * releases page still answers: /releases/latest redirects to /releases/tag/v(version). The APK
     * name follows the release workflow (Facet-(version).apk); notes are kept only for the same version.
     */
    private static String checkPage(Context c) {
        HttpsURLConnection con = null;
        try {
            con = (HttpsURLConnection) new URL(WEB + "/releases/latest").openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", "Facet-Updater");
            String loc = con.getHeaderField("Location");
            int i = loc == null ? -1 : loc.lastIndexOf("/tag/");
            if (i < 0) return null;
            return saveTag(c, Uri.decode(loc.substring(i + 5)));
        } catch (Throwable t) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /**
     * Beta Versions, when the API says no: the public releases feed lists the latest releases,
     * pre-releases included, with no hourly limit. Falls back to the releases page.
     */
    private static String checkFeed(Context c) {
        HttpsURLConnection con = null;
        try {
            con = (HttpsURLConnection) new URL(WEB + "/releases.atom").openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", "Facet-Updater");
            if (con.getResponseCode() != 200) return checkPage(c);
            String body;
            try (InputStream in = con.getInputStream()) { body = readAll(in, 2 * 1024 * 1024); }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("/releases/tag/[vV]?([0-9][0-9A-Za-z.-]*)").matcher(body);
            String best = null;
            while (m.find()) if (best == null || newer(m.group(1), best)) best = m.group(1);
            return best == null ? checkPage(c) : saveTag(c, best);
        } catch (Throwable t) {
            return checkPage(c);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** A version found without the API: the APK name follows the release workflow. */
    private static String saveTag(Context c, String tag) {
        tag = tag.replaceFirst("^[vV]", "");
        if (tag.isEmpty() || !tag.matches("[0-9][0-9A-Za-z.-]*")) return null;
        SharedPreferences.Editor e = sp(c).edit()
                .putString("updLatest", tag)
                .putLong("updChecked", System.currentTimeMillis())
                .putString("updUrl", WEB + "/releases/download/v" + tag + "/Facet-" + tag + ".apk");
        if (!tag.equals(latest(c))) e.putString("updNotes", "");
        e.apply();
        return tag;
    }

    private static String tag(JSONObject r) { return r.optString("tag_name").replaceFirst("^[vV]", ""); }

    private static String apk(JSONObject r) throws org.json.JSONException {
        JSONArray as = r.optJSONArray("assets");
        if (as != null) for (int i = 0; i < as.length(); i++) {
            JSONObject a = as.getJSONObject(i);
            if (a.optString("name").endsWith(".apk")) return a.getString("browser_download_url");
        }
        return null;
    }

    /**
     * Asks GitHub for the latest release (with Beta Versions on: the newest of the last releases,
     * pre-releases included). Returns its version, or null when it could not check.
     */
    static String check(Context c) {
        boolean beta = beta(c);
        HttpsURLConnection con = null;
        try {
            con = (HttpsURLConnection) new URL(beta ? ALL : API).openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "Facet-Updater");
            if (con.getResponseCode() != 200) return beta ? checkFeed(c) : checkPage(c);   // the API refused (hourly limit): ask the page
            String body;
            try (InputStream in = con.getInputStream()) { body = readAll(in, 2 * 1024 * 1024); }
            JSONObject j = null;
            if (beta) {
                JSONArray rs = new JSONArray(body);
                for (int i = 0; i < rs.length(); i++) {
                    JSONObject r = rs.getJSONObject(i);
                    if (r.optBoolean("draft") || apk(r) == null || tag(r).isEmpty()) continue;
                    if (j == null || newer(tag(r), tag(j))) j = r;
                }
                if (j == null) return checkFeed(c);
            } else {
                j = new JSONObject(body);
            }
            String tag = tag(j);
            if (tag.isEmpty()) return null;
            String apk = apk(j);
            SharedPreferences.Editor e = sp(c).edit()
                    .putString("updLatest", tag).putString("updNotes", j.optString("body", ""))
                    .putLong("updChecked", System.currentTimeMillis());
            if (apk != null) e.putString("updUrl", apk); else e.remove("updUrl");
            e.apply();
            return tag;
        } catch (Throwable t) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String readAll(InputStream in, int max) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) throw new java.io.IOException("too large"); }
        return b.toString("UTF-8");
    }

    // ---------------------------------------------------------------- download + verify

    /** Downloads the update APK (progress 0..100). Returns the file, or null if it failed or is not genuine. */
    static File download(Context c, IntConsumer progress) {
        String u = url(c);
        if (u == null) return null;
        File f = new File(c.getCacheDir(), "update.apk");
        HttpsURLConnection con = null;
        try {
            con = (HttpsURLConnection) new URL(u).openConnection();
            con.setInstanceFollowRedirects(true);
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            con.setRequestProperty("User-Agent", "Facet-Updater");
            if (con.getResponseCode() != 200) return null;
            long total = con.getContentLengthLong(), done = 0;
            int last = -1;
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (done > 200L * 1024 * 1024) throw new java.io.IOException("too large");
                    int pct = total > 0 ? (int) (done * 100 / total) : -1;
                    if (pct != last && progress != null) { last = pct; progress.accept(pct); }
                }
            }
            if (!genuine(c, f)) { f.delete(); return null; }
            return f;
        } catch (Throwable t) {
            f.delete();
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Same package, newer version, same signing key as the installed app. */
    static boolean genuine(Context c, File f) {
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo a = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo me = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (a == null || a.signingInfo == null || me.signingInfo == null) return false;
            if (!c.getPackageName().equals(a.packageName)) return false;
            if (a.getLongVersionCode() <= me.getLongVersionCode()) return false;
            return certs(a.signingInfo.getApkContentsSigners()).equals(certs(me.signingInfo.getApkContentsSigners()));
        } catch (Throwable t) {
            return false;
        }
    }

    private static Set<String> certs(Signature[] s) {
        Set<String> out = new HashSet<>();
        if (s != null) for (Signature x : s) out.add(Arrays.toString(x.toByteArray()));
        return out;
    }

    // ---------------------------------------------------------------- install

    /** Hands the APK to Android's installer (it asks you to confirm). Returns a message for the page, or null. */
    static String install(Context c, File f) {
        PackageManager pm = c.getPackageManager();
        if (!pm.canRequestPackageInstalls()) {
            try {
                c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName()))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {}
            return "Allow Facet to install apps, then tap again";
        }
        try {
            PackageInstaller pi = pm.getPackageInstaller();
            PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(c.getPackageName());
            int id = pi.createSession(sp);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (OutputStream out = s.openWrite("facet.apk", 0, f.length()); InputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    s.fsync(out);
                }
                PendingIntent done = PendingIntent.getBroadcast(c, id, new Intent(c, InstallReceiver.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                s.commit(done.getIntentSender());
            }
            return null;
        } catch (Throwable t) {
            return "Install failed";
        }
    }

    // ---------------------------------------------------------------- notification

    static boolean canNotify(Context c) {
        return android.os.Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** After an automatic check: one notification per new version, opening the Updates page. */
    static void notifyIfNew(Context c) {
        String v = latest(c);
        if (!available(c) || v == null || v.equals(sp(c).getString("updNotified", null)) || !canNotify(c)) return;
        try {
            android.app.NotificationManager nm = c.getSystemService(android.app.NotificationManager.class);
            nm.createNotificationChannel(new android.app.NotificationChannel("updates", "Updates",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(c, 1,
                    new Intent(c, MainActivity.class).putExtra("page", "updates").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification n = new android.app.Notification.Builder(c, "updates")
                    .setSmallIcon(R.drawable.ic_facet_small)
                    .setContentTitle("Facet " + label(v) + " is available")
                    .setContentText("Tap to see what's new and install it.")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build();
            nm.notify(7, n);
            sp(c).edit().putString("updNotified", v).apply();
        } catch (Throwable t) {
        }
    }

    // ---------------------------------------------------------------- automatic check

    /** off, daily, weekly */
    /** off, or the number of days between checks: 1, 2, 5, 7 (default 2) */
    static String auto(Context c) {
        String m = sp(c).getString("updAuto", "2");
        if ("daily".equals(m)) return "1";     // values from 1.1.0
        if ("weekly".equals(m)) return "7";
        return m;
    }

    static void auto(Context c, String mode) {
        sp(c).edit().putString("updAuto", mode).apply();
        schedule(c, true);
    }

    /** (Re)schedules the quiet background check. Called when the app opens and after an update. */
    static void schedule(Context c, boolean force) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null) return;
            String m = auto(c);
            if ("off".equals(m)) { js.cancel(JOB_ID); return; }
            int days;
            try { days = Math.max(1, Integer.parseInt(m)); } catch (NumberFormatException e) { days = 2; }
            long period = days * 24L * 3600 * 1000;
            JobInfo cur = js.getPendingJob(JOB_ID);
            if (!force && cur != null && cur.getIntervalMillis() == period) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(period)
                    .build());
        } catch (Throwable t) {
            android.util.Log.w("Facet", "update check not scheduled", t);
        }
    }
}
