package app.hushgram.extension.instagram.download;

import android.content.Context;
import android.widget.Toast;
import app.hushgram.extension.shared.Utils;
import app.hushgram.extension.shared.settings.HushgramPause;
import java.lang.ref.WeakReference;
import java.util.Collections;

public final class InstantPhoto {
    private static WeakReference<Object> active = new WeakReference<>(null);
    private static int key = 0x53470000;
    private InstantPhoto() {}

    public static synchronized int bind(Object photo, Integer mode) {
        if (photo == null || !Utils.settingsReady() || HushgramPause.isPaused()) {
            active.clear();
            return 0;
        }
        if (active.get() != photo) {
            active = new WeakReference<>(photo);
            key = key == 0x5347ffff ? 0x53470001 : key + 1;
        }
        return key;
    }

    public static synchronized int current() { return key; }

    public static synchronized void select(int id) {
        if (id != key || HushgramPause.isPaused()) return;
        Context context = Utils.getContext();
        if (context == null) return;
        try {
            Object instant = active.get();
            if (instant != null) {
                Object mode = instant.getClass().getField("A0C").get(instant);
                if (!Integer.valueOf(2).equals(mode)) {
                    Toast.makeText(context,mode == null ? "Instagram did not confirm this Instant can be saved." :
                        "Only permanent photos can be saved.",Toast.LENGTH_LONG).show();
                    return;
                }
                Object image = instant.getClass().getMethod("A00").invoke(instant);
                if (image != null) {
                    String url = (String) image.getClass().getMethod("getUrl").invoke(image);
                    if (url != null && url.startsWith("https://") &&
                        MediaSave.savePhoto(context, Collections.singletonList(MediaSave.Rendition.of(url)), null)) return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        Toast.makeText(context,"This Instant is no longer available to save.",Toast.LENGTH_SHORT).show();
    }
}
