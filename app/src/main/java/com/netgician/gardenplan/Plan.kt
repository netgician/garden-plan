package com.netgician.gardenplan

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

/*
 * The plan, read from assets/plan.json (built from the approved garden plan).
 * Parsing is deliberately lenient: unknown fields are ignored and optional
 * fields fall back to sensible defaults, so plan.json can grow without
 * breaking the app.
 */

enum class Anchor { LAST_FROST, FIRST_FROST, FIXED }

data class Endpoint(val md: MonthDay, val anchor: Anchor, val offsetDays: Int?, val relative: String?)

data class CropWindow(val id: String, val type: Char, val label: String, val start: Endpoint, val end: Endpoint)

data class Crop(
    val id: String,
    val name: String,
    val group: String?,
    val rawEaten: Boolean,
    val rawRule: Boolean,
    val where: String,
    val spacing: String,
    val counts: Map<String, Int>,
    val seedCounts: Map<String, Int>,
    val companions: List<String>,
    val howTo: String,
    val windows: List<CropWindow>,
    val perennial: Boolean,
    val flexible: Boolean,
) {
    fun window(id: String): CropWindow? = windows.firstOrNull { it.id == id }
    val isFlower: Boolean get() = id in FLOWERS

    companion object {
        val FLOWERS = setOf("marigold", "nasturtium", "zinnia")
    }
}

data class Planting(
    val crop: String,
    val plant: String?,
    val harvest: List<String>,
    val zone: String?,
    val count: Int?,
    val seedCount: Int?,
    val note: String?,
    val trellis: Boolean,
    val outBy: Endpoint?,
)

data class SeasonPlan(val note: String?, val west: List<Planting>, val east: List<Planting>) {
    fun side(side: String): List<Planting> = if (side == "W") west else east
}

data class TaskWhere(
    val group: String?,
    val season: String?,
    val bed: String?,
    val fallAfter: String?,
    val trellis: Boolean,
)

data class SeedStart(val crop: String, val count: Int)

data class PlanTask(
    val id: String,
    val month: Int,
    val title: String,
    val how: String,
    val start: Endpoint,
    val end: Endpoint,
    val crops: List<String>,
    val seedStarts: List<SeedStart>,
    val where: TaskWhere?,
    val kind: String?,
    val category: String?,
    val fromYear: Int,
    val onlyYear: Int?,
    val intervalYears: Int?,
    val note: String?,
    /** The day the reminder fires (defaults to the window start). */
    val notifyOn: Endpoint?,
    /** Weekdays a repeating task falls on inside its window (e.g. a twice-weekly bug check). */
    val repeatDays: Set<DayOfWeek>,
    /** Runs all window long (picking strawberries, canning): shown without a checkbox, never missed. */
    val ongoing: Boolean = false,
)

data class YearOverride(
    val year: Int,
    val task: String?,
    val target: String?,
    val action: String,
    val title: String?,
    val how: String?,
    val crops: List<String>?,
    val seedStarts: List<SeedStart>?,
    val west: List<Planting>?,
    val east: List<Planting>?,
    val where: TaskWhere?,
)

