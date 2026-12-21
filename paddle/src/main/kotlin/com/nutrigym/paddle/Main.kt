package com.nutrigym.paddle

import com.nutrigym.label.OcrDump
import com.nutrigym.label.Picture
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Bench only: <detector folder> <reader folder> <photos> <out folder> <pass name> <side> [max photos] */
fun main(a: Array<String>) {
    val ocr = PaddleOcr(File(a[0], "inference.onnx").readBytes(), File(a[1], "inference.onnx").readBytes(), PaddleOcr.dict(File(a[1], "inference.yml").readText()), 8)
    val out = File(a[3]).apply { mkdirs() }
    if (a[4] == "pretend") return pretend(ocr, File(a[2]), File(a[5]), out)
    if (a[4] == "strips") return strips(ocr, File(a[2]), a.drop(5), out)
    if (a[4] == "again") return again(ocr, File(a[2]), a.drop(5), out)
    if (a[4] == "table") return tables(ocr, File(a[2]), out)
    if (a[4] == "try") return tries(ocr, File(a[2]), a.drop(6), out)
    val files = File(a[2]).listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }.take(a.getOrNull(6)?.toInt() ?: 99999)
    var ms = 0L
    var n = 0
    val sum = LongArray(4)
    for (f in files) {
        val to = File(out, f.nameWithoutExtension + ".tsv")
        if (to.exists()) continue
        val b = ImageIO.read(f) ?: continue
        val rgb = BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_RGB).apply { createGraphics().drawImage(b, 0, 0, null) }
        val p = Picture(b.width, b.height, rgb.getRGB(0, 0, b.width, b.height, null, 0, b.width))
        val start = System.nanoTime()
        val w = ocr.read(p, a[5].toInt())
        ms += (System.nanoTime() - start) / 1000000
        n++
        for (i in 0..3) sum[i] += ocr.spent[i]
        to.writeText(OcrDump.write(a[4], w))
        if (files.size <= 3) println(w.groupBy { it.line }.values.joinToString("\n") { l -> l.joinToString(" ") { it.text } })
    }
    println("$n photos, ${if (n > 0) ms / n else 0} ms each; prepare/find/read/lines: ${sum.map { it / maxOf(n, 1) }}")
}

/** The table of one photo cut at several "letter:stretch:side", to see which one the reader likes. */
private fun tries(ocr: PaddleOcr, f: File, how: List<String>, to: File) {
    val b = ImageIO.read(f)
    val rgb = BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_RGB).apply { createGraphics().drawImage(b, 0, 0, null) }
    val p = Picture(b.width, b.height, rgb.getRGB(0, 0, b.width, b.height, null, 0, b.width))
    val r = com.nutrigym.label.Region.find(ocr.read(p, 1920)) ?: return println("${f.path}: no table")
    val log = StringBuilder()
    for ((i, h) in how.withIndex()) {
        val c = h.split(':')
        val cut = p.cut(r, c[0].toDouble(), c[1].toDouble()) ?: continue
        val start = System.nanoTime()
        val w = ocr.read(cut, c[2].toInt())
        log.append(OcrDump.write("p$i", w)).append("\n")
        File(to, "words.tsv").writeText(log.toString())
        println("${f.parentFile.name}/${f.name} $h ${cut.w}x${cut.h} ${(System.nanoTime() - start) / 1000000} ms: " + w.groupBy { it.line }.values.joinToString(" | ") { l -> l.joinToString(" ") { it.text } })
    }
}

/** Two readings of each photo, as the app does without the other engine: the whole of it (p1) and its table cut out (p3). */
private fun tables(ocr: PaddleOcr, photos: File, out: File) {
    for (f in photos.listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }) {
        val to = File(out, f.nameWithoutExtension + ".tsv")
        if (to.exists()) continue
        val b = runCatching { ImageIO.read(f) }.getOrNull() ?: continue
        val rgb = BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_RGB).apply { createGraphics().drawImage(b, 0, 0, null) }
        var p = Picture(b.width, b.height, rgb.getRGB(0, 0, b.width, b.height, null, 0, b.width))
        var whole = ocr.read(p, 1280)
        // The app also tries the photo turned.
        fun good(w: List<com.nutrigym.label.OcrWord>) = com.nutrigym.label.LabelReader.read(w).values.size
        if (good(whole) < 4) { var q = p; repeat(3) { q = turned(q); val w = ocr.read(q, 1280); if (good(w) > good(whole)) { whole = w; p = q } } }
        val text = StringBuilder(OcrDump.write("p1", whole))
        com.nutrigym.label.Region.find(whole)?.let { r -> p.cut(r, 40.0, 1.3)?.let { text.append("\n").append(OcrDump.write("p3", ocr.read(it, 1280))) } }
        to.writeText(text.toString())
    }
    println("${out.list()!!.size} read")
}

