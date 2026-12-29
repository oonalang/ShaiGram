package app.hushgram.extension.instagram.download;

import android.content.Context;
import app.hushgram.extension.instagram.direct.KeepInChat;
import java.io.File;
import java.net.URI;
import java.util.function.BooleanSupplier;

public final class StoredDmMedia {
    private StoredDmMedia() {}

    public static final class Source {
        final String url;
        final Downloader.Kind kind;
        final boolean provider;
        Source(String url, Downloader.Kind kind, boolean provider) {
            this.url = url;
            this.kind = kind;
            this.provider = provider;
        }
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object == null ? null : object.getClass().getField(name).get(object);
    }

    private static String url(Object image) throws ReflectiveOperationException {
        return image == null ? null : (String)image.getClass().getMethod("getUrl").invoke(image);
    }

    public static Source read(Object message) {
        try {
            Object visual = DmMediaSave.visualMedia(message);
            if (visual != null) {
                if (KeepInChat.keptMedia(visual) || !"permanent".equals(KeepInChat.viewModeOf(visual))) return null;
                return regular(KeepInChat.picture(visual));
            }
            String audio = VoiceMessage.audio(message);
            if (audio != null) {
                String mode = VoiceMessage.viewMode(message);
                return "permanent".equals(mode) ? new Source(audio, Downloader.Kind.AUDIO, false) : null;
            }
            if (DmMediaSave.hasPlainMedia(message)) {
                Source source = regular(DmMediaSave.plainMedia(message));
                if (source != null) return source;
            }
            Object animation = field(message, "A0b");
            if (animation == null) {
                Object response = field(message, "A0c");
                if (response != null) animation = Class.forName("com.instagram.model.direct.gifs.DirectAnimatedMedia")
                        .getMethod("A00", response.getClass()).invoke(null, response);
            }
            if (animation != null && animation.getClass().getName().equals("com.instagram.model.direct.gifs.DirectAnimatedMedia")) {
                Object image = field(animation, "A02");
                String address = (String)field(image, "A09");
                String path = address == null ? "" : URI.create(address).getPath();
                if (address != null) return new Source(address,
                        path != null && path.toLowerCase(java.util.Locale.ROOT).endsWith(".mp4") ? Downloader.Kind.VIDEO : Downloader.Kind.IMAGE, true);
            }
            Object sticker = field(message, "A0e");
            if (sticker == null) {
                Object response = field(message, "A0f");
                if (response != null) sticker = Class.forName("com.instagram.model.direct.stickerstore.DirectStoreSticker")
                        .getMethod("A00", response.getClass()).invoke(null, response);
            }
            if (sticker != null && sticker.getClass().getName().equals("com.instagram.model.direct.stickerstore.DirectStoreSticker")) {
                Object typed = field(sticker, "A00");
                String address = url(field(typed, "A00"));
                if (address != null) return new Source(address, Downloader.Kind.IMAGE, false);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return null;
    }

    private static Source regular(Object media) {
        if (media == null) return null;
        MediaSave.Rendition video = MediaSave.picked(ReelDownload.renditions(media), true);
        if (video != null) return new Source(video.url, Downloader.Kind.VIDEO, false);
        MediaSave.Rendition picture = MediaSave.picked(StoryDownload.pictures(media), false);
        return picture == null ? null : new Source(picture.url, Downloader.Kind.IMAGE, false);
    }

    public static String fetch(Context context, Source source, File into, BooleanSupplier cancelled) {
        Downloader.Progress progress = new Downloader.Progress() {
            public void transferred(long done, long total) {}
            public void reading(Runnable close) { if (cancelled.getAsBoolean()) close.run(); }
            public boolean cancelled() { return cancelled.getAsBoolean(); }
        };
        MediaUrlPolicy policy = MediaSave.policyFor(context);
        if (source.provider) policy = policy.withMessageProviders();
        Downloader.Result result = Downloader.fetch(source.url, source.kind, into, policy, 64L << 20, progress);
        return result.ok() ? result.mime : null;
    }

    public static boolean export(Context context, File file, String mime) {
        if (file == null || !file.isFile() || mime == null) return false;
        MediaSave.Job job = (writer, progress) -> Downloader.publish(file, mime, writer, progress);
        if (mime.startsWith("audio/")) return MediaSave.startAudio(context.getApplicationContext(), PostDetails.NONE.fromChat(), job) != null;
        if (mime.startsWith("video/")) return MediaSave.start(context.getApplicationContext(), true, PostDetails.NONE.fromChat(), job) != null;
        if (mime.startsWith("image/")) return MediaSave.startPicture(context.getApplicationContext(), PostDetails.NONE.fromChat(), job) != null;
        return false;
    }
}
