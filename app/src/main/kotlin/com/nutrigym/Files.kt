package com.nutrigym

import com.nutrigym.training.tr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.nutrigym.training.Backup
import com.nutrigym.training.Csv
import com.nutrigym.training.json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Pictures, copies and everything that goes in or out of the app as a file. */
object Files {
    private fun photos(c: Context) = File(c.filesDir, "photos").apply { mkdirs() }
    fun photo(c: Context, name: String) = File(photos(c), name)

    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024) { override fun sizeOf(k: String, v: ImageBitmap) = v.width * v.height * 4 / 1024 }
    fun cached(key: String): ImageBitmap? = cache.get(key)

    /** A picture of the app; null if that exercise has none yet. Call it outside the main thread. */
    fun asset(c: Context, path: String, size: Int = 0): ImageBitmap? = cache.get("$path@$size") ?: runCatching {
        c.assets.open(path).use { it.readBytes() }.let { decode(it, size) }?.asImageBitmap()?.also { cache.put("$path@$size", it) }
    }.getOrNull()

    /** The clips of an exercise: if it opens from behind, the sides that can be seen through, and when each muscle works most. */
    class Figure(val back: Boolean, val clear: Set<String>, val peak: String)
    private val drawn = java.util.concurrent.atomic.AtomicReference<Map<String, Figure>>()
    /** Null if that exercise has no drawing. */
    fun figure(c: Context, exercise: String): Figure? = (drawn.get() ?: runCatching {
        val all = c.assets.list("figures").orEmpty().toSet()
        c.assets.open("figures/list.txt").use { it.readBytes() }.decodeToString().lines().map { it.split('|') }.filter { it.size == 3 }
            .associate { (id, side, peak) -> id to Figure(side == "e", setOf("f", "e").filterTo(HashSet()) { "$id-t$it.mp4" in all }, peak) }
    }.getOrDefault(emptyMap()).also(drawn::set))[exercise]

    private fun decode(b: ByteArray, size: Int): Bitmap? {
        val o = BitmapFactory.Options()
        if (size > 0) { o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.size, o); o.inJustDecodeBounds = false; while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize.coerceAtLeast(1) * 2) >= size) o.inSampleSize = o.inSampleSize.coerceAtLeast(1) * 2 }
        return BitmapFactory.decodeByteArray(b, 0, b.size, o)
    }

    fun picture(c: Context, name: String, size: Int): ImageBitmap? = cache.get("$name@$size") ?: runCatching {
        decode(photo(c, name).readBytes(), size)?.asImageBitmap()?.also { cache.put("$name@$size", it) }
    }.getOrNull()

    /** Copies a chosen photo into the app, smaller and without its place or other hidden data. */
    fun keepPhoto(c: Context, from: Uri, then: (String?) -> Unit) { val main = android.os.Handler(c.mainLooper); Thread { val n = keepPhoto(c.applicationContext, from); main.post { then(n) } }.start() }
    private fun keepPhoto(c: Context, from: Uri): String? = runCatching {
        val bytes = c.contentResolver.openInputStream(from)!!.use { it.readBytes() }
        var b = decode(bytes, 1600) ?: return null
        val turn = when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        val s = minOf(1f, 1600f / maxOf(b.width, b.height))
        if (turn != 0f || s < 1) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(s, s); postRotate(turn) }, true)
        val name = Store.newId() + ".jpg"
        photo(c, name).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        name
    }.getOrNull()

    // --- Sharing

    private fun share(c: Context, type: String, title: String, f: Intent.() -> Unit) {
        runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).apply(f), title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun shareText(c: Context, text: String) = share(c, "text/plain", tr("Compartir")) { putExtra(Intent.EXTRA_TEXT, text) }
    /** Call it outside the main thread. */
    fun shareImage(c: Context, b: Bitmap) {
        val f = File(File(c.cacheDir, "photos").apply { mkdirs() }, "entreno.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(c, "com.nutrigym.files", f)
        share(c, "image/png", tr("Compartir")) { putExtra(Intent.EXTRA_STREAM, uri); clipData = android.content.ClipData.newRawUri("", uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    // --- Copies: a zip with data.json and the photos

    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")
    fun copyName() = "avocado-" + STAMP.format(LocalDateTime.now()) + ".zip"

    fun write(c: Context, out: OutputStream, b: Backup = Store.backup()) = ZipOutputStream(Store.settings.backupPassword.let { p -> if (p.isEmpty()) out.buffered() else Seal.close(out.buffered(), p) }).use { z ->
        z.putNextEntry(ZipEntry("data.json"))
        z.write(json.encodeToString(Backup.serializer(), b).toByteArray())
        z.closeEntry()
        // The photos are JPEG, already as small as they get: copied as they are, without spending battery on it.
        z.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
        for (name in (b.workouts.mapNotNull { it.photo } + b.body.mapNotNull { it.photo }).distinct()) {
            val f = photo(c, name)
            if (!f.isFile) continue
            z.putNextEntry(ZipEntry("photos/$name")); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
    }

    /** Reads a copy whole before touching anything. Returns what it had, or null if the file is not a copy. */
    fun restore(c: Context, from: InputStream, password: String? = null): Backup? {
        val stage = File(c.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var data: Backup? = null
            // First with the password of this phone; if it is not that one, it is asked, not told to be wrong.
            val opened = try { Seal.open(from, password ?: Store.settings.backupPassword.ifEmpty { null }, File(c.cacheDir, "copia.tmp")) } catch (e: Locked) { throw if (password == null) Locked(false) else e }
            ZipInputStream(opened.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name.substringAfterLast('/')
                    if (e.name == "data.json") data = json.decodeFromString(Backup.serializer(), z.readBytes().toString(Charsets.UTF_8))
                    else if (e.name.startsWith("photos/") && name.matches(Regex("[\\w-]+\\.jpg"))) File(stage, name).outputStream().use { z.copyTo(it) }
                }
            }
            val b = data?.takeIf { it.app == "Avocado" || it.app == "NutriGym" } ?: return null
            // Just in case: what there was before stays in the app until the next time.
            File(c.filesDir, "antes-de-restaurar.zip").outputStream().use { write(c, it) }
            for (f in stage.listFiles().orEmpty()) f.copyTo(photo(c, f.name), overwrite = true)
            Store.restore(b)
            Reminders.arm(c)
            return b
        } catch (e: Locked) { throw e } catch (e: Exception) { return null } finally { stage.deleteRecursively(); File(c.cacheDir, "copia.tmp").delete() }
    }

    /** The copy, to send it to another phone. Call it outside the main thread. */
    fun shareCopy(c: Context) {
        val d = File(c.cacheDir, "photos").apply { mkdirs() }
        d.listFiles().orEmpty().filter { it.name.endsWith(".zip") }.forEach { it.delete() }
        val f = File(d, copyName()); f.outputStream().use { write(c, it) }
        val uri = FileProvider.getUriForFile(c, "com.nutrigym.files", f)
        share(c, "application/zip", tr("Enviar la copia")) { putExtra(Intent.EXTRA_STREAM, uri); clipData = android.content.ClipData.newRawUri("", uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    val COPIES = arrayOf("application/zip", "application/x-zip-compressed", "application/x-zip", "application/octet-stream")

    /** After each workout, a copy to the folder the user chose; the last five stay. */
    /** When the app is left, once a day at most, if something changed: also for those who only note what they eat. */
    fun dailyCopy(c: Context) {
        val p = c.getSharedPreferences("copies", Context.MODE_PRIVATE)
        if (Store.writes == 0 || p.getString("day", null) == java.time.LocalDate.now().toString()) return
        // Not in the middle of a workout: finishing it makes its own copy. And after a failure, not again at every
        // glance away from the app: half an hour later.
        if (Store.live != null || (p.getBoolean("failed", false) && System.currentTimeMillis() - p.getLong("tried", 0) < 30 * 60_000L)) return
        autoCopy(c)
    }

    private val copying = java.util.concurrent.atomic.AtomicBoolean(false)

    // The day is noted only when the copy is whole; a copy left half written is deleted, and old ones are only
    // deleted after a new one is whole. What went wrong stays noted, for Ajustes to say it.
    fun autoCopy(c: Context) {
        val folder = Store.settings.backupFolder?.let(Uri::parse) ?: return
        if (!copying.compareAndSet(false, true)) return
        val p = c.getSharedPreferences("copies", Context.MODE_PRIVATE)
        p.edit().putLong("tried", System.currentTimeMillis()).apply()
        // Taken here, on the thread of the screens, so that it is all of one moment.
        val b = runCatching { Store.backup() }.getOrElse { copying.set(false); return }
        Thread {
            var doc: Uri? = null; var whole = false
            runCatching {
                val r = c.contentResolver
                val id = DocumentsContract.getTreeDocumentId(folder)
                doc = DocumentsContract.createDocument(r, DocumentsContract.buildDocumentUriUsingTree(folder, id), "application/zip", copyName())!!
                r.openOutputStream(doc!!)!!.use { write(c, it, b) }
                p.edit().putString("day", java.time.LocalDate.now().toString()).putLong("at", System.currentTimeMillis()).putBoolean("failed", false).apply()
                whole = true
                val mine = ArrayList<Pair<String, String>>()
                r.query(DocumentsContract.buildChildDocumentsUriUsingTree(folder, id), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { q ->
                    while (q.moveToNext()) if (q.getString(0).matches(Regex("(nutrigym|avocado)-\\d{4}-\\d\\d-\\d\\d-\\d{4}.*\\.zip"))) mine += q.getString(0) to q.getString(1)
                }
                for ((_, old) in mine.sortedByDescending { it.first }.drop(5)) DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(folder, old))
            }.onFailure {
                // Only when the new copy is not whole: an old one that could not be deleted is no failure.
                if (!whole) { p.edit().putBoolean("failed", true).apply(); doc?.let { d -> runCatching { DocumentsContract.deleteDocument(c.contentResolver, d) } } }
            }
            copying.set(false)
        }.start()
    }

    fun csv() = Csv.write(Store.history.workouts, Store::exercise)

    // --- What went wrong the last time. It stays in the phone unless the user shares it.

    private fun crash(c: Context) = File(c.filesDir, "fallo.txt")
    fun watch(c: Context) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crash(c).writeText("Avocado ${version(c)} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n${LocalDateTime.now()}\n\n${e.stackTraceToString().take(20_000)}") }
            old?.uncaughtException(t, e)
        }
    }
    fun lastCrash(c: Context): String? = crash(c).takeIf { it.isFile }?.readText()
    fun forgetCrash(c: Context) { crash(c).delete() }
    fun version(c: Context): String = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: ""
}
