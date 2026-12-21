package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.nutrigym.training.Gear

/** Own icons, all with the same line. Each one is made the first time it is used. */
object I {
    private fun line(vararg d: String, fill: String? = null) = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).apply {
            for (x in d) addPath(addPathNodes(x), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            if (fill != null) addPath(addPathNodes(fill), fill = SolidColor(Color.Black))
        }.build()
    }
    private fun dot(x: Number, y: Number, r: Number) = "M${x.toFloat() - r.toFloat()},$y a$r,$r 0 1,0 ${2 * r.toFloat()},0 a$r,$r 0 1,0 -${2 * r.toFloat()},0z"

    val back by line("M15,5 L8,12 L15,19")
    val next by line("M9,5 L16,12 L9,19")
    val down by line("M5,9 L12,16 L19,9")
    val up by line("M5,15 L12,8 L19,15")
    val close by line("M6,6 L18,18 M18,6 L6,18")
    val add by line("M12,5 V19 M5,12 H19")
    val minus by line("M5,12 H19")
    val check by line("M5,12.5 L10,17.5 L19.5,7")
    val more by line(fill = dot(12, 5, 1.7) + dot(12, 12, 1.7) + dot(12, 19, 1.7))
    val search by line(dot(10.5, 10.5, 6), "M15,15 L20,20")
    val home by line("M4,11 L12,4 L20,11 V19 a1,1 0 0,1 -1,1 H5 a1,1 0 0,1 -1,-1z M9.5,20 V14 H14.5 V20")
    val food by line("M7,3.5 V9 M4.5,3.5 V8 a2.5,2.5 0 0,0 5,0 V3.5 M7,10.5 V20.5 M17,20.5 V3.5 C14.5,5 13.5,8 13.5,12 H17")
    val gym by line("M7,7 V17 M4,9 V15 M17,7 V17 M20,9 V15 M7,12 H17")
    val chart by line("M5,20 V12 M12,20 V5 M19,20 V9")
    val gear by line(dot(15.5, 7.5, 2.6), dot(8.5, 16.5, 2.6), "M4,7.5 H12.9 M18.1,7.5 H20 M4,16.5 H5.9 M11.1,16.5 H20")
    val timer by line(dot(12, 13.5, 7.5), "M12,9.5 V13.5 L14.5,15.5 M9.5,2.8 H14.5")
    val play by line(fill = "M8,5.5 V18.5 a.8,.8 0 0,0 1.2,.7 L20,12.7 a.8,.8 0 0,0 0,-1.4 L9.2,4.8 a.8,.8 0 0,0 -1.2,.7z")
    val pause by line(fill = "M7,5 H10 V19 H7z M14,5 H17 V19 H14z")
    val pen by line("M4,20 L5,16 L16,5 a1.8,1.8 0 0,1 2.6,0 L19,5.4 a1.8,1.8 0 0,1 0,2.6 L8,19z M14,7 L17,10")
    val bin by line("M5,7 H19 M10,7 V4.5 H14 V7 M7,7 L8,20 H16 L17,7 M10.5,11 V16 M13.5,11 V16")
    val copy by line("M9,9 H19 V20 H9z M6,15 H5 V4 H15 V6")
    val into by line("M12,4 V15 M8,11.2 L12,15.2 L16,11.2 M6,12 V19 a1,1 0 0,0 1,1 H17 a1,1 0 0,0 1,-1 V12")
    val share by line("M12,15 V4 M8,7.5 L12,3.8 L16,7.5 M6,12 V19 a1,1 0 0,0 1,1 H17 a1,1 0 0,0 1,-1 V12")
    val folder by line("M3.5,6 a1,1 0 0,1 1,-1 H9 L11,7.5 H19.5 a1,1 0 0,1 1,1 V18 a1,1 0 0,1 -1,1 H4.5 a1,1 0 0,1 -1,-1z")
    val compass by line(dot(12, 12, 8.5), "M15.5,8.5 L13.5,13.5 L8.5,15.5 L10.5,10.5z")
    val wand by line("M5,19 L15,9 M13,7 L17,11 M18,3 V6 M16.5,4.5 H19.5 M6,5 V8 M4.5,6.5 H7.5 M19,14 V17 M17.5,15.5 H20.5")
    val calendar by line("M4,6 H20 V20 H4z M4,10.5 H20 M8.5,3.5 V7.5 M15.5,3.5 V7.5")
    val body by line(dot(12, 5, 2.2), "M7,10 C9,8.6 15,8.6 17,10 M9.5,9.4 L9,15 L10,21 M14.5,9.4 L15,15 L14,21 M7,10 L5.5,15 M17,10 L18.5,15 M12,15 V17")
    val ruler by line("M3.5,15.5 L15.5,3.5 L20.5,8.5 L8.5,20.5z M7.5,11.5 L9.5,13.5 M10.5,8.5 L13,11 M13.5,5.5 L15.5,7.5")
    val trophy by line("M8,4 H16 V10 a4,4 0 0,1 -8,0z M8,6 H4.5 C4.5,9 6,10.5 8,10.5 M16,6 H19.5 C19.5,9 18,10.5 16,10.5 M12,14 V17 M8.5,20 H15.5 M10,17 H14 L15,20 H9z")
    val flame by line("M12,3.5 C13,7 17.5,9 17.5,14 a5.5,5.5 0 0,1 -11,0 C6.5,11.5 8,10 9,8.5 C9.5,10 10.2,10.6 11,10.8 C11.8,8.5 11,6 12,3.5z")
    val swap by line("M4,8.5 H19 M15.5,5 L19,8.5 L15.5,12 M20,15.5 H5 M8.5,12 L5,15.5 L8.5,19")
    val sort by line("M8,5 V19 M4.8,15.8 L8,19 L11.2,15.8 M16,19 V5 M12.8,8.2 L16,5 L19.2,8.2")
    val grip by line("M5,9 H19 M5,15 H19")
    val link by line("M10,14 a4,4 0 0,1 0,-5.6 L12.6,5.8 a4,4 0 0,1 5.6,5.6 L16.8,12.8 M14,10 a4,4 0 0,1 0,5.6 L11.4,18.2 a4,4 0 0,1 -5.6,-5.6 L7.2,11.2")
    val note by line("M5,4 H19 V15 L14,20 H5z M14,20 V15 H19 M8.5,8.5 H15.5 M8.5,12 H13")
    val pin by line("M9,4 H15 L14.3,10 L17,13 H7 L9.7,10z M12,13 V20")
    val info by line(dot(12, 12, 8.5), "M12,11 V16", fill = dot(12, 8, 1.1))
    val plates by line(dot(12, 12, 8.5), dot(12, 12, 2.2), dot(12, 12, 5.4))
    val photo by line("M4,7.5 H8 L9.5,5 H14.5 L16,7.5 H20 V19 H4z", dot(12, 13, 3.4))
    val recipe by line("M4,11 H20 C20,16 17,19.5 12,19.5 C7,19.5 4,16 4,11z M9,3.5 C8,5 10,6 9,8 M13.5,3.5 C12.5,5 14.5,6 13.5,8")
    val label by line("M6,3.5 H18 V20.5 H6z M9,8 H15 M9,11.5 H15 M9,15 H12.5")
    val bulb by line("M9,17 C9,14.5 6.5,13.5 6.5,10 a5.5,5.5 0 0,1 11,0 C17.5,13.5 15,14.5 15,17z M10,20.2 H14")
    val bell by line("M6,17 V11 a6,6 0 0,1 12,0 V17 L19.5,18.5 H4.5z M10.5,21 H13.5")
    val backspace by line("M9,5.5 H20 V18.5 H9 L3.5,12z M12,9.5 L17,14.5 M17,9.5 L12,14.5")
    val undo by line("M8,5 L4,9 L8,13 M4,9 H14.5 a5,5 0 0,1 0,10.5 H9")
    val history by line("M4.5,8 A8.5,8.5 0 1,1 3.5,12 M4.5,3.8 V8 H8.7 M12,7.5 V12 L15,14")
    val scale by line("M4,5 H20 V19 a1,1 0 0,1 -1,1 H5 a1,1 0 0,1 -1,-1z M8,9 a5,5 0 0,1 8,0 M12,12 L14,9")
    val file by line("M6,3.5 H14 L18.5,8 V20.5 H6z M14,3.5 V8 H18.5 M12,11 V17 M9.5,14.5 L12,17 L14.5,14.5")

    val target by line(dot(12, 12, 8.5), dot(12, 12, 4.6), fill = dot(12, 12, 1.5))
    val heart by line("M12,20 C5,15.5 3.5,12 3.5,9 a4.4,4.4 0 0,1 8.5,-1.6 a4.4,4.4 0 0,1 8.5,1.6 C20.5,12 19,15.5 12,20z")
    val pill by line("M5.2,18.8 a4.2,4.2 0 0,1 0,-6 L12.8,5.2 a4.2,4.2 0 0,1 6,6 L11.2,18.8 a4.2,4.2 0 0,1 -6,0z M9,9 L15,15")
    private val tub by line("M6,4 H18 V7.5 H6z M7,7.5 V19 a1.5,1.5 0 0,0 1.5,1.5 H15.5 a1.5,1.5 0 0,0 1.5,-1.5 V7.5 M7,11.5 H17 M7,16.5 H17")
    private val scoop by line("M3.5,9 H14.5 L13.4,15.6 a2,2 0 0,1 -2,1.7 H6.6 a2,2 0 0,1 -2,-1.7z M14.2,11 L20.5,8.5 M5.5,9 C6.5,5.8 11.5,5.8 12.5,9")
    private val shaker by line("M8,3.5 H16 V7 H8z M7,7 H17 L16,19.2 a1.4,1.4 0 0,1 -1.4,1.3 H9.4 a1.4,1.4 0 0,1 -1.4,-1.3z M10,11.5 H12.5 M10.2,15 H12.7")
    private val tablet by line(dot(12, 12, 7.8), "M6.8,14.5 L14.5,6.8")
    private val drop by line("M12,3.5 C15.5,8 18,11 18,14.5 a6,6 0 0,1 -12,0 C6,11 8.5,8 12,3.5z M9,14.8 a3,3 0 0,0 2.6,2.8")
    private val sachet by line("M6.5,4 H17.5 V20 H6.5z M6.5,7.2 H17.5 M6.5,16.8 H17.5 M10,12 H14")
    private val sun by line(dot(12, 12, 3.8), "M12,3 V5 M12,19 V21 M3,12 H5 M19,12 H21 M5.6,5.6 L7,7 M17,17 L18.4,18.4 M5.6,18.4 L7,17 M17,7 L18.4,5.6")
    private val coffee by line("M5,9 H16 V15 a4,4 0 0,1 -4,4 H9 a4,4 0 0,1 -4,-4z M16,10.5 H17.5 a2.4,2.4 0 0,1 0,4.8 H16 M8.5,3.5 V6 M12.5,3.5 V6")
    private val bolt by line("M13,3 L6,13.5 H11.5 L10.5,21 L18,10 H12.3z")
    private val leaf by line("M5,19 C4,10 9,5 19.5,4.5 C20,14 15,19.5 7.5,17 M5,19 C7,14.5 10,11.5 14,9.5")
    private val glass by line("M6.5,4 H17.5 L16,20 H8z M7.4,10 C9.5,8.8 12,11.4 16.8,9.8")
    /** The pictures for the reminders. The names are stored: do not change them. */
    val PILLS get() = listOf(Triple("TUB", tr("Proteína"), { tub }), Triple("SCOOP", tr("Creatina"), { scoop }), Triple("SHAKER", tr("Batido"), { shaker }), Triple("PILL", tr("Cápsula"), { pill }), Triple("TABLET", tr("Pastilla"), { tablet }), Triple("DROP", tr("Omega 3"), { drop }),
        Triple("SACHET", tr("Colágeno"), { sachet }), Triple("SUN", tr("Vitamina"), { sun }), Triple("COFFEE", tr("Cafeína"), { coffee }), Triple("BOLT", tr("Energía"), { bolt }), Triple("LEAF", tr("Planta"), { leaf }), Triple("GLASS", tr("Agua"), { glass }))
    fun pill(name: String) = (PILLS.firstOrNull { it.first == name } ?: PILLS[3]).third()

    private val dumbbell by line("M8.5,12 H15.5 M5.5,8 H8.5 V16 H5.5z M15.5,8 H18.5 V16 H15.5z M3.5,10.5 V13.5 M20.5,10.5 V13.5")
    private val barbell by line("M2.5,12 H21.5 M5.5,7 V17 M8,9 V15 M18.5,7 V17 M16,9 V15")
    private val machine by line("M5,20 V4 H19 V20 M5,8 H19 M12,4 V11 M9,11 H15 V17 H9z M9,14 H15")
    private val cable by line("M6,20 V4 H15 M6,20 H10", dot(15, 6, 2), "M15,8 V14 M12,14 H18 L17,17 H13z")
    private val kettlebell by line("M8.5,10 C6,7 8,4 12,4 C16,4 18,7 15.5,10 M8.5,10 a6,6 0 1,0 7,0 C13.5,8.8 10.5,8.8 8.5,10z")
    private val band by line("M6,5 C2,9 10,12 6,19 M18,5 C22,9 14,12 18,19 M6,5 C10,7.5 14,7.5 18,5 M6,19 C10,16.5 14,16.5 18,19")
    private val suspension by line("M12,3 V7 M12,7 L7,16 M12,7 L17,16 M4.5,16 H9.5 V19.5 H4.5z M14.5,16 H19.5 V19.5 H14.5z")

    fun of(g: Gear) = when (g) {
        Gear.BARBELL -> barbell; Gear.DUMBBELL -> dumbbell; Gear.MACHINE -> machine; Gear.CABLE -> cable; Gear.KETTLEBELL -> kettlebell; Gear.PLATE -> plates
        Gear.BAND -> band; Gear.SUSPENSION -> suspension; Gear.NONE -> body; Gear.OTHER -> gym
    }
}

