package com.nutrigym.label

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Bench only. Crops <bench> <ocr folders> <passes> <out folder> <letter px> <stretch> <mode> [exam|all] */
fun main(a: Array<String>) {
    val dir = File(a[0])
    val ocr = a[1].split(",").map { File(dir, it) }
    val only = a[2].split(",").toSet()
    val out = File(a[3]).apply { mkdirs() }
    val letter = a[4].toDouble()
    val stretch = a[5].toDouble()
    val mode = a[6]
    val codes = File(dir, "sample.tsv").readLines().drop(1).map { it.split('\t')[0] }
    val use = when (a.getOrNull(7)) { "exam" -> codes.drop(300); "all" -> codes; else -> codes.take(300) }
    var n = 0
    for (code in use) {
        val passes = ocr.mapNotNull { File(it, "$code.tsv").takeIf { f -> f.exists() } }.flatMap { OcrDump.read(it.readText()) }.distinctBy { it.first }
            .filter { it.first in only }
        // Only passes on the photo as it is, or turned: their coordinates are those of the picture.
        val (name, words) = passes.maxByOrNull { LabelReader.read(it.second).score } ?: continue
        val r = Region.find(words) ?: continue
        val photo = File(if (a.size > 8) File(a[8]) else File(dir, "images"), "$code.jpg").takeIf { it.exists() } ?: continue
        val img = turned(shrunk(ImageIO.read(photo) ?: continue), name.removePrefix("turn").toIntOrNull() ?: 0)
        val whole = Picture(img.width, img.height, img.getRGB(0, 0, img.width, img.height, null, 0, img.width))
        val p = (whole.cut(r, letter, stretch) ?: continue).let { when (mode) { "even" -> it.even(55.0, 14); "soft" -> it.even(38.0, 8); "sharp" -> it.sharp(); else -> it } }
        val b = BufferedImage(p.w, p.h, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.w, p.h, p.px, 0, p.w) }
        val w = ImageIO.getImageWritersByFormatName("jpg").next()
        w.output = ImageIO.createImageOutputStream(File(out, "$code.jpg").apply { delete() })
        w.write(null, IIOImage(b, null, null), w.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.93f })
        (w.output as java.io.Closeable).close()
        n++
    }
    println("$n crops")
}

/** The phone loads nothing larger than this, and its coordinates refer to that size. */
private fun shrunk(b: BufferedImage): BufferedImage {
    val k = 2600.0 / maxOf(b.width, b.height)
    if (k >= 1) return b
    val out = BufferedImage((b.width * k).toInt(), (b.height * k).toInt(), BufferedImage.TYPE_INT_RGB)
    out.createGraphics().apply { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b, 0, 0, out.width, out.height, null); dispose() }
    return out
}

private fun turned(b: BufferedImage, degrees: Int): BufferedImage {
    if (degrees == 0) return b
    val flip = degrees == 180
    val out = BufferedImage(if (flip) b.width else b.height, if (flip) b.height else b.width, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until b.height) for (x in 0 until b.width) when (degrees) {
        90 -> out.setRGB(b.height - 1 - y, x, b.getRGB(x, y))
        180 -> out.setRGB(b.width - 1 - x, b.height - 1 - y, b.getRGB(x, y))
        else -> out.setRGB(y, b.width - 1 - x, b.getRGB(x, y))
    }
    return out
}
