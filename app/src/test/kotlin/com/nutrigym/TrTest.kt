package com.nutrigym

import com.nutrigym.training.tr
import com.nutrigym.ui.Tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

class TrTest {
    @After fun done() = Tr.off()

    @Test fun texts() {
        Tr.read("{0} de {1}\t{1} of {0}\nHoy\tToday\nDos\\nlíneas\tTwo\\nlines\nIgual\tIgual")
        assertEquals("Today", tr("Hoy"))
        assertEquals("5 of 3", tr("{0} de {1}", 3, 5))
        assertEquals("Two\nlines", tr("Dos\nlíneas"))
        // Only what is marked: what the user wrote stays as it is, even if it is a word of the list.
        assertEquals("Copos de avena", tr("Copos de avena"))
        assertEquals("Today", Tr.t("Hoy"))
        Tr.off()
        assertEquals("Hoy", tr("Hoy")); assertEquals("3 de 5", tr("{0} de {1}", 3, 5))
    }

    @Test fun realList() {
        Tr.read(java.io.File("src/main/assets/en.txt").readText())
        assertEquals("SET", tr("SERIE"))
        assertEquals("3 of 5", tr("{0} de {1}", 3, 5))
        assertEquals("Heaviest weight", com.nutrigym.training.Best.WEIGHT.es)
        assertEquals("82.5", com.nutrigym.training.short(82.5))
        Tr.off()
        assertEquals("Mayor peso", com.nutrigym.training.Best.WEIGHT.es)
        assertEquals("82,5", com.nutrigym.training.short(82.5))
    }

    @Test fun sealed() {
        val t = java.io.File.createTempFile("copia", ".tmp"); t.deleteOnExit()
        val big = ByteArray(300_000) { (it * 7).toByte() }
        val out = ByteArrayOutputStream()
        Seal.close(out, "clave-de-prueba").use { it.write(big) }
        val sealed = out.toByteArray()
        assertEquals(big.toList(), Seal.open(sealed.inputStream(), "clave-de-prueba", t).readBytes().toList())
        assertThrows(Locked::class.java) { Seal.open(sealed.inputStream(), null, t) }
        assertThrows(Locked::class.java) { Seal.open(sealed.inputStream(), "otra", t) }
        // A byte changed: the seal does not hold.
        assertThrows(Locked::class.java) { Seal.open(sealed.copyOf().also { it[1000] = (it[1000] + 1).toByte() }.inputStream(), "clave-de-prueba", t) }
        assertEquals("zip", Seal.open("zip".toByteArray().inputStream(), null, t).readBytes().toString(Charsets.UTF_8))
    }
}
