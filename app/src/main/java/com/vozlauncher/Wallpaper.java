package com.vozlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class Wallpaper {
    private static final int MAX = 2560;

    private Wallpaper() {}

    static File file(Context c) { return new File(c.getFilesDir(), "fondo.jpg"); }

    static void importFrom(Context c, Uri uri) throws IOException {
        Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri), (d, info, s) -> {
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            float k = Math.min(1f, (float) MAX / Math.max(w, h));
            d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
        });
        File tmp = new File(c.getFilesDir(), "fondo.tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 90, o)) throw new IOException("write failed");
        }
        if (!tmp.renameTo(file(c))) throw new IOException("write failed");
    }

    static Bitmap load(Context c) { return BitmapFactory.decodeFile(file(c).getPath()); }
}
