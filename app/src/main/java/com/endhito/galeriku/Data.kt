package com.endhito.galeriku

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Properties

data class MediaItem(
    val id: Long = 0, val uri: Uri, val name: String = "", val mime: String = "",
    val isVideo: Boolean = false, val dateAdded: Long = 0, val size: Long = 0,
    val width: Int = 0, val height: Int = 0, val duration: Long = 0,
    val bucket: String = "", val path: String = "",
    val inVault: Boolean = false, val vaultPath: String = "", val expires: Long = 0
) { fun key() = uri.toString() }

class Prefs(ctx: Context) {
    val p: SharedPreferences = ctx.getSharedPreferences("galeriku", Context.MODE_PRIVATE)
    var favourites: MutableSet<String>
        get() = HashSet(p.getStringSet("favourites", emptySet()) ?: emptySet())
        set(v) { p.edit().putStringSet("favourites", v).apply() }
    var hiddenBuckets: MutableSet<String>
        get() = HashSet(p.getStringSet("hiddenBuckets", emptySet()) ?: emptySet())
        set(v) { p.edit().putStringSet("hiddenBuckets", v).apply() }
    var columns: Int get() = p.getInt("columns", 3).coerceIn(2, 5); set(v) { p.edit().putInt("columns", v).apply() }
    var sort: Int get() = p.getInt("sort", 0); set(v) { p.edit().putInt("sort", v).apply() }
    var theme: String get() = p.getString("theme", "sistem") ?: "sistem"; set(v) { p.edit().putString("theme", v).apply() }
    var onboarded: Boolean get() = p.getBoolean("onboarded", false); set(v) { p.edit().putBoolean("onboarded", v).apply() }
    var deletePermanentDefault: Boolean
        get() = p.getBoolean("delete_permanent_default", false)
        set(v) { p.edit().putBoolean("delete_permanent_default", v).apply() }
    var videoAutoplay: Boolean get() = p.getBoolean("video_autoplay", true)
        set(v) { p.edit().putBoolean("video_autoplay", v).apply() }
    var videoLoop: Boolean get() = p.getBoolean("video_loop", false)
        set(v) { p.edit().putBoolean("video_loop", v).apply() }
    fun hasPin() = p.contains("vaultPinHash")
    fun checkPin(pin: String) = pinHash(p.getString("vaultPinSalt", "") ?: "", pin) == (p.getString("vaultPinHash", "") ?: "")
    fun setPin(pin: String) {
        val saltBytes = ByteArray(16); SecureRandom().nextBytes(saltBytes)
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        p.edit().putString("vaultPinSalt", salt).putString("vaultPinHash", pinHash(salt, pin)).apply()
    }
}

fun pinHash(salt: String, pin: String): String = try {
    MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
} catch (e: Exception) { "" }

object MediaRepo {
    fun load(ctx: Context): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        queryInto(ctx, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, out)
        queryInto(ctx, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, out)
        return out.filter { it.size > 0 }.sortedByDescending { it.dateAdded }
    }
    private fun queryInto(ctx: Context, collection: Uri, video: Boolean, out: MutableList<MediaItem>) {
        val proj = mutableListOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        if (Build.VERSION.SDK_INT >= 29) proj.add(MediaStore.MediaColumns.RELATIVE_PATH)
        if (video) proj.add(MediaStore.Video.Media.DURATION)
        var c: Cursor? = null
        try {
            c = ctx.contentResolver.query(collection, proj.toTypedArray(), null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")
            while (c != null && c.moveToNext()) {
                var i = 8
                val path = if (Build.VERSION.SDK_INT >= 29) c.getString(i++) ?: "" else ""
                val dur = if (video) c.getLong(i) else 0L
                val id = c.getLong(0)
                out.add(MediaItem(id, ContentUris.withAppendedId(collection, id),
                    c.getString(1) ?: "", c.getString(2) ?: "", video, c.getLong(3),
                    c.getLong(4), c.getInt(5), c.getInt(6), dur, c.getString(7) ?: "", path))
            }
        } catch (e: Exception) { } finally { c?.close() }
    }
    /** Item tunggal dari intent VIEW (buka foto/video dari aplikasi File). */
    fun itemFromUri(ctx: Context, uri: Uri): MediaItem {
        var name = uri.lastPathSegment ?: "Media"; var size = 0L
        try {
            ctx.contentResolver.query(uri, arrayOf(
                android.provider.OpenableColumns.DISPLAY_NAME,
                android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { name = c.getString(0) ?: name; size = c.getLong(1) } }
        } catch (e: Exception) { }
        val mime = try { ctx.contentResolver.getType(uri) ?: "" } catch (e: Exception) { "" }
        val video = mime.startsWith("video") || listOf(".mp4", ".mov", ".mkv", ".webm")
            .any { name.lowercase().endsWith(it) }
        return MediaItem(0, uri, name, mime, video,
            System.currentTimeMillis() / 1000, size, bucket = "Dibuka dari aplikasi lain")
    }
    fun loadTrash(ctx: Context): List<MediaItem> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val out = mutableListOf<MediaItem>()
        for ((collection, video) in listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true)) {
            val proj = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME, "date_expires")
            val args = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY) }
            var c: Cursor? = null
            try {
                c = ctx.contentResolver.query(collection, proj, args, null)
                while (c != null && c.moveToNext()) {
                    val id = c.getLong(0)
                    out.add(MediaItem(id, ContentUris.withAppendedId(collection, id),
                        c.getString(1) ?: "", c.getString(2) ?: "", video, c.getLong(3),
                        c.getLong(4), bucket = c.getString(5) ?: "", expires = c.getLong(6)))
                }
            } catch (e: Exception) { } finally { c?.close() }
        }
        return out.sortedByDescending { it.dateAdded }
    }
}

