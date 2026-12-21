package com.nutrigym.training

/**
 * Makes a programme to measure, with rules taken from reviews of studies (see [SOURCES]):
 * how many sets a week each muscle gets and that it is trained at least twice matter; how the days are split does not.
 */
object Planner {
    enum class Goal(private val es0: String, private val text0: String) {
        MUSCLE("Ganar músculo y peso", "Comiendo un poco más de lo que gastas"),
        RECOMP("Ganar músculo y perder grasa", "El peso casi no cambia, la cintura sí. Va mejor si empiezas, vuelves o tienes grasa que perder"),
        LOSE("Perder grasa sin perder músculo", "Comiendo menos, con pesas y mucha proteína"),
        STRENGTH("Ganar fuerza", "Pocas repeticiones con mucho peso en los básicos"),
        FITNESS("Estar en forma", "Fuerza y cardio para la salud, sin agobios"); val es get() = tr(es0); val text get() = tr(text0)
    }
    enum class Level(private val es0: String, private val text0: String) { NEW("Principiante", "Menos de 6 meses seguidos"), MID("Intermedio", "De 6 meses a 2 o 3 años"), HIGH("Avanzado", "Más de 2 o 3 años"); val es get() = tr(es0); val text get() = tr(text0) }
    enum class Split(private val es0: String, private val text0: String) {
        AUTO("La que mejor encaje", "La elige la app según tus días"),
        FULL("Cuerpo entero", "Todo el cuerpo cada día. Si faltas un día, no dejas nada sin entrenar"),
        UPPER_LOWER("Torso y pierna", "Un día la parte de arriba, otro la de abajo"),
        PPL("Empuje, tirón y pierna", "Pecho, hombro y tríceps; espalda y bíceps; pierna"),
        PARTS("Por partes", "Uno o dos músculos al día, con muchas series cada uno"); val es get() = tr(es0); val text get() = tr(text0)
    }
    class Ask(val goal: Goal, val level: Level, val days: Int, val minutes: Int, val gear: Set<Gear>, val focus: Set<Muscle> = emptySet(), val split: Split = Split.AUTO, val cardio: Boolean = false, val age: Int? = null, val abs: Boolean = true, val warm: Boolean = true)

    /** A place in a day: a movement, or the muscle of an isolation exercise. */
    private class Slot(val pattern: Pattern, val muscle: Muscle? = null)
    private fun s(p: Pattern) = Slot(p)
    private fun iso(m: Muscle) = Slot(Pattern.ISOLATION, m)

