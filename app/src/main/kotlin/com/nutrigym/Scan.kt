package com.nutrigym

import android.content.Context
import android.graphics.Bitmap
import com.nutrigym.label.LabelResult
import java.io.File

/** The models are heavy: one scanner for the whole app. */
object Engine {
    private var scanner: LabelScanner? = null
    private var used = 0L
    @Synchronized fun get(c: Context): LabelScanner { used = android.os.SystemClock.elapsedRealtime(); return scanner ?: LabelScanner(c.applicationContext).also { scanner = it } }
    /** The camera of the reader is open: the engine is not freed meanwhile. */
    @Volatile var reading = false

    /** When Android is short of memory and the app is not in sight: the models (some 100 MB) are loaded again at the next scan. */
    @Synchronized fun free() {
        if (reading || android.os.SystemClock.elapsedRealtime() - used < 120_000) return
        scanner?.close(); scanner = null
    }
}

/** What one scan read, handed from the camera to the food screen. Nothing of it is written to the phone. */
class Scan(val result: LabelResult, val pictures: List<Bitmap>) {
    companion object {
        /** Handed over from the camera to the result screen. */
        @Volatile var last: Scan? = null

        /** The scans that older versions kept for the tests of the reader: deleted once. */
        fun forget(c: Context) {
            for (d in listOfNotNull(c.getExternalFilesDir("scans"), File(c.filesDir, "scans"))) if (d.exists()) d.deleteRecursively()
        }
    }
}
