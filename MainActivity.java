package com.stickermaker.app;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    WebView wv;
    ValueCallback<Uri[]> fcb;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        wv = new WebView(this);
        setContentView(wv);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        wv.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        wv.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fcb != null) fcb.onReceiveValue(null);
                fcb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                List<String> m = new ArrayList<>();
                for (String t : p.getAcceptTypes()) for (String x : t.split(",")) if (x.contains("/")) m.add(x.trim());
                if (!m.isEmpty()) i.putExtra(Intent.EXTRA_MIME_TYPES, m.toArray(new String[0]));
                try { startActivityForResult(i, 1); } catch (Exception e) { fcb = null; return false; }
                return true;
            }
        });
        wv.addJavascriptInterface(new Bridge(), "Android");
        wv.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        if (rq == 1) {
            if (fcb != null) { fcb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(rs, d)); fcb = null; }
        } else if (rq == 2) {
            String err = d != null ? d.getStringExtra("validation_error") : null;
            toast(rs == RESULT_OK ? "Pacote adicionado ao WhatsApp ✓" : (err != null ? "WhatsApp recusou: " + err : "Importação cancelada"));
        }
    }

    void toast(final String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }
    static void write(File f, byte[] d) throws IOException { try (FileOutputStream o = new FileOutputStream(f)) { o.write(d); } }
    static void rm(File f) { File[] c = f.listFiles(); if (c != null) for (File x : c) rm(x); f.delete(); }

    class Bridge {
        @JavascriptInterface public void saveFile(String name, String b64, String mime) {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, mime);
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(Base64.decode(b64, 0)); }
                toast("Salvo em Downloads: " + name);
            } catch (Exception e) { toast("Erro ao salvar: " + e.getMessage()); }
        }

        @JavascriptInterface public void shareFile(String name, String b64, final String mime) {
            try {
                File dir = new File(getCacheDir(), "share"); dir.mkdirs();
                File f = new File(dir, name.replaceAll("[^\\w.-]", "_"));
                write(f, Base64.decode(b64, 0));
                final Uri u = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", f);
                runOnUiThread(() -> {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType(mime);
                    i.putExtra(Intent.EXTRA_STREAM, u);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i, "Compartilhar"));
                });
            } catch (Exception e) { toast("Erro ao compartilhar: " + e.getMessage()); }
        }

        @JavascriptInterface public void addToWhatsApp(String json) {
            try {
                JSONObject o = new JSONObject(json);
                final String id = o.getString("id"), name = o.getString("name");
                File dir = new File(getFilesDir(), "packs/" + id);
                rm(dir); dir.mkdirs();
                write(new File(dir, "tray.png"), Base64.decode(o.getString("tray"), 0));
                JSONArray st = o.getJSONArray("stickers");
                for (int i = 0; i < st.length(); i++) write(new File(dir, (i + 1) + ".webp"), Base64.decode(st.getString(i), 0));
                JSONObject m = new JSONObject();
                m.put("name", name); m.put("publisher", o.getString("publisher"));
                m.put("animated", o.getBoolean("animated")); m.put("count", st.length()); m.put("v", System.currentTimeMillis());
                write(new File(dir, "meta.json"), m.toString().getBytes("UTF-8"));
                runOnUiThread(() -> {
                    Intent i = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
                    i.putExtra("sticker_pack_id", id);
                    i.putExtra("sticker_pack_authority", getPackageName() + ".stickercontentprovider");
                    i.putExtra("sticker_pack_name", name);
                    try { startActivityForResult(i, 2); }
                    catch (ActivityNotFoundException e) { toast("WhatsApp não encontrado ou desatualizado. Atualize o WhatsApp."); }
                });
            } catch (Exception e) { toast("Erro: " + e.getMessage()); }
        }
    }
}
