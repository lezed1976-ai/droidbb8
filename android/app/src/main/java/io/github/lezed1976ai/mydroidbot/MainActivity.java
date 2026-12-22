package io.github.lezed1976ai.mydroidbot;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Affiche l'interface web embarquée et la relie au Bluetooth et au micro du téléphone. */
public class MainActivity extends Activity {
    // Adresse réservée par Google aux pages embarquées : elle ne mène nulle part sur Internet.
    private static final String HOTE = "appassets.androidplatform.net";
    static final int DEM_FICHIERS = 1, DEM_BLUETOOTH = 2;

    private WebView web;
    private DroideBle ble;
    private Voix voix;
    private ValueCallback<Uri[]> fichiers;
    private int prochaineDemande = 100;
    private final Map<Integer, Suite> demandes = new HashMap<>();

    interface Suite { void fait(boolean accorde); }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"}) // seules les pages embarquées sont chargées
    @Override protected void onCreate(Bundle etat) {
        super.onCreate(etat);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFF050911);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setContentView(web);
        ble = new DroideBle(this);
        voix = new Voix(this);
        WebSettings r = web.getSettings();
        r.setJavaScriptEnabled(true);
        r.setDomStorageEnabled(true);
        r.setMediaPlaybackRequiresUserGesture(false);
        r.setAllowFileAccess(false);
        r.setTextZoom(100);
        web.addJavascriptInterface(new Pont(), "PontAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) { return servir(q); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest q) { return !HOTE.equals(q.getUrl().getHost()); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fichiers != null) fichiers.onReceiveValue(null);
                fichiers = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(i, DEM_FICHIERS);
                } catch (RuntimeException e) {
                    fichiers = null;
                    cb.onReceiveValue(null);
                }
                return true;
            }
        });
        web.loadUrl("https://" + HOTE + "/index.html");
    }

    /** Sert les fichiers embarqués ; toute autre adresse est refusée. */
    private WebResourceResponse servir(WebResourceRequest q) {
        String chemin = q.getUrl().getPath();
        if (HOTE.equals(q.getUrl().getHost()) && chemin != null && chemin.length() > 1 && !chemin.contains("..")) {
            String nom = chemin.substring(1);
            try {
                InputStream f = getAssets().open(nom);
                String type = nom.endsWith(".html") ? "text/html" : nom.endsWith(".js") ? "text/javascript"
                        : nom.endsWith(".mp4") ? "video/mp4" : nom.endsWith(".svg") ? "image/svg+xml"
                        : nom.endsWith(".png") ? "image/png" : "application/json";
                Map<String, String> t = new HashMap<>();
                t.put("Cache-Control", "no-cache");
                String plage = q.getRequestHeaders().get("Range");
                if (nom.endsWith(".mp4") && plage != null && plage.matches("bytes=\\d+-.*")) {
                    long total = f.available(), debut = Long.parseLong(plage.substring(6, plage.indexOf('-')));
                    if (debut < total) {
                        long saute = 0;
                        while (saute < debut) {
                            long k = f.skip(debut - saute);
                            if (k <= 0) break;
                            saute += k;
                        }
                        t.put("Accept-Ranges", "bytes");
                        t.put("Content-Length", String.valueOf(total - debut));
                        t.put("Content-Range", "bytes " + debut + "-" + (total - 1) + "/" + total);
                        return new WebResourceResponse(type, null, 206, "Partial Content", t, f);
                    }
                }
                return new WebResourceResponse(type, type.startsWith("text") ? "utf-8" : null, 200, "OK", t, f);
            } catch (IOException absent) {
                // réponse 404 ci-dessous
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    /** Exécute un appel JavaScript sur le fil de l'interface. */
    void js(String code) { runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); }); }

    void repondre(int id, String valeur) { js("__pont.rep(" + id + ",true," + (valeur == null ? "null" : JSONObject.quote(valeur)) + ")"); }

    void refuser(int id, String message, String nom) {
        js("__pont.rep(" + id + ",false," + JSONObject.quote(message) + "," + JSONObject.quote(nom) + ")");
    }

    void autoriser(String[] droits, Suite suite) {
        boolean tous = true;
        for (String d : droits) tous &= checkSelfPermission(d) == PackageManager.PERMISSION_GRANTED;
        if (tous) { suite.fait(true); return; }
        int n = prochaineDemande++;
        demandes.put(n, suite);
        requestPermissions(droits, n);
    }

    @Override public void onRequestPermissionsResult(int n, String[] droits, int[] res) {
        Suite s = demandes.remove(n);
        if (s == null) return;
        boolean ok = res.length > 0;
        for (int x : res) ok &= x == PackageManager.PERMISSION_GRANTED;
        s.fait(ok);
    }

    @Override protected void onActivityResult(int n, int res, Intent d) {
        super.onActivityResult(n, res, d);
        if (n == DEM_BLUETOOTH) { ble.bluetoothActive(res == RESULT_OK); return; }
        if (n != DEM_FICHIERS || fichiers == null) return;
        Uri[] u = null;
        if (res == RESULT_OK && d != null) {
            ClipData c = d.getClipData();
            if (c != null) {
                u = new Uri[c.getItemCount()];
                for (int i = 0; i < u.length; i++) u[i] = c.getItemAt(i).getUri();
            } else if (d.getData() != null) u = new Uri[]{d.getData()};
        }
        fichiers.onReceiveValue(u);
        fichiers = null;
    }

    @Override protected void onPause() {
        // Sécurité : le droïde s'arrête dès que l'appli n'est plus au premier plan.
        js("typeof cible==='object'&&stop()");
        super.onPause();
    }

    @Override protected void onStop() {
        js("typeof ecouter==='function'&&ecoute&&ecouter(false)");
        super.onStop();
    }

    @Override protected void onDestroy() {
        ble.fermer();
        voix.arreter();
        WebView w = web;
        web = null;
        w.destroy();
        super.onDestroy();
    }

    /** Méthodes appelées par pont.js. */
    private class Pont {
        @JavascriptInterface public void chercher(int id, String prefixe) { runOnUiThread(() -> ble.chercher(id, prefixe)); }
        @JavascriptInterface public void connecter(int id, String adresse) { runOnUiThread(() -> ble.connecter(id, adresse)); }
        @JavascriptInterface public void ecrire(int id, String uuid, String hex) { runOnUiThread(() -> ble.ecrire(id, uuid, hex)); }
        @JavascriptInterface public void notifier(int id, String uuid) { runOnUiThread(() -> ble.notifier(id, uuid)); }
        @JavascriptInterface public void deconnecter() { runOnUiThread(() -> ble.fermer()); }
        @JavascriptInterface public void voixDemarrer(int id, String langue) { runOnUiThread(() -> voix.demarrer(id, langue)); }
        @JavascriptInterface public void voixArreter(int id) { runOnUiThread(() -> voix.arreter(id)); }
        @JavascriptInterface public void copier(String t) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("MyDroidBot", t)));
        }
    }
}
