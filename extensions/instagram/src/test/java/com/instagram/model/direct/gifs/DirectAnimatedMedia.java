package com.instagram.model.direct.gifs;

public final class DirectAnimatedMedia {
    public final Image A02;
    public DirectAnimatedMedia(String url) { A02 = new Image(url); }
    public static DirectAnimatedMedia A00(Packed packed) { return new DirectAnimatedMedia(packed.url); }

    public static final class Packed {
        final String url;
        public Packed(String url) { this.url = url; }
    }

    public static final class Image {
        public final String A09;
        public Image(String url) { A09 = url; }
    }
}
