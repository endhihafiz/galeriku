package com.endhito.galeriku;

import android.net.Uri;

public class MediaItem {
    public long id;
    public Uri uri;
    public String name = "";
    public String mime = "";
    public boolean isVideo;
    public long dateAdded;      // detik
    public long size;
    public int width;
    public int height;
    public long duration;       // ms, video saja
    public String bucket = "";
    public String path = "";    // relative path / folder
    public boolean inVault;      // file di brankas privat
    public String vaultPath = "";// path file brankas
    public long expires;         // sampah: kedaluwarsa (detik)

    public String key() { return uri.toString(); }
}