    private val HP = Pattern.HORIZONTAL_PUSH; private val VP = Pattern.VERTICAL_PUSH; private val HL = Pattern.HORIZONTAL_PULL; private val VL = Pattern.VERTICAL_PULL
    private val FULL_A = listOf(s(Pattern.SQUAT), s(HP), s(HL), iso(Muscle.HAMS), iso(Muscle.SHOULDERS), s(Pattern.CORE), iso(Muscle.BICEPS), iso(Muscle.TRICEPS))
    private val FULL_B = listOf(s(Pattern.HINGE), s(VP), s(VL), s(Pattern.LUNGE), iso(Muscle.CHEST), s(Pattern.CORE), iso(Muscle.CALVES), iso(Muscle.BICEPS))
    private val FULL_C = listOf(s(Pattern.SQUAT), s(HP), s(VL), s(Pattern.HINGE), iso(Muscle.SHOULDERS), iso(Muscle.TRICEPS), iso(Muscle.BICEPS), s(Pattern.CORE))
    private val UPPER_A = listOf(s(HP), s(HL), s(VP), s(VL), iso(Muscle.SHOULDERS), iso(Muscle.BICEPS), iso(Muscle.TRICEPS), iso(Muscle.CHEST))
    private val UPPER_B = listOf(s(VL), s(HP), s(HL), s(VP), iso(Muscle.CHEST), iso(Muscle.TRICEPS), iso(Muscle.BICEPS), iso(Muscle.SHOULDERS))
    private val LOWER_A = listOf(s(Pattern.SQUAT), s(Pattern.HINGE), s(Pattern.LUNGE), iso(Muscle.HAMS), iso(Muscle.CALVES), s(Pattern.CORE), iso(Muscle.QUADS))
    private val LOWER_B = listOf(s(Pattern.HINGE), s(Pattern.SQUAT), iso(Muscle.QUADS), iso(Muscle.HAMS), iso(Muscle.GLUTES), iso(Muscle.CALVES), s(Pattern.CORE))
    private val PUSH = listOf(s(HP), s(VP), s(HP), iso(Muscle.SHOULDERS), iso(Muscle.TRICEPS), iso(Muscle.CHEST), iso(Muscle.TRICEPS))
    private val PULL = listOf(s(VL), s(HL), s(VL), iso(Muscle.SHOULDERS), iso(Muscle.BICEPS), iso(Muscle.TRAPS), iso(Muscle.BICEPS))
    private val CHEST_TRI = listOf(s(HP), s(HP), iso(Muscle.CHEST), iso(Muscle.TRICEPS), iso(Muscle.TRICEPS), iso(Muscle.CHEST))
    private val BACK_BI = listOf(s(VL), s(HL), s(HL), iso(Muscle.BICEPS), iso(Muscle.BICEPS), s(VL), iso(Muscle.TRAPS))
    private val CHEST = listOf(s(HP), s(HP), iso(Muscle.CHEST), s(HP), iso(Muscle.CHEST), s(Pattern.CORE))
    private val BACK = listOf(s(VL), s(HL), s(HL), s(VL), iso(Muscle.TRAPS), s(Pattern.CORE))
    private val SHOULDERS = listOf(s(VP), iso(Muscle.SHOULDERS), iso(Muscle.SHOULDERS), s(VP), iso(Muscle.TRAPS), s(Pattern.CORE))
    private val ARMS = listOf(iso(Muscle.BICEPS), iso(Muscle.TRICEPS), iso(Muscle.BICEPS), iso(Muscle.TRICEPS), iso(Muscle.BICEPS), iso(Muscle.TRICEPS))
    private val LEGS_SH = listOf(s(Pattern.SQUAT), s(VP), s(Pattern.HINGE), iso(Muscle.SHOULDERS), iso(Muscle.QUADS), iso(Muscle.HAMS), iso(Muscle.CALVES))
    private val SH_ARMS = listOf(s(VP), iso(Muscle.SHOULDERS), iso(Muscle.BICEPS), iso(Muscle.TRICEPS), iso(Muscle.SHOULDERS), iso(Muscle.BICEPS), iso(Muscle.TRICEPS))

    /** What [Split.AUTO] means for these days: each muscle twice a week or more, and sessions that are not endless. */
    fun best(days: Int) = when { days <= 3 -> Split.FULL; days == 4 -> Split.UPPER_LOWER; else -> Split.PPL }
    /** The splits that make sense with these days. */
    fun possible(days: Int) = listOf(Split.AUTO, Split.FULL) + (if (days >= 2) listOf(Split.UPPER_LOWER) else emptyList()) + if (days >= 3) listOf(Split.PPL, Split.PARTS) else emptyList()