private fun turned(p: Picture) = Picture(p.h, p.w, IntArray(p.px.size) { i -> p.px[(p.h - 1 - i % p.h) * p.w + i / p.h] })

/** Bench photos read again as p1 and p3, the table placed by the other engine as the app does: <photos> ... <folders with its readings>. */
private fun again(ocr: PaddleOcr, photos: File, places: List<String>, out: File) {
    var n = 0
    for (f in photos.listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }) {
        val to = File(out, f.nameWithoutExtension + ".tsv")
        if (to.exists()) continue
        val b = runCatching { ImageIO.read(f) }.getOrNull() ?: continue
        fun picture(i: BufferedImage): Picture { val rgb = BufferedImage(i.width, i.height, BufferedImage.TYPE_INT_RGB).apply { createGraphics().drawImage(i, 0, 0, null) }; return Picture(i.width, i.height, rgb.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }
        val p = picture(b)
        val text = StringBuilder(OcrDump.write("p1", ocr.read(p, 1280)))
        val (name, words) = places.mapNotNull { File(it, f.nameWithoutExtension + ".tsv").takeIf { t -> t.exists() } }.flatMap { OcrDump.read(it.readText()) }
            .filter { it.first == "plain" || it.first.startsWith("turn") }.distinctBy { it.first }.maxByOrNull { com.nutrigym.label.LabelReader.read(it.second).score } ?: ("" to emptyList())
        com.nutrigym.label.Region.find(words)?.let { r ->
            val k = 2600.0 / maxOf(b.width, b.height)
            var q = if (k >= 1) p else picture(BufferedImage((b.width * k).toInt(), (b.height * k).toInt(), BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b, 0, 0, width, height, null); dispose() } })
            repeat((name.removePrefix("turn").toIntOrNull() ?: 0) / 90) { q = turned(q) }
            q.cut(r, 40.0, 1.3)?.let { text.append("\n").append(OcrDump.write("p3", ocr.read(it, 1280))) }
        }
        to.writeText(text.toString()); n++
    }
    println("$n read")
}
/** The doubtful rows of every photo read again larger (pass "z1"): <photos> ... <google folders, then "/", then the rest>. */
private fun strips(ocr: PaddleOcr, photos: File, places: List<String>, out: File) {
    var n = 0; var asked = 0; var ms = 0L; var whole = 0L
    for (f in photos.listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }) {
        val all = places.filter { it != "/" }.mapNotNull { File(it, f.nameWithoutExtension + ".tsv").takeIf { t -> t.exists() } }
            .flatMap { t -> OcrDump.read(t.readText()).map { (p, w) -> (if (p == "plain" && t.parentFile.name.startsWith("c")) t.parentFile.name else p) to w } }.distinctBy { it.first }
        val seen = all.filter { it.first == "plain" || it.first.startsWith("turn") }.maxByOrNull { com.nutrigym.label.LabelReader.read(it.second).score } ?: continue
        val r = com.nutrigym.label.LabelReader.best(all.map { it.second }, all.map { if (Regex("p\\d+").matches(it.first)) 2.0 else 1.0 })
        if (r.doubtful.isEmpty()) continue
        asked++
        val b = runCatching { ImageIO.read(f) }.getOrNull() ?: continue
        val k = minOf(1.0, 2600.0 / maxOf(b.width, b.height))
        val i = BufferedImage((b.width * k).toInt(), (b.height * k).toInt(), BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b, 0, 0, width, height, null); dispose() } }
        var q = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
        repeat((seen.first.removePrefix("turn").toIntOrNull() ?: 0) / 90) { q = turned(q) }
        val t0 = System.currentTimeMillis()
        val w = com.nutrigym.label.Strips.again(q, seen.second, r.doubtful) { p -> ocr.read(p, maxOf(p.w, p.h).coerceAtMost(1600)) } ?: continue
        ms += System.currentTimeMillis() - t0
        val t1 = System.currentTimeMillis()
        com.nutrigym.label.Region.find(seen.second)?.let { g -> q.cut(g, 40.0, 1.3)?.let { ocr.read(it, 1280) } }
        whole += System.currentTimeMillis() - t1
        File(out, f.nameWithoutExtension + ".tsv").writeText(OcrDump.write("z1", w)); n++
    }
    println("$asked with doubts, $n read again; ${ms / maxOf(1, n)} ms the rows, ${whole / maxOf(1, n)} ms the table")
}
/**
 * Good labels made worse on purpose: printed smaller ("s5" to "s13" with -Dletters, pixels of a letter) and rolled on a can that turns
 * ("v1" to "v9"). <photos> ... <folder with the readings>. Only labels with large letters that read whole.
 */