/** The pictures of the reminders: line drawings made by Antigravity, white on clear, painted with the colour of the app.
 *  The ids are stored: do not change them. The first twelve are the ones of the first version. */
object Reminder {
    val ALL = listOf(
        "TUB" to "jar", "SCOOP" to "scoop", "SHAKER" to "shaker", "PILL" to "capsule", "TABLET" to "tablet", "DROP" to "drop",
        "SACHET" to "vitamins", "SUN" to "sun", "COFFEE" to "coffee", "BOLT" to "bolt", "LEAF" to "leaf", "GLASS" to "glass",
        "BOTTLE" to "bottle", "DUMBBELL" to "dumbbell", "SHOE" to "shoe", "STRETCH" to "stretch", "SCALE" to "scale", "TAPE" to "tape",
        "CAMERA" to "camera", "APPLE" to "apple", "AVOCADO" to "avocado", "PLATE" to "plate", "MOON" to "moon", "HEART" to "heart", "ALARM" to "alarm",
    )
    private val RES = mapOf(
        "jar" to com.nutrigym.R.drawable.rem_jar, "scoop" to com.nutrigym.R.drawable.rem_scoop, "shaker" to com.nutrigym.R.drawable.rem_shaker, "capsule" to com.nutrigym.R.drawable.rem_capsule,
        "tablet" to com.nutrigym.R.drawable.rem_tablet, "drop" to com.nutrigym.R.drawable.rem_drop, "vitamins" to com.nutrigym.R.drawable.rem_vitamins, "sun" to com.nutrigym.R.drawable.rem_sun,
        "coffee" to com.nutrigym.R.drawable.rem_coffee, "bolt" to com.nutrigym.R.drawable.rem_bolt, "leaf" to com.nutrigym.R.drawable.rem_leaf, "glass" to com.nutrigym.R.drawable.rem_glass,
        "bottle" to com.nutrigym.R.drawable.rem_bottle, "dumbbell" to com.nutrigym.R.drawable.rem_dumbbell, "shoe" to com.nutrigym.R.drawable.rem_shoe, "stretch" to com.nutrigym.R.drawable.rem_stretch,
        "scale" to com.nutrigym.R.drawable.rem_scale, "tape" to com.nutrigym.R.drawable.rem_tape, "camera" to com.nutrigym.R.drawable.rem_camera, "apple" to com.nutrigym.R.drawable.rem_apple,
        "avocado" to com.nutrigym.R.drawable.rem_avocado, "plate" to com.nutrigym.R.drawable.rem_plate, "moon" to com.nutrigym.R.drawable.rem_moon, "heart" to com.nutrigym.R.drawable.rem_heart,
        "alarm" to com.nutrigym.R.drawable.rem_alarm,
    )
    /** What each one is called, for who listens to the screen. */
    val NAMES get() = mapOf("TUB" to tr("Proteína"), "SCOOP" to tr("Creatina"), "SHAKER" to tr("Batido"), "PILL" to tr("Cápsula"), "TABLET" to tr("Pastilla"), "DROP" to tr("Omega 3"), "SACHET" to tr("Vitaminas"), "SUN" to tr("Vitamina D"), "COFFEE" to tr("Cafeína"), "BOLT" to tr("Energía"), "LEAF" to tr("Planta"), "GLASS" to tr("Agua"),
        "BOTTLE" to tr("Bebida"), "DUMBBELL" to tr("Entreno"), "SHOE" to tr("Caminar"), "STRETCH" to tr("Estirar"), "SCALE" to tr("Pesarse"), "TAPE" to tr("Medirse"), "CAMERA" to tr("Foto"), "APPLE" to tr("Fruta"), "AVOCADO" to tr("Comida sana"), "PLATE" to tr("Comer"), "MOON" to tr("Dormir"), "HEART" to tr("Salud"), "ALARM" to tr("Aviso"))
    /** The drawable of a stored id; an unknown one gets the capsule. */
    fun res(id: String): Int = RES.getValue(ALL.firstOrNull { it.first == id }?.second ?: "capsule")
}