    private fun days(split: Split, n: Int): List<Pair<String, List<Slot>>> {
        val ua = tr("Torso A") to UPPER_A; val ub = tr("Torso B") to UPPER_B; val la = tr("Pierna A") to LOWER_A; val lb = tr("Pierna B") to LOWER_B
        return when (if (split !in possible(n)) best(n) else if (split == Split.AUTO) best(n) else split) {
            Split.UPPER_LOWER -> when (n) { 2 -> listOf(tr("Torso") to UPPER_A, tr("Pierna") to LOWER_A); 3 -> listOf(tr("Torso") to UPPER_A, tr("Pierna") to LOWER_A, tr("Cuerpo entero") to FULL_C); 4 -> listOf(ua, la, ub, lb); 5 -> listOf(ua, la, ub, lb, tr("Cuerpo entero") to FULL_C); else -> listOf(ua, la, ub, lb, tr("Torso C") to UPPER_A, tr("Pierna C") to LOWER_A) }
            Split.PPL -> when (n) { 3 -> listOf(tr("Empuje") to PUSH, tr("Tirón") to PULL, tr("Pierna") to LOWER_A); 4 -> listOf(tr("Empuje") to PUSH, tr("Tirón") to PULL, tr("Pierna") to LOWER_A, tr("Cuerpo entero") to FULL_C); 5 -> listOf(tr("Empuje") to PUSH, tr("Tirón") to PULL, tr("Pierna A") to LOWER_A, tr("Torso") to UPPER_B, tr("Pierna B") to LOWER_B)
                else -> listOf(tr("Empuje A") to PUSH, tr("Tirón A") to PULL, tr("Pierna A") to LOWER_A, tr("Empuje B") to PUSH, tr("Tirón B") to PULL, tr("Pierna B") to LOWER_B) }
            Split.PARTS -> when (n) { 3 -> listOf(tr("Pecho y tríceps") to CHEST_TRI, tr("Espalda y bíceps") to BACK_BI, tr("Pierna y hombro") to LEGS_SH); 4 -> listOf(tr("Pecho y tríceps") to CHEST_TRI, tr("Espalda y bíceps") to BACK_BI, tr("Pierna") to LOWER_A, tr("Hombro y brazos") to SH_ARMS)
                5 -> listOf(tr("Pecho") to CHEST, tr("Espalda") to BACK, tr("Pierna") to LOWER_A, tr("Hombro") to SHOULDERS, tr("Brazos") to ARMS); else -> listOf(tr("Pecho") to CHEST, tr("Espalda") to BACK, tr("Pierna A") to LOWER_A, tr("Hombro") to SHOULDERS, tr("Brazos") to ARMS, tr("Pierna B") to LOWER_B) }
            else -> if (n == 1) listOf(tr("Cuerpo entero") to FULL_A) else List(n) { tr("Cuerpo entero {0}", 'A' + it) to listOf(FULL_A, FULL_B, FULL_C)[it % 3] }
        }
    }

    /** The muscles whose sets are counted. The back is one: its exercises share the work. */
    val COUNTED = listOf(Muscle.CHEST, Muscle.LATS, Muscle.SHOULDERS, Muscle.QUADS, Muscle.HAMS, Muscle.GLUTES, Muscle.BICEPS, Muscle.TRICEPS, Muscle.CALVES)

    /** Sets a week that are looked for. Ten is the figure of the reviews; who begins grows with less and who has years needs more. */
    fun target(m: Muscle, goal: Goal, level: Level, focus: Set<Muscle>): Int {
        val base = when (level) { Level.NEW -> 8; Level.MID -> 12; Level.HIGH -> 16 } * when (goal) { Goal.STRENGTH -> .75; Goal.FITNESS -> .65; else -> 1.0 }
        val small = if (m == Muscle.CALVES || m == Muscle.BICEPS || m == Muscle.TRICEPS) .75 else 1.0
        return Math.round(base * small).toInt() + if (m in focus) 4 else 0
    }

    private fun worked(e: Exercise, m: Muscle): Double {
        fun same(x: Muscle) = x == m || m == Muscle.LATS && x == Muscle.UPPER_BACK
        return if (same(e.main)) 1.0 else if (e.also.any(::same)) .5 else 0.0
    }
    /** Sets a week of each muscle, half for the ones that help, and how many days it is trained. */
    fun count(plan: List<Routine>, all: Map<String, Exercise>): Map<Muscle, Pair<Double, Int>> = COUNTED.associateWith { m ->
        val byDay = plan.map { r -> r.items.sumOf { i -> (all[i.exercise]?.let { worked(it, m) } ?: 0.0) * i.sets.size } }
        byDay.sum() to byDay.count { it > 0 }
    }

    private val CARDIO = listOf("bike-static", "treadmill", "elliptical", "walk", "jumping-jack")

