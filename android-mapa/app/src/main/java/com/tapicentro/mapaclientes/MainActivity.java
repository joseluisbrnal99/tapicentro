package com.tapicentro.mapaclientes;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Muestra el mapa de clientes guardado dentro de la app (sin servidor). */
public class MainActivity extends Activity {
    private static final int ELEGIR_ARCHIVO = 7;
    private WebView web;
    private ValueCallback<Uri[]> alElegir;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);   // aquí se guardan los clientes (localStorage)
        s.setDatabaseEnabled(true);

        // Sirve los archivos de /assets como https://appassets.androidplatform.net/assets/...
        final WebViewAssetLoader cargador = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return cargador.shouldInterceptRequest(r.getUrl());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sin app para abrirlo */ }
                return true; // WhatsApp, "Cómo llegar", etc. se abren fuera
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (alElegir != null) alElegir.onReceiveValue(null);
                alElegir = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(Intent.createChooser(i, "Elegir respaldo"), ELEGIR_ARCHIVO);
                return true;
            }
        });

        web.addJavascriptInterface(new Puente(), "TapiApp");
        if (b != null) web.restoreState(b);
        else web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == ELEGIR_ARCHIVO && alElegir != null) {
            Uri u = (res == RESULT_OK && data != null) ? data.getData() : null;
            alElegir.onReceiveValue(u == null ? null : new Uri[]{u});
            alElegir = null;
        }
        super.onActivityResult(req, res, data);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    /** Funciones que la página puede llamar: TapiApp.guardarRespaldo(json, nombre) */
    class Puente {
        @JavascriptInterface
        public void guardarRespaldo(String contenido, String nombre) {
            try {
                File dir = new File(getCacheDir(), "respaldos");
                dir.mkdirs();
                File f = new File(dir, nombre);
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(contenido.getBytes(StandardCharsets.UTF_8)); }
                Uri u = FileProvider.getUriForFile(MainActivity.this, "com.tapicentro.mapaclientes.archivos", f);
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_STREAM, u);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i, "Guardar o enviar respaldo"));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "No se pudo guardar el respaldo", Toast.LENGTH_LONG).show());
            }
        }
    }
}
