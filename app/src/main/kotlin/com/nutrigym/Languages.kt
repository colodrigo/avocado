package com.nutrigym

import com.nutrigym.training.tr

import com.nutrigym.label.Dictionary
import com.nutrigym.label.Lexicon
import com.nutrigym.training.Settings

/** The languages in which labels are read: those of the app and the files added by the user. */
object Languages {
    class Language(val dictionary: Dictionary, val own: Boolean, val on: Boolean)

    /** A file called like one of the app takes its place. */
    fun all(s: Settings = Store.settings): List<Language> {
        val own = s.ownLabels.mapNotNull { (id, text) -> runCatching { Dictionary.parse(id, text) }.getOrNull() }
        return own.map { Language(it, true, it.id !in s.labelsOff) } + Lexicon.IDS.filter { id -> own.none { it.id == id } }.map { Language(Lexicon.inside(it)!!, false, it !in s.labelsOff) }
    }

    fun apply(s: Settings) { if (s.labelsOff.isEmpty() && s.ownLabels.isEmpty()) Lexicon.useAll() else Lexicon.use(all(s).filter { it.on }.map { it.dictionary }) }

    fun turn(id: String, on: Boolean) = Store.change { it.copy(labelsOff = if (on) it.labelsOff - id else it.labelsOff + id) }
    /** Throws if it is not a dictionary. */
    fun add(file: String, text: String): Dictionary {
        val id = file.substringBeforeLast('.').lowercase().filter { it.isLetterOrDigit() || it == '-' }.take(20).ifEmpty { "propio" }
        val d = Dictionary.parse(id, text)
        require(id in Store.settings.ownLabels || Store.settings.ownLabels.size < 10) { tr("Ya hay 10 añadidos. Quita alguno antes") }
        Store.change { it.copy(ownLabels = it.ownLabels + (id to text), labelsOff = it.labelsOff - id) }
        return d
    }
    fun drop(id: String) = Store.change { it.copy(ownLabels = it.ownLabels - id, labelsOff = it.labelsOff - id) }
}