    fun make(ask: Ask, all: List<Exercise>): List<Routine> {
        val gear = ask.gear + Gear.NONE
        val most = if (ask.level == Level.NEW) 1 else 2
        val pool = all.filter { it.gear in gear && !it.custom && (it.kind.reps || it.kind == Kind.TIME) && it.pattern != Pattern.CARDIO }
        val byId = all.associateBy { it.id }
        val used = HashMap<String, Int>()
        val old = (ask.age ?: 0) >= 65
        // The cardio has its time kept; in a short session, the weights come first.
        val cardio = if (!ask.cardio || ask.minutes < 45) 0 else if (ask.minutes >= 75) 20 else 10
        val minutes = ask.minutes - cardio
        fun pick(slot: Slot, today: Set<String>): Exercise? {
            val fit = pool.filter { e -> e.id !in today && e.pattern == slot.pattern && (slot.muscle == null || e.main == slot.muscle) }
                // Without equipment, a floor exercise of the same muscle is better than nothing.
                .ifEmpty { if (slot.muscle == null) emptyList() else pool.filter { it.id !in today && it.main == slot.muscle } }
            return fit.minByOrNull { e ->
                val load = if (e.gear == Gear.NONE && gear.size > 2 && e.kind == Kind.REPS && e.pattern != Pattern.CORE) 3 else 0
                val easy = if ((ask.level == Level.NEW || old) && e.gear in setOf(Gear.MACHINE, Gear.CABLE, Gear.DUMBBELL)) -1 else 0
                val heavy = if (ask.goal == Goal.STRENGTH && !old && e.gear == Gear.BARBELL && slot.pattern != Pattern.ISOLATION) -2 else 0
                val hard = if (e.tier > most) 4 * (e.tier - most) else 0
                val assisted = if (e.kind == Kind.ASSISTED || e.kind == Kind.WEIGHTED && ask.level == Level.NEW) 3 else 0
                (used[e.id] ?: 0) * 5 + e.tier * 2 + load + easy + heavy + hard + assisted
            }
        }
        val rest = when (ask.goal) { Goal.STRENGTH -> 180; Goal.FITNESS -> 90; else -> 120 }
        val plan = days(ask.split, ask.days.coerceIn(1, 6)).mapIndexed { d, (title, slots) ->
            val today = LinkedHashSet<String>()
            val items = ArrayList<Item>()
            // The muscles asked for go right after the big lifts.
            val extra = ask.focus.filter { m -> slots.any { touches(it, m) } || ask.days <= 3 }.map { iso(it) }
            for (slot in slots.take(3) + extra + slots.drop(3)) {
                if (slot.pattern == Pattern.CORE || slot.muscle == Muscle.ABS) continue
                val e = pick(slot, today) ?: continue
                val big = slot.pattern !in setOf(Pattern.ISOLATION, Pattern.CORE)
                val sets = when { ask.level == Level.NEW -> if (big) 3 else 2; ask.level == Level.MID -> 3; else -> if (big) 4 else 3 }
                val (lo, hi) = when (ask.goal) {
                    Goal.STRENGTH -> if (big && items.size < 3) (if (old || ask.level == Level.NEW) 5 to 8 else 3 to 6) else if (big) 6 to 8 else 8 to 12
                    Goal.FITNESS -> if (big) 8 to 12 else 10 to 15
                    else -> if (big) (if (items.size < 2 && !old) 6 to 10 else 8 to 12) else 10 to 15
                }
                val set = if (e.kind == Kind.TIME) WorkSet(seconds = 40) else WorkSet(reps = lo, repsMax = hi)
                val item = Item(e.id, List(sets) { set.copy(key = it + 1) }, rest = if (big) rest else minOf(rest, 90), progress = e.kind.kg, warm = ask.warm && big && e.kind.kg && items.size < 2, key = items.size + 1)
                if (items.size >= 3 && estimate(items + item, rest) > minutes) continue
                if (items.size == if (ask.abs) 7 else 8) break
                items += item
                today += e.id
                used.merge(e.id, 1, Int::plus)
            }
            // The abs at the end of each day, when they fit in the time of the session.
            if (ask.abs) pick(s(Pattern.CORE), today)?.let { e ->
                val set = if (e.kind == Kind.TIME) WorkSet(seconds = 40) else WorkSet(reps = 10, repsMax = 15)
                val abs = Item(e.id, List(if (ask.level == Level.NEW) 2 else 3) { set.copy(key = it + 1) }, rest = 60, key = items.size + 1)
                if (estimate(items + abs, rest) <= ask.minutes - cardio) { items += abs; used.merge(e.id, 1, Int::plus) }
            }
            Routine("plan-${d + 1}", title, items, order = d)
        }.toMutableList()
        // With the time that is left, one more set where the week falls shortest.
        val closed = HashSet<Muscle>()
        val ceiling = if (ask.level == Level.NEW) 4 else 5
        while (true) {
            val now = count(plan, byId)
            val m = COUNTED.filter { it !in closed }.minByOrNull { now.getValue(it).first / target(it, ask.goal, ask.level, ask.focus) } ?: break
            if (now.getValue(m).first >= target(m, ask.goal, ask.level, ask.focus)) break
            val spot = plan.indices.flatMap { d -> plan[d].items.indices.map { d to it } }
                .filter { (d, i) -> val x = plan[d].items[i]; worked(byId.getValue(x.exercise), m) == 1.0 && x.sets.size < ceiling && estimate(plan[d].items, rest) + 3 <= minutes }
                .minByOrNull { (d, i) -> plan[d].items[i].sets.size * 100 + estimate(plan[d].items, rest) }
            if (spot == null) { closed += m; continue }
            val (d, i) = spot
            plan[d] = plan[d].copy(items = plan[d].items.mapIndexed { n, x -> if (n == i) x.copy(sets = x.sets + x.sets.last().copy(key = x.sets.size + 1)) else x })
        }
        if (cardio == 0) return plan
        val e = CARDIO.firstNotNullOfOrNull { id -> byId[id]?.takeIf { it.gear in gear } } ?: return plan
        return plan.map { r -> r.copy(items = r.items + Item(e.id, listOf(WorkSet(seconds = cardio * 60, key = 1)), tr("A un ritmo en el que puedas hablar"), rest = 0, key = 50)) }
    }