private fun pretend(ocr: PaddleOcr, photos: File, readings: File, out: File) {
    var n = 0
    fun draw(p: Picture) = BufferedImage(p.w, p.h, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.w, p.h, p.px, 0, p.w) }
    fun pic(i: BufferedImage) = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
    fun size(i: BufferedImage, w: Int, h: Int): BufferedImage {
        val s = if (w < i.width) i.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING) else i
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(s, 0, 0, w, h, null); dispose() } }
    }
    for (f in photos.listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }) {
        if (n >= 60) break
        val words = OcrDump.read(File(readings, f.nameWithoutExtension + ".tsv").takeIf { it.exists() }?.readText() ?: continue).firstOrNull { it.first == "p1" }?.second ?: continue
        val r = com.nutrigym.label.Region.find(words) ?: continue
        val whole = com.nutrigym.label.LabelReader.read(words)
        if (r.letter < 22 || !whole.complete || whole.consistent != true) continue
        val cut = pic(ImageIO.read(f) ?: continue).cut(r, 24.0, 1.0) ?: continue
        if (cut.w < 300) continue
        val text = StringBuilder(OcrDump.write("flat", ocr.read(cut, 1280)))
        val im = draw(cut)
        for (letter in if (System.getProperty("letters") != null) listOf(5, 6, 8, 10, 13) else emptyList()) {
            val k = letter / 24.0
            val small = size(im, (cut.w * k).toInt(), (cut.h * k).toInt())
            text.append("\n").append(OcrDump.write("s$letter", ocr.read(pic(size(small, (cut.w * 40 / 24.0 * 1.3).toInt(), (cut.h * 40 / 24.0).toInt())), 1280)))
        }
        // The table goes round 230 degrees of the can, and about 120 are seen at once.
        val radius = cut.w / Math.toRadians(230.0)
        for ((i, turn) in (-80..80 step 20).toList().withIndex()) {
            val w = (2 * radius * 0.94).toInt(); val bend = 0.12 * radius; val h = cut.h + bend.toInt() + 8
            val px = IntArray(w * h) { 0x909090 }
            val near = 1 - 0.015 * i // The hand never keeps the same distance.
            for (y in 0 until h) for (x in 0 until w) {
                val s = (x - w / 2.0) / radius / near
                if (s <= -0.94 || s >= 0.94) continue
                val a = Math.asin(s)
                val u = (a + Math.toRadians(turn.toDouble())) * radius + cut.w / 2.0
                val v = (y - bend * Math.cos(a) * 1.0) / near
                val ix = Math.floor(u).toInt(); val iy = Math.floor(v).toInt()
                if (ix < 0 || iy < 0 || ix >= cut.w - 1 || iy >= cut.h - 1) continue
                val fx = u - ix; val fy = v - iy; var o = 0
                for (sh in intArrayOf(16, 8, 0)) {
                    fun c(q: Int) = (cut.px[q] shr sh and 255).toDouble()
                    val at = iy * cut.w + ix
                    o = o or (((c(at) * (1 - fx) + c(at + 1) * fx) * (1 - fy) + (c(at + cut.w) * (1 - fx) + c(at + cut.w + 1) * fx) * fy).toInt() shl sh)
                }
                px[y * w + x] = o
            }
            val p = Picture(w, h, px)
            if (n < 2) ImageIO.write(draw(p), "jpg", File(out, "${f.nameWithoutExtension}-v${i + 1}.jpg"))
            val first = ocr.read(p, 1280)
            text.append("\n").append(OcrDump.write("v${i + 1}", com.nutrigym.label.Region.find(first)?.let { p.cut(it, 40.0, 1.3) }?.let { ocr.read(it, 1280) } ?: first))
        }
        File(out, f.nameWithoutExtension + ".tsv").writeText(text.toString()); n++
    }
    println("$n labels")
}