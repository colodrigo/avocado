package com.nutrigym.training

/**
 * The words of the app in the language chosen. The texts are written in Spanish in the code, each one inside tr():
 * tr("Hace {0} días", n). The app gives [english] (Spanish to English, from assets/en.txt) when it is in English.
 * Only what is inside tr() is translated: what the user wrote is never touched.
 */
object Words {
    @Volatile var english: Map<String, String>? = null
}

/** [es] in the language of the app, with {0}, {1}… replaced by [a]. */
fun tr(es: String, vararg a: Any?): String {
    val t = Words.english?.get(es) ?: es
    if (a.isEmpty()) return t
    val out = StringBuilder(t.length + 16)
    var i = 0
    while (i < t.length) {
        val c = t[i]
        if (c == '{') {
            val end = t.indexOf('}', i)
            val n = if (end > i + 1) t.substring(i + 1, end).toIntOrNull() else null
            if (n != null && n < a.size) { out.append(a[n]); i = end + 1; continue }
        }
        out.append(c); i++
    }
    return out.toString()
}