    private fun touches(s: Slot, m: Muscle) = s.muscle == m || when (s.pattern) {
        Pattern.HORIZONTAL_PUSH, Pattern.VERTICAL_PUSH -> m in setOf(Muscle.CHEST, Muscle.SHOULDERS, Muscle.TRICEPS)
        Pattern.HORIZONTAL_PULL, Pattern.VERTICAL_PULL -> m in setOf(Muscle.LATS, Muscle.UPPER_BACK, Muscle.BICEPS, Muscle.TRAPS, Muscle.FOREARMS)
        Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE -> m.upper == false
        else -> false
    }

    /** Why the plan is like this, in plain words. */
    fun why(ask: Ask, plan: List<Routine>, all: Map<String, Exercise>): List<String> = buildList {
        val real = if (ask.split == Split.AUTO || ask.split !in possible(ask.days)) best(ask.days) else ask.split
        val week = count(plan, all)
        val once = week.filter { it.value.first > 0 && it.value.second == 1 }.keys
        val low = week.filter { (m, v) -> m != Muscle.CALVES && v.first < target(m, ask.goal, ask.level, ask.focus) * .7 }.keys
        add(when {
            ask.days == 1 -> tr("Con un día solo cabe el cuerpo entero. Con dos días ya avanzarías bastante más.")
            ask.split == Split.AUTO -> tr("Reparto: {0}. Con {1} días es la forma más cómoda de que cada músculo trabaje al menos dos veces por semana. No es mejor por sí misma: a igualdad de series, los estudios ven casi lo mismo con un reparto que con otro.", real.es.lowercase(), ask.days)
            else -> tr("Reparto: {0}, como has elegido. A igualdad de series por semana, los estudios ven resultados casi iguales con un reparto que con otro, así que manda el que más te guste.", real.es.lowercase())
        })
        if (once.isNotEmpty() && ask.days > 1) add(tr("Solo una vez por semana: {0}. Funciona, aunque se suele recomendar repetir cada músculo dos veces.", once.joinToString { it.es.lowercase() }))
        add(tr("Series por músculo: lo que se busca son unas {0} por semana para {1}, dentro del tiempo que tienes.", target(Muscle.CHEST, ask.goal, ask.level, emptySet()), ask.level.es.lowercase()))
        if (low.isNotEmpty()) add(tr("Se quedan cortos por tiempo, días o equipo: {0}. Un día más o sesiones más largas lo arreglan.", low.joinToString { it.es.lowercase() }))
        add(when (ask.goal) {
            Goal.STRENGTH -> tr("Para la fuerza cuentan sobre todo el peso alto y practicar los básicos: pocas repeticiones y descansos de 3 minutos.")
            Goal.FITNESS -> tr("Repeticiones medias y descansos de minuto y medio. Para la salud, lo que más cuenta es no dejarlo.")
            else -> tr("De 6 a 15 repeticiones y unos 2 minutos de descanso en los ejercicios grandes. Acaba cada serie con 1 a 3 repeticiones de margen: llegar al fallo siempre no aporta casi nada.")
        })
        if (ask.goal == Goal.LOSE || ask.goal == Goal.RECOMP) add(tr("El entreno es casi el mismo que para ganar músculo: la grasa se pierde con la comida, y las pesas hacen que no se vaya el músculo con ella."))
        if (ask.cardio) add(tr("El cardio suma salud y gasto. La OMS aconseja al menos 150 minutos a la semana de actividad moderada: caminar también cuenta."))
        if ((ask.age ?: 0) >= 65) add(tr("Desde los 65 años conviene trabajar también el equilibrio tres días por semana: sostente a una pierna junto a una pared o camina en línea recta."))
        if ((ask.age ?: 99) < 18) add(tr("Siendo menor de edad, aprende la técnica con alguien que sepa antes de subir pesos."))
    }