// ---------------- Brankas (format sama persis v1.6) ----------------
object Vault {
    fun dir(ctx: Context): File = File(ctx.filesDir, "vault").apply { mkdirs() }
    fun sanitize(name: String): String {
        var s = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (s.isEmpty() || s.startsWith(".")) s = "media$s"
        return s
    }
    fun list(ctx: Context): List<MediaItem> {
        val files = dir(ctx).listFiles { f -> f.isFile && !f.name.endsWith(".meta") } ?: return emptyList()
        return files.map { f ->
            var name = f.name; var mime = ""; var video = false
            var date = f.lastModified() / 1000; var w = 0; var h = 0; var dur = 0L
            try {
                val props = Properties()
                File(f.path + ".meta").inputStream().use { props.load(it) }
                name = props.getProperty("name", name); mime = props.getProperty("mime", "")
                video = props.getProperty("video", "false") == "true"
                date = props.getProperty("date", "$date").toLongOrNull() ?: date
                w = props.getProperty("width", "0").toIntOrNull() ?: 0
                h = props.getProperty("height", "0").toIntOrNull() ?: 0
                dur = props.getProperty("duration", "0").toLongOrNull() ?: 0
            } catch (e: Exception) { }
            if (mime.isEmpty()) {
                val lower = name.lowercase()
                video = listOf(".mp4", ".mov", ".mkv", ".webm").any { lower.endsWith(it) }
                mime = if (video) "video/mp4" else "image/jpeg"
            }
            MediaItem(0, Uri.fromFile(f), name, mime, video, date, f.length(), w, h, dur,
                "Brankas", "", true, f.path)
        }.sortedByDescending { it.dateAdded }
    }
    /** Salin ke brankas; return item yang berhasil. */
    fun copyIn(ctx: Context, items: List<MediaItem>): List<MediaItem> {
        val ok = mutableListOf<MediaItem>()
        for (item in items) {
            val dest = File(dir(ctx), "${System.currentTimeMillis()}_${sanitize(item.name)}")
            var written = 0L
            try {
                ctx.contentResolver.openInputStream(item.uri)?.use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = input.read(buf); if (n <= 0) break
                            output.write(buf, 0, n); written += n }
                    }
                }
            } catch (e: Exception) { }
            if (written <= 0 || (item.size > 0 && written != item.size)) { dest.delete(); continue }
            try {
                val props = Properties().apply {
                    setProperty("name", item.name); setProperty("mime", item.mime)
                    setProperty("video", item.isVideo.toString()); setProperty("date", item.dateAdded.toString())
                    setProperty("size", written.toString()); setProperty("width", item.width.toString())
                    setProperty("height", item.height.toString()); setProperty("duration", item.duration.toString())
                    setProperty("bucket", item.bucket)
                }
                File(dest.path + ".meta").outputStream().use { props.store(it, "GaleriKu vault") }
            } catch (e: Exception) { }
            ok.add(item)
        }
        return ok
    }
    fun delete(item: MediaItem) { File(item.vaultPath).delete(); File(item.vaultPath + ".meta").delete() }
    /** Pulihkan ke Pictures/GaleriKu atau Movies/GaleriKu; true bila sukses. */
    fun restore(ctx: Context, item: MediaItem): Boolean {
        val src = File(item.vaultPath); if (!src.exists()) return false
        val collection = if (item.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mime.ifEmpty { if (item.isVideo) "video/mp4" else "image/jpeg" })
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, if (item.isVideo) "Movies/GaleriKu" else "Pictures/GaleriKu")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = ctx.contentResolver.insert(collection, values) ?: return false
        var written = 0L
        try {
            ctx.contentResolver.openOutputStream(uri)?.use { output ->
                src.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = input.read(buf); if (n <= 0) break
                        output.write(buf, 0, n); written += n }
                }
            }
        } catch (e: Exception) { }
        if (written != src.length()) { try { ctx.contentResolver.delete(uri, null, null) } catch (e: Exception) { }; return false }
        if (Build.VERSION.SDK_INT >= 29) {
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, done, null, null)
        }
        delete(item); return true
    }
}

class VaultProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.endhito.galeriku.files"
        fun uriFor(f: File): Uri = Uri.Builder().scheme("content").authority(AUTHORITY)
            .appendPath("vault").appendPath(f.name).build()
    }
    override fun onCreate() = true
    private fun resolve(uri: Uri): File? {
        val name = uri.lastPathSegment ?: return null
        if (name.contains("/") || name.contains("..")) return null
        val dir = File(context!!.filesDir, "vault")
        val f = File(dir, name)
        return if (f.canonicalPath.startsWith(dir.canonicalPath)) f else null
    }
    override fun openFile(uri: Uri, mode: String) =
        resolve(uri)?.takeIf { it.exists() }?.let {
            android.os.ParcelFileDescriptor.open(it, android.os.ParcelFileDescriptor.MODE_READ_ONLY) }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
        val cursor = android.database.MatrixCursor(arrayOf(
            android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE))
        resolve(uri)?.takeIf { it.exists() }?.let { cursor.addRow(arrayOf(it.name, it.length())) }
        return cursor
    }
    override fun getType(uri: Uri): String {
        val name = uri.lastPathSegment?.lowercase() ?: return "application/octet-stream"
        return when {
            name.endsWith(".mp4") -> "video/mp4"; name.endsWith(".mov") -> "video/quicktime"
            name.endsWith(".png") -> "image/png"; name.endsWith(".gif") -> "image/gif"
            name.endsWith(".webp") -> "image/webp"; else -> "image/jpeg" }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

fun hashSample(ctx: Context, item: MediaItem): String? {
    return try {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(item.size.toString().toByteArray(Charsets.UTF_8))
        val pfd = ctx.contentResolver.openFileDescriptor(item.uri, "r") ?: return null
        pfd.use {
            java.io.FileInputStream(it.fileDescriptor).channel.use { channel ->
                val offsets = longArrayOf(0, maxOf(0, item.size / 2 - 32768), maxOf(0, item.size - 65536))
                val buffer = ByteArray(65536)
                for (offset in offsets) {
                    channel.position(offset)
                    val read = channel.read(java.nio.ByteBuffer.wrap(buffer))
                    if (read > 0) md.update(buffer, 0, read)
                }
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) { null }
}

fun fmtSize(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1073741824.0)
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
fun fmtDuration(ms: Long): String {
    val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
}
fun dateLabel(sec: Long): String {
    val cal = java.util.Calendar.getInstance()
    val today = cal.get(java.util.Calendar.DAY_OF_YEAR); val year = cal.get(java.util.Calendar.YEAR)
    cal.timeInMillis = sec * 1000
    val d = cal.get(java.util.Calendar.DAY_OF_YEAR); val y = cal.get(java.util.Calendar.YEAR)
    val fmt = java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("id", "ID"))
    return when {
        y == year && d == today -> "Hari ini"
        y == year && d == today - 1 -> "Kemarin"
        else -> fmt.format(java.util.Date(sec * 1000))
    }
}
