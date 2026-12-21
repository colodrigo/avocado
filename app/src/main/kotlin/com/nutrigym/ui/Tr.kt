package com.nutrigym.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nutrigym.training.Numbers
import com.nutrigym.training.Words

/**
 * The app in English. The texts are written in Spanish in the code, each one inside tr() (see Words); assets/en.txt
 * has, for each one, its English (`spanish TAB english`, with {0}, {1}… for the values). tools/marcar.js puts the
 * tr() around new texts that the list has, and tools/textos.js lists the texts, to find the ones still missing.
 */
object Tr {
    /** Read by the screens: when it changes, they are drawn again. */
    var on by mutableStateOf(false); private set
    @Volatile private var table: Map<String, String>? = null

    fun load(c: Context, language: String) {
        if (language == "en" && table == null) {
            val text = runCatching { c.assets.open("en.txt").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            if (text != null) table = parse(text)
        }
        set(language == "en" && table != null)
    }

    /** Also for the tests, without Android. */
    fun read(text: String) { table = parse(text); set(true) }
    fun off() = set(false)

    private fun set(english: Boolean) {
        Words.english = if (english) table else null
        Numbers.english = english
        on = english
    }

    // The list keeps the texts as they are written in the code: \n, \" and \\ are made what they mean.
    private fun parse(text: String): Map<String, String> {
        val m = HashMap<String, String>(4096)
        for (line in text.lineSequence()) {
            val tab = line.indexOf('\t'); if (tab <= 0) continue
            val es = plain(line.substring(0, tab)); val en = plain(line.substring(tab + 1).trimEnd('\r'))
            if (en.isNotEmpty() && en != es) m.putIfAbsent(es, en)
        }
        return m
    }
    private fun plain(s: String) = if ('\\' !in s) s else buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { append(when (val n = s[i + 1]) { 'n' -> '\n'; 't' -> '\t'; else -> n }); i += 2 } else { append(c); i++ }
        }
    }

    /**
     * A text shown whole that is one of the list, as it is: the routines and folders made from the programmes keep
     * their Spanish names ("Pierna") when the language changes, and are shown in English ("Legs"). Only the whole text:
     * nothing is cut or guessed, so a food, a note or a name of the user is shown as it was written.
     */
    fun t(s: String): String { val m = Words.english ?: return s; m[s]?.let { return it }; val x = s.trim(); return if (x.length != s.length && x.isNotEmpty()) m[x]?.let { s.replace(x, it) } ?: s else s }

    /** "5 ingredientes" or "5 ingredients": [one] is the word in Spanish, in the singular. */
    fun count(n: Int, one: String): String {
        if (!on) return "$n $one${if (n == 1) "" else "s"}"
        val w = t(one)
        return "$n ${if (n == 1 || w.endsWith("s")) w else w + "s"}"
    }

    /** The name of the file to read the exercises or programmes from. */
    fun asset(name: String, language: String) = if (language == "en") name.replace(".txt", "-en.txt") else name

    // --- For the tests: texts shown in English that are still the Spanish of the list (a tr() missing).

    @Volatile var watching = false
    val missed: MutableSet<String> = java.util.Collections.synchronizedSet(LinkedHashSet())
    fun check(s: String) {
        val t = table ?: return
        if (!on || !watching) return
        if (s in t || s.trim() in t) return // shown whole in English by t()
        for (piece in s.split(" · ", "\n")) { val p = piece.trim(); if (p != s && p.length > 1 && p in t) missed += p }
    }
}
