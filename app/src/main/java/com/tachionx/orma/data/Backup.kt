package com.tachionx.orma.data

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The copy of everything: a zip with data.json and the receipt photos. Copies made by version 1.0 were plain JSON and still open. */
object Backup {
    class Loaded(val json: String, val photos: File?)
    private val PHOTO = Regex("photos/p\\d{1,20}\\.jpg")
    private const val LIMIT = 256L * 1024 * 1024

    fun write(out: OutputStream, json: String, photos: List<File>) = ZipOutputStream(out).use { z ->
        z.putNextEntry(ZipEntry("data.json")); z.write(json.toByteArray()); z.closeEntry()
        photos.filter { it.isFile && PHOTO.matches("photos/" + it.name) }.distinctBy { it.name }.forEach { f -> z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
    }

    /** Photos are unpacked into [tmp]; only names Orma itself gives are accepted. */
    fun read(input: InputStream, tmp: File): Loaded {
        val b = BufferedInputStream(input); b.mark(4); val head = ByteArray(2); val n = b.read(head); b.reset()
        if (n < 2 || head[0] != 'P'.code.toByte() || head[1] != 'K'.code.toByte()) return Loaded(String(take(b, LIMIT)), null)
        tmp.deleteRecursively(); tmp.mkdirs(); var json: String? = null; var total = 0L
        ZipInputStream(b).use { z -> while (true) { val e = z.nextEntry ?: break
            if (e.name == "data.json") json = String(take(z, LIMIT))
            else if (PHOTO.matches(e.name)) { val bytes = take(z, 32L * 1024 * 1024); total += bytes.size; require(total < LIMIT * 4); File(tmp, e.name.substringAfter('/')).writeBytes(bytes) } } }
        return Loaded(requireNotNull(json), tmp)
    }
    private fun take(s: InputStream, limit: Long): ByteArray { val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(65536); while (true) { val k = s.read(buf); if (k < 0) break; o.write(buf, 0, k); require(o.size() <= limit) }; return o.toByteArray() }
}