    val SOURCES get() = listOf(
        tr("Reparto de los días") to tr("Ramos-Campo y otros, 2024, J Strength Cond Res: entrenar por partes o el cuerpo entero da lo mismo en fuerza y músculo si las series semanales son iguales."),
        tr("Series, frecuencia y peso") to tr("Colegio Americano de Medicina del Deporte (ACSM), 2026: unas 10 series por músculo y semana para crecer, cargas altas para la fuerza y cada músculo al menos dos días."),
        tr("Descansos") to tr("Singer y otros, 2024, Front Sports Act Living: pequeña ventaja de descansar más de 60 segundos y nada claro a partir de 90."),
        tr("Proteína") to tr("Morton y otros, 2018, Br J Sports Med: 49 estudios; por encima de 1,6 g por kilo al día no se vio más ganancia de músculo."),
        tr("Comer de menos") to tr("Murphy y Koehler, 2022, Scand J Med Sci Sports: con déficits de unas 500 kcal dejó de ganarse músculo, aunque sí fuerza. Es una cifra discutida."),
        tr("Comer de más") to tr("Helms y otros, 2023, Sports Med Open: con más superávit se gana sobre todo más grasa. Estudio pequeño, con 17 personas."),
        tr("Ganar músculo y perder grasa a la vez") to tr("Barakat y otros, 2020, Strength Cond J: es posible también en gente entrenada."),
        tr("Ritmo al perder peso") to tr("Helms y otros, 2014, J Int Soc Sports Nutr: entre el 0,5 y el 1 % del peso por semana para conservar músculo."),
        tr("Calorías que gastas") to tr("Fórmula de Mifflin-St Jeor. En reposo acierta con un margen del 10 % en 7 u 8 de cada 10 personas: es un punto de partida."),
        tr("Cintura") to tr("NICE (Reino Unido): procura que tu cintura mida menos de la mitad de tu altura."),
        tr("Actividad física") to tr("Organización Mundial de la Salud, 2020."),
    )
}
