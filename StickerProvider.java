package com.stickermaker.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import org.json.JSONObject;
import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.util.List;

public class StickerProvider extends ContentProvider {
    static final String[] MC = {"sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
            "android_play_store_link", "ios_app_store_link", "sticker_pack_publisher_email", "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website", "image_data_version",
            "whatsapp_will_not_cache_stickers", "animated_sticker_pack"};
    static final String[] SC = {"sticker_file_name", "sticker_emoji", "sticker_accessibility_text"};
    String auth;
    UriMatcher um;

    @Override public boolean onCreate() {
        auth = getContext().getPackageName() + ".stickercontentprovider";
        um = new UriMatcher(UriMatcher.NO_MATCH);
        um.addURI(auth, "metadata", 1);
        um.addURI(auth, "metadata/*", 2);
        um.addURI(auth, "stickers/*", 3);
        um.addURI(auth, "stickers_asset/*/*", 4);
        return true;
    }

    File base() { return new File(getContext().getFilesDir(), "packs"); }

    JSONObject meta(String id) {
        try { return new JSONObject(new String(Files.readAllBytes(new File(new File(base(), id), "meta.json").toPath()), "UTF-8")); }
        catch (Exception e) { return null; }
    }

    void row(MatrixCursor c, String id) {
        JSONObject m = meta(id);
        if (m == null) return;
        c.addRow(new Object[]{id, m.optString("name"), m.optString("publisher"), "tray.png", "", "", "", "", "", "",
                String.valueOf(m.optLong("v")), 0, m.optBoolean("animated") ? 1 : 0});
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        switch (um.match(u)) {
            case 1: {
                MatrixCursor c = new MatrixCursor(MC);
                File[] d = base().listFiles();
                if (d != null) for (File x : d) row(c, x.getName());
                return c;
            }
            case 2: {
                MatrixCursor c = new MatrixCursor(MC);
                row(c, u.getLastPathSegment());
                return c;
            }
            case 3: {
                MatrixCursor c = new MatrixCursor(SC);
                JSONObject m = meta(u.getLastPathSegment());
                if (m != null) for (int i = 1; i <= m.optInt("count"); i++)
                    c.addRow(new Object[]{i + ".webp", "\uD83D\uDE00", "figurinha " + i});
                return c;
            }
        }
        return null;
    }

    @Override public AssetFileDescriptor openAssetFile(Uri u, String mode) throws FileNotFoundException {
        if (um.match(u) != 4) throw new FileNotFoundException();
        List<String> sg = u.getPathSegments();
        String id = sg.get(1), name = sg.get(2);
        if (id.contains("..") || name.contains("..") || name.contains("/")) throw new FileNotFoundException();
        File f = new File(new File(base(), id), name);
        if (!f.exists()) throw new FileNotFoundException();
        return new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH);
    }

    @Override public String getType(Uri u) {
        switch (um.match(u)) {
            case 1: return "vnd.android.cursor.dir/vnd." + auth + ".metadata";
            case 2: return "vnd.android.cursor.item/vnd." + auth + ".metadata";
            case 3: return "vnd.android.cursor.dir/vnd." + auth + ".stickers";
            case 4: return u.getLastPathSegment().endsWith(".png") ? "image/png" : "image/webp";
        }
        return null;
    }

    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
