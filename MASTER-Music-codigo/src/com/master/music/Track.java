package com.master.music;

public final class Track {
    public final long id, albumId, duration, added;
    public final String title, artist, album, path, folder, key;
    public final int number;

    public Track(long id, String title, String artist, String album, long albumId,
                 long duration, String path, long added, int number) {
        this.id = id; this.title = title; this.artist = artist; this.album = album;
        this.albumId = albumId; this.duration = duration; this.added = added; this.number = number;
        this.path = path == null ? "" : path;
        int cut = this.path.lastIndexOf('/');
        this.folder = cut > 0 ? this.path.substring(0, cut) : "/";
        this.key = Text.normalize(title + " " + artist + " " + album);
    }

    public String artistLabel() { return artist.length() == 0 ? "Artista desconocido" : artist; }
}
