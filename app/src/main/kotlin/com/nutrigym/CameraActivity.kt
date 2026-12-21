package com.nutrigym

import com.nutrigym.training.tr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.util.Size
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.nutrigym.label.LabelResult
import com.nutrigym.label.Nutrient
import com.nutrigym.label.Region
import java.util.concurrent.Executors
import kotlin.math.min

/** Reads the label while the camera moves over it, and stops by itself when it is sure. */
class CameraActivity : ComponentActivity() {
    private val scanner by lazy { Engine.get(this) }
    private val live by lazy { Live(scanner) }
    private val frames = Executors.newSingleThreadExecutor()
    private val careful = Executors.newSingleThreadExecutor()
    private val kept = ArrayList<Pair<Double, Bitmap>>()
    private lateinit var view: PreviewView
    private lateinit var outline: Outline
    private lateinit var advice: TextView
    private lateinit var values: TextView
    private var camera: Camera? = null
    private var provider: ProcessCameraProvider? = null
    /** The last frame with text but no table: what to study when the scan fails. */
    @Volatile private var rest: Bitmap? = null
    private var analysis: ImageAnalysis? = null
    /** The crispest table so far, and whether the large photo has been asked for. */
    private var crispest = 0.0
    private var asked = false
    @Volatile private var busy = false
    @Volatile private var ended = false

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) open() else advice.text = tr("Sin permiso de cámara no puedo leer la etiqueta")
    }

    override fun onCreate(state: Bundle?) {
        Engine.reading = true
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(screen())
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open()
        else ask.launch(Manifest.permission.CAMERA)
    }

    private fun screen(): View {
        val d = resources.displayMetrics.density
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        // The whole frame is shown: what the user sees is what is read.
        view = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
        root.addView(view, MATCH_PARENT, MATCH_PARENT)
        outline = Outline(this)
        root.addView(outline, MATCH_PARENT, MATCH_PARENT)
        fun text(size: Float) = TextView(this).apply {
            textSize = size
            setTextColor(Color.WHITE)
            setBackgroundColor(0xB0000000.toInt())
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        }
        advice = text(20f).apply { text = tr("Preparando…"); gravity = Gravity.CENTER }
        root.addView(advice, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP).apply { topMargin = (44 * d).toInt() })
        val low = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        values = text(15f)
        low.addView(values, MATCH_PARENT, WRAP_CONTENT)
        val buttons = LinearLayout(this)
        fun button(s: String, go: (Button) -> Unit) = buttons.addView(Button(this).apply { text = s; setOnClickListener { go(this) } }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        button(tr("Luz")) { camera?.let { c -> c.cameraControl.enableTorch(c.cameraInfo.torchState.value != 1) } }
        var zoom = 1
        button("Zoom ${ZOOMS[zoom]}x") { b ->
            zoom = (zoom + 1) % ZOOMS.size
            b.text = "Zoom ${ZOOMS[zoom]}x"
            setZoom(ZOOMS[zoom])
        }
        button(tr("Terminar")) { finishWith(live.result()) }
        low.addView(buttons, MATCH_PARENT, WRAP_CONTENT)
        root.addView(low, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply { bottomMargin = (28 * d).toInt() })
        view.setOnTouchListener { v, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(e.x, e.y)).build())
                v.performClick()
            }
            true
        }
        return root
    }

    private fun setZoom(z: Float) {
        val c = camera ?: return
        val s = c.cameraInfo.zoomState.value
        c.cameraControl.setZoomRatio(z.coerceIn(s?.minZoomRatio ?: 1f, s?.maxZoomRatio ?: 1f))
        live.note("zoom $z")
    }

    private fun open() {
        // Loads the models while the user aims.
        careful.execute { scanner.paddle }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val shape = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            val preview = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build()).build()
                .apply { surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape)
                    .setResolutionStrategy(ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(frames) { image ->
                try { image.use { if (!ended) frame(it) } } catch (e: Throwable) { live.note(tr("FALLO {0}", e)) }
            }
            // Another app may have the camera, or it may fail: the user is told instead of the app closing.
            val provider = try { future.get() } catch (e: Throwable) { live.note(tr("FALLO camara {0}", e)); advice.text = tr("No se puede abrir la cámara"); return@addListener }
            if (ended || isDestroyed) return@addListener
            this.provider = provider
            provider.unbindAll()
            camera = try { provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) } catch (e: Throwable) { live.note(tr("FALLO camara {0}", e)); advice.text = tr("No se puede abrir la cámara"); return@addListener }
            this.analysis = analysis
            setZoom(ZOOMS[1])
        }, ContextCompat.getMainExecutor(this))
    }

    private fun frame(image: ImageProxy) {
        val raw = image.toBitmap()
        val turn = image.imageInfo.rotationDegrees
        val b = if (turn == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
        val look = live.look(b)
        val r = look.region
        if (r == null && look.advice == Live.Advice.SEARCH) rest = b
        val crisp by lazy { Live.crisp(b, r) }
        if (if (r != null) look.advice != Live.Advice.CLOSER else look.advice == Live.Advice.SEARCH) {
            // With a table always before without one; then the crispest.
            val s = Shot(b, look, crisp + if (r != null) 10 else 0)
            synchronized(this) { if (next.let { it == null || s.worth >= it.worth }) next = s }
            study()
        }
        val corners = r?.let { Live.corners(it, 1.5) }
        if (r != null && wants(look, crisp)) runOnUiThread { photograph() }
        runOnUiThread {
            if (ended) return@runOnUiThread
            advice.text = look.advice.text
            outline.show(corners, b.width, b.height, look.advice != Live.Advice.CLOSER && look.advice != Live.Advice.CUT)
        }
        if (live.elapsed > LIMIT_MS) live.result().let { if (it.values.size >= 4) runOnUiThread { finishWith(it) } }
    }

    /** Small print that the video does not settle: worth stopping it a second for a photo with all the points of the camera. */
    private fun wants(look: Live.Look, crisp: Double): Boolean {
        val letter = look.region?.letter ?: return false
        val ms = live.elapsed
        crispest = maxOf(crispest, crisp)
        if (asked || ms > 18000 || look.advice == Live.Advice.NUMBERS || look.advice == Live.Advice.CUT) return false
        if (letter >= SMALL_PRINT || ms < (if (look.advice == Live.Advice.CLOSER) 3500 else 6000)) return false
        return (crisp >= 0.85 * crispest || ms > 10000).also { if (it) asked = true }
    }

    /** The camera cannot always give video and large photos at once: the video stops, and comes back whatever happens. */
    private fun photograph() {
        val p = provider ?: return
        val a = analysis ?: return
        if (ended) return
        live.note(tr("pide foto grande"))
        val shot = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY).build()).build()
        val light = camera?.cameraInfo?.torchState?.value == 1
        val zoom = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
        var back = false
        fun resume() {
            if (back || ended || isDestroyed) return
            back = true
            try {
                p.unbind(shot)
                camera = p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, a)
                camera?.cameraControl?.setZoomRatio(zoom)
                if (light) camera?.cameraControl?.enableTorch(true)
            } catch (e: Throwable) { live.note(tr("FALLO al volver {0}", e)) }
        }
        try {
            p.unbind(a)
            camera = p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, shot)
            // The zoom and the light are put back first: the photo waits for both, then a moment for the focus.
            val ready = listOfNotNull(camera?.cameraControl?.setZoomRatio(zoom), if (light) camera?.cameraControl?.enableTorch(true) else null)
            advice.text = tr("Letra pequeña: hago una foto, no te muevas")
            fun take() { if (!back && !ended && !isDestroyed) try { shot.takePicture(frames, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val b = try { image.use { i -> i.toBitmap().let { r -> val t = i.imageInfo.rotationDegrees; if (t == 0) r else Bitmap.createBitmap(r, 0, 0, r.width, r.height, Matrix().apply { postRotate(t.toFloat()) }, true).also { r.recycle() } } } } catch (e: Throwable) { live.note(tr("FALLO foto {0}", e)); null }
                    runOnUiThread { resume() }
                    if (b != null) runCatching { careful.execute {
                        try { if (!ended && live.still(b)) keep(b) } catch (e: Throwable) { live.note(tr("FALLO foto {0}", e)) }
                        decide()
                    } }
                }
                override fun onError(e: ImageCaptureException) { live.note(tr("FALLO foto {0}", e)); runOnUiThread { resume() } }
            }) } catch (e: Throwable) { live.note(tr("FALLO foto {0}", e)); resume() } }
            var left = ready.size
            if (left == 0) view.postDelayed({ take() }, 250)
            else for (f in ready) f.addListener({ if (--left == 0) view.postDelayed({ take() }, 250) }, androidx.core.content.ContextCompat.getMainExecutor(this))
            // Some phones never answer.
            view.postDelayed({ resume() }, 4500)
        } catch (e: Throwable) {
            live.note(tr("FALLO foto {0}", e))
            resume()
        }
    }

    private class Shot(val b: Bitmap, val look: Live.Look, val worth: Double)
    /** The best frame seen while the careful engine was busy with another. */
    private var next: Shot? = null

    private fun study() {
        val s = synchronized(this) { if (busy || ended) return; val s = next ?: return; next = null; busy = true; s }
        careful.execute {
            try {
                val r = s.look.region
                live.note(tr("estudia, nitidez {0}", "%.2f".format(s.worth % 10)))
                if (!ended && (if (r != null) live.study(scanner.picture(s.b), s.look) else live.search(scanner.picture(s.b), s.look.text))) keep(s.b)
            } catch (e: Throwable) {
                live.note(tr("FALLO {0}", e))
            } finally {
                busy = false
            }
            decide()
            // The screen may close at any moment, and with it the thread.
            if (!ended) runCatching { study() }
        }
    }

    /** A few pictures of the scan are kept for its log. */
    private fun keep(b: Bitmap) = synchronized(kept) { if (kept.size < 4) kept += 0.0 to b else kept[3] = 0.0 to b }

    private fun decide() {
        if (ended) return
        val r = live.result()
        live.note("= ${Live.line(r)}")
        runOnUiThread {
            if (!ended) values.text = SHORT.entries.joinToString("   ") { (n, s) -> "$s ${r.values[n]?.let { "${number(it)}${if (n in r.doubtful) "?" else ""}" } ?: "…"}" }
        }
        if (live.over(r)) runOnUiThread { finishWith(r) }
    }

    private fun finishWith(r: LabelResult) {
        if (ended) return
        ended = true
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        provider?.unbindAll()
        advice.text = tr("Guardando…")
        val ms = live.elapsed
        if (frames.isShutdown) return
        frames.execute {
            val pictures = synchronized(kept) { kept.map { it.second } }.let { l -> rest?.let { if (l.size < 4) l + it else l } ?: l }
            val words = live.everything()
            Scan.last = Scan(r, pictures)
            runOnUiThread {
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    override fun onDestroy() {
        Engine.reading = false
        ended = true
        provider?.unbindAll()
        super.onDestroy()
        frames.shutdown()
        careful.shutdown()
    }

    /** Draws the table it has found over the preview. */
    private class Outline(c: Context) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * resources.displayMetrics.density }
        private var corners: List<DoubleArray>? = null
        private var w = 1
        private var h = 1

        fun show(c: List<DoubleArray>?, w: Int, h: Int, good: Boolean) {
            corners = c
            this.w = w
            this.h = h
            paint.color = if (good) Color.rgb(76, 217, 100) else Color.rgb(255, 170, 0)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val c = corners ?: return
            val k = min(width / w.toFloat(), height / h.toFloat())
            val dx = (width - w * k) / 2
            val dy = (height - h * k) / 2
            val p = Path()
            c.forEachIndexed { i, q ->
                val x = q[0].toFloat() * k + dx
                val y = q[1].toFloat() * k + dy
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            canvas.drawPath(p, paint)
        }
    }

    companion object {
        /** Letters of the video smaller than this, in pixels, gain with the large photo. */
        const val SMALL_PRINT = 20.0
        private const val LIMIT_MS = 25000
        private val ZOOMS = listOf(1f, 1.5f, 2f, 3f)
        private val SHORT get() = linkedMapOf(Nutrient.KCAL to "kcal", Nutrient.FAT to tr("Gra"), Nutrient.SAT to "Sat", Nutrient.CARB to tr("Hid"),
            Nutrient.SUGAR to tr("Azú"), Nutrient.FIBER to "Fib", Nutrient.PROTEIN to "Pro", Nutrient.SALT to tr("Sal"))

        fun number(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString().replace('.', ',')
    }
}