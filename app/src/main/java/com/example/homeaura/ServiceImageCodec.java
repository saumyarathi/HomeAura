package com.example.homeaura;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * ServiceImageCodec — Encodes a picked gallery image into a size-bounded
 * JPEG Base64 string for storage inside the Firestore service document, and
 * decodes those strings back into Bitmaps for display.
 *
 * Why Base64-in-Firestore: Cloud Storage for Firebase requires the Blaze
 * (pay-as-you-go) plan for new buckets, so a paid dependency was not an
 * option. Firestore's 1 MiB document limit is respected by downscaling to a
 * maximum edge and validating the encoded size before save.
 */
public final class ServiceImageCodec {

    public static final int MAX_ENCODED_BYTES = 400 * 1024; // ~400 KB per image

    private ServiceImageCodec() {}

    /** Callback used because encoding runs on a worker thread. */
    public interface EncodeCallback {
        void onResult(String base64OrNull, String errorMessageOrNull);
    }

    /** Encodes the image at {@code uri} off the main thread. */
    public static void encodeAsync(Context context, Uri uri, EncodeCallback callback) {
        new Thread(() -> {
            try {
                Bitmap bitmap = decodeScaled(context, uri, 720);
                if (bitmap == null) {
                    callback.onResult(null, "Could not read the selected image");
                    return;
                }
                String b64 = encodeWithBudget(bitmap);
                callback.onResult(b64, null);
            } catch (OutOfMemoryError e) {
                System.gc();
                try {
                    Bitmap bitmap = decodeScaled(context, uri, 480);
                    callback.onResult(bitmap != null ? encodeWithBudget(bitmap) : null,
                            bitmap != null ? null : "Could not read the selected image");
                } catch (Exception inner) {
                    callback.onResult(null, "Could not read the selected image");
                }
            } catch (Exception e) {
                callback.onResult(null, "Could not read the selected image");
            }
        }).start();
    }

    private static String encodeWithBudget(Bitmap bitmap) {
        int quality = 80;
        while (quality >= 35) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos);
            byte[] bytes = bos.toByteArray();
            if (bytes.length <= MAX_ENCODED_BYTES) {
                return Base64.encodeToString(bytes, Base64.NO_WRAP);
            }
            quality -= 15;
        }
        // Last resort: halve the dimensions once and try the lowest quality.
        Bitmap smaller = Bitmap.createScaledBitmap(
                bitmap, bitmap.getWidth() / 2, bitmap.getHeight() / 2, true);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        smaller.compress(Bitmap.CompressFormat.JPEG, 40, bos);
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
    }

    private static Bitmap decodeScaled(Context context, Uri uri, int maxEdge) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= maxEdge
                && bounds.outHeight / (sample * 2) >= maxEdge) {
            sample *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bitmap;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, opts);
        }
        if (bitmap == null) return null;

        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int edge = Math.max(w, h);
        if (edge > maxEdge) {
            float scale = maxEdge / (float) edge;
            bitmap = Bitmap.createScaledBitmap(
                    bitmap, Math.round(w * scale), Math.round(h * scale), true);
        }
        return bitmap;
    }

    /** Decodes a stored Base64 JPEG; returns null when the string is absent/corrupt. */
    public static Bitmap decode(String base64) {
        if (base64 == null || base64.isEmpty()) return null;
        try {
            byte[] bytes = Base64.decode(base64, Base64.NO_WRAP);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }
}