/** A task with fixed calendar dates (the 2026–27 reset, or anything else one-off). */
data class FixedTask(
    val id: String,
    val title: String,
    val how: String,
    val start: LocalDate,
    val end: LocalDate,
    val category: String?,
    val steps: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

/** A yearly cat-proofing check. */
data class UpkeepTask(
    val id: String,
    val title: String,
    val how: String,
    val start: Endpoint,
    val end: Endpoint,
    val category: String?,
    val fromYear: Int?,
    val notifyOn: Endpoint?,
)

data class Bed(
    val id: String,
    val kind: String,
    val row: String?,
    val side: String?,
    val name: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

data class FirstFallRow(val actsAs: String, val west: List<Planting>, val east: List<Planting>) {
    fun side(side: String): List<Planting> = if (side == "W") west else east
}

data class FirstFall(
    val year: Int,
    val rows: Map<String, FirstFallRow>,
    val rb1: List<Planting>,
    val rb2: List<Planting>,
    val takeover: LocalDate,
)

class Plan(
    val defaultLastFrost: MonthDay,
    val defaultFirstFrost: MonthDay,
    val firstPlanYear: Int,
    val beds: List<Bed>,
    val baseYear: Int,
    val baseRowIndex: Map<String, Int>,
    val groupNames: Map<String, String>,
    val trellisSides: Map<String, List<String>>,
    val crops: Map<String, Crop>,
    val cropOrder: List<String>,
    val bedPlans: Map<String, Map<String, SeasonPlan>>,
    val raisedBedPlans: Map<String, Map<String, List<Planting>>>,
    val tasks: List<PlanTask>,
    val overrides: List<YearOverride>,
    val rawRuleUntil: LocalDate,
    val rawRuleText: String,
    val firstFall: FirstFall?,
    val upkeep: List<UpkeepTask>,
    val reset: List<FixedTask>,
) {
    fun crop(id: String): Crop? = crops[id]
    fun bed(id: String): Bed? = beds.firstOrNull { it.id == id }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parse(text: String): Plan = fromJson(json.parseToJsonElement(text).jsonObject)

        private fun fromJson(root: JsonObject): Plan {
            val meta = root.obj("meta")
            val frost = meta?.obj("frostDefaults")
            val rotation = root.obj("rotation")
            val layout = root.obj("layout")

            val crops = root.arr("crops").mapNotNull { (it as? JsonObject)?.let(::parseCrop) }
            val bedPlans = root.obj("bedPlans")?.mapValues { (_, g) ->
                (g as? JsonObject)?.mapValues { (_, s) -> parseSeasonPlan(s as? JsonObject) } ?: emptyMap()
            } ?: emptyMap()
            val raised = root.obj("raisedBedPlans")?.mapValues { (_, rb) ->
                (rb as? JsonObject)?.filter { it.value is JsonArray }
                    ?.mapValues { (_, list) -> plantings(list) } ?: emptyMap()
            } ?: emptyMap()

            val raw = root.obj("rawRule")
            return Plan(
                defaultLastFrost = md(frost?.str("lastFrost") ?: "04-01"),
                defaultFirstFrost = md(frost?.str("firstFrost") ?: "11-05"),
                firstPlanYear = meta?.int("firstPlanYear") ?: 2028,
                beds = root.arr("beds").mapNotNull { (it as? JsonObject)?.let(::parseBed) },
                baseYear = rotation?.int("baseYear") ?: 2028,
                baseRowIndex = rotation?.obj("baseRowIndex")?.mapValues { (it.value as JsonPrimitive).intOrNull ?: 0 }
                    ?: mapOf("tomato" to 0, "bean" to 1, "sweetPotato" to 2),
                groupNames = rotation?.obj("groups")?.mapValues { (k, v) ->
                    (v as? JsonObject)?.str("name") ?: k
                } ?: emptyMap(),
                trellisSides = layout?.obj("trellis")?.obj("positionsByGroup")?.mapValues { (_, v) ->
                    (v as? JsonArray)?.mapNotNull { it.prim() } ?: emptyList()
                } ?: mapOf("tomato" to listOf("W", "E"), "bean" to listOf("W")),
                crops = crops.associateBy { it.id },
                cropOrder = crops.map { it.id },
                bedPlans = bedPlans,
                raisedBedPlans = raised,
                tasks = root.arr("tasks").mapNotNull { (it as? JsonObject)?.let(::parseTask) },
                overrides = root.arr("yearOverrides").mapNotNull { (it as? JsonObject)?.let(::parseOverride) },
                rawRuleUntil = raw?.str("until")?.let { LocalDate.parse(it) } ?: LocalDate.of(2029, 3, 1),
                rawRuleText = raw?.str("text") ?: "",
                firstFall = root.obj("firstFall2027")?.let(::parseFirstFall),
                upkeep = root.arr("catproof").mapIndexedNotNull { i, e -> (e as? JsonObject)?.let { parseUpkeep(it, i) } },
                reset = root.arr("reset2027").flatMapIndexed { i, e -> (e as? JsonObject)?.let { parseFixed(it, i) } ?: emptyList() },
            )
        }

        private fun parseCrop(o: JsonObject) = Crop(
            id = o.str("id") ?: "",
            name = o.str("name") ?: o.str("id") ?: "",
            group = o.str("group"),
            rawEaten = o.bool("rawEaten") ?: false,
            rawRule = o.bool("rawRule") ?: false,
            where = o.str("where") ?: "",
            spacing = o.str("spacing") ?: "",
            counts = o.obj("counts")?.intMap() ?: emptyMap(),
            seedCounts = o.obj("seedCounts")?.intMap() ?: emptyMap(),
            companions = o.arr("companions").mapNotNull { it.prim() },
            howTo = o.str("howTo") ?: "",
            windows = o.arr("windows").mapNotNull { w ->
                (w as? JsonObject)?.let {
                    val s = endpoint(it["start"]) ?: return@let null
                    val e = endpoint(it["end"]) ?: s
                    CropWindow(it.str("id") ?: "", (it.str("type") ?: "P").first(), it.str("label") ?: "", s, e)
                }
            },
            perennial = o.bool("perennial") ?: false,
            flexible = o.bool("flexible") ?: false,
        )

        private fun parseSeasonPlan(o: JsonObject?) = SeasonPlan(
            note = o?.str("note"),
            west = plantings(o?.get("W")),
            east = plantings(o?.get("E")),
        )

        private fun plantings(e: JsonElement?): List<Planting> =
            (e as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parsePlanting) } ?: emptyList()

        private fun parsePlanting(o: JsonObject) = Planting(
            crop = o.str("crop") ?: "",
            plant = o.str("plant"),
            harvest = o.arr("harvest").mapNotNull { it.prim() },
            zone = o.str("zone"),
            count = o.int("count"),
            seedCount = o.int("seedCount"),
            note = o.str("note"),
            trellis = o.bool("trellis") ?: false,
            outBy = endpoint(o["outBy"]),
        )

        private fun parseTask(o: JsonObject): PlanTask? {
            val w = o.obj("window")
            val start = endpoint(w?.get("start")) ?: return null
            val end = endpoint(w?.get("end")) ?: start
            return PlanTask(
                id = o.str("id") ?: return null,
                month = o.int("month") ?: start.md.monthValue,
                title = o.str("title") ?: "",
                how = o.str("how") ?: "",
                start = start,
                end = end,
                crops = o.arr("crops").mapNotNull { it.prim() },
                seedStarts = seedStarts(o["seedStarts"]),
                where = o.obj("where")?.let(::parseWhere),
                kind = o.str("kind"),
                category = o.str("category"),
                fromYear = o.int("fromYear") ?: o.int("onlyYear") ?: 2028,
                onlyYear = o.int("onlyYear"),
                intervalYears = o.int("intervalYears") ?: if (o.bool("every2to3Years") == true) 2 else null,
                note = o.str("note"),
                notifyOn = endpoint(o["notifyOn"]),
                repeatDays = o.obj("repeat")?.arr("daysOfWeek")?.mapNotNull { it.prim()?.let(::dayOfWeek) }?.toSet() ?: emptySet(),
                ongoing = o.bool("ongoing") == true,
            )
        }

        private fun parseWhere(o: JsonObject) =
            TaskWhere(o.str("group"), o.str("season"), o.str("bed"), o.str("fallAfter"), o.bool("trellis") ?: false)

        private fun dayOfWeek(s: String): DayOfWeek? {
            val k = s.trim().uppercase().take(2)
            return DayOfWeek.entries.firstOrNull { it.name.startsWith(k) && k.length == 2 }
        }

        private fun seedStarts(e: JsonElement?): List<SeedStart> =
            (e as? JsonArray)?.mapNotNull { s ->
                (s as? JsonObject)?.let { SeedStart(it.str("crop") ?: return@let null, it.int("count") ?: 0) }
            } ?: emptyList()

        private fun parseOverride(o: JsonObject): YearOverride? = YearOverride(
            year = o.int("year") ?: return null,
            task = o.str("task"),
            target = o.str("target"),
            action = o.str("action") ?: "",
            title = o.str("title"),
            how = o.str("how"),
            crops = (o["crops"] as? JsonArray)?.mapNotNull { it.prim() },
            seedStarts = (o["seedStarts"] as? JsonArray)?.let { seedStarts(it) },
            west = (o["W"] as? JsonArray)?.let { plantings(it) },
            east = (o["E"] as? JsonArray)?.let { plantings(it) },
            where = o.obj("where")?.let(::parseWhere),
        )

        private fun parseBed(o: JsonObject): Bed {
            val size = o.arr("sizeFt").mapNotNull { (it as? JsonPrimitive)?.content?.toFloatOrNull() }
            return Bed(
                id = o.str("id") ?: "",
                kind = o.str("kind") ?: "inGround",
                row = o.str("row"),
                side = o.str("side"),
                name = o.str("name") ?: "",
                x = o.float("x") ?: 0f,
                y = o.float("y") ?: 0f,
                w = o.float("w") ?: size.getOrNull(1) ?: 0f,
                h = o.float("h") ?: size.getOrNull(0) ?: 0f,
            )
        }

        private fun parseFirstFall(o: JsonObject): FirstFall = FirstFall(
            year = o.int("year") ?: 2027,
            rows = o.obj("rows")?.mapValues { (_, r) ->
                val ro = r as JsonObject
                FirstFallRow(ro.str("actsAs") ?: "", plantings(ro["W"]), plantings(ro["E"]))
            } ?: emptyMap(),
            rb1 = plantings(o["RB1"]),
            rb2 = plantings(o["RB2"]),
            takeover = o.str("takeoverDate")?.let { LocalDate.parse(it) } ?: LocalDate.of(2027, 8, 14),
        )

        private fun parseUpkeep(o: JsonObject, index: Int): UpkeepTask? {
            val title = o.str("title") ?: return null
            val month = o.int("month") ?: 1
            val w = o.obj("window")
            val day = o.int("day")
            val start = endpoint(w?.get("start")) ?: endpoint(o["start"])
                ?: Endpoint(MonthDay.of(month, day ?: 1), Anchor.FIXED, null, null)
            val end = endpoint(w?.get("end")) ?: endpoint(o["end"])
                ?: if (day != null) start
                else Endpoint(MonthDay.of(month, java.time.YearMonth.of(2027, month).lengthOfMonth()), Anchor.FIXED, null, null)
            return UpkeepTask(
                id = o.str("id") ?: "upkeep-$index",
                title = title,
                how = o.str("how") ?: o.str("detail") ?: o.str("text") ?: "",
                start = start,
                end = end,
                category = o.str("category") ?: "upkeep",
                fromYear = o.int("fromYear"),
                notifyOn = endpoint(o["notifyOn"]),
            )
        }

        /** One entry can stand for several dates (a recurring check), so this returns a list. */
        private fun parseFixed(o: JsonObject, index: Int): List<FixedTask> {
            val id = o.str("id") ?: "reset-$index"
            val title = o.str("title") ?: return emptyList()
            val steps = o.arr("steps").mapNotNull { s -> s.prim() ?: (s as? JsonObject)?.str("text") }
            val notes = o.arr("notes").mapNotNull { s -> s.prim() ?: (s as? JsonObject)?.str("text") }
            val how = o.str("how") ?: o.str("detail") ?: ""
            val category = o.str("category")
            val dates = o.arr("dates").mapNotNull { it.prim()?.let(::isoDate) }
            if (dates.isNotEmpty()) {
                return dates.map { d -> FixedTask("$id-$d", title, how, d, d, category, steps, notes) }
            }
            val start = (o.str("date") ?: o.str("start"))?.let(::isoDate) ?: return emptyList()
            val end = o.str("end")?.let(::isoDate) ?: start
            return listOf(FixedTask(id, title, how, start, if (end < start) start else end, category, steps, notes))
        }

        private fun isoDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(10)) }.getOrNull()

        private fun endpoint(e: JsonElement?): Endpoint? = when (e) {
            null, is JsonNull -> null
            is JsonPrimitive -> e.prim()?.let { Endpoint(md(it), Anchor.FIXED, null, null) }
            is JsonObject -> (e.str("md") ?: e.str("date")?.takeLast(5))?.let {
                Endpoint(
                    md = md(it),
                    anchor = when (e.str("anchor")) {
                        "lastFrost" -> Anchor.LAST_FROST
                        "firstFrost" -> Anchor.FIRST_FROST
                        else -> Anchor.FIXED
                    },
                    offsetDays = e.int("offsetDays"),
                    relative = e.str("relative"),
                )
            }
            else -> null
        }

        fun md(s: String): MonthDay = MonthDay.parse("--" + s.trim().takeLast(5))
    }
}

// --- tiny JSON helpers ---------------------------------------------------

private fun JsonElement.prim(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

private fun JsonObject.str(k: String): String? = this[k]?.prim()
private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
private fun JsonObject.float(k: String): Float? = (this[k] as? JsonPrimitive)?.content?.toFloatOrNull()
private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.booleanOrNull
private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray)?.jsonArray ?: emptyList()
private fun JsonObject.intMap(): Map<String, Int> =
    mapNotNull { (k, v) -> (v as? JsonPrimitive)?.intOrNull?.let { k to it } }.toMap()
