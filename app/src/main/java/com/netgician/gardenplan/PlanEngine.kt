package com.netgician.gardenplan

import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/*
 * Turns the plan into dates, beds and jobs for a given year and frost settings.
 * Pure Kotlin (no Android), so it is unit-tested directly.
 */

data class Frost(val last: MonthDay, val first: MonthDay)

enum class Category(val key: String, val label: String) {
    SEEDS("seeds", "Start seeds indoors"),
    PLANT("plant", "Plant outside"),
    HARVEST("harvest", "Harvest"),
    UPKEEP("upkeep", "Garden upkeep");

    companion object {
        fun from(s: String?): Category? = when (s?.lowercase()) {
            "seeds", "seed", "start", "seedstart" -> SEEDS
            "plant", "sow", "planting" -> PLANT
            "harvest", "pick" -> HARVEST
            "upkeep", "catproof", "maintenance", "reset" -> UPKEEP
            else -> null
        }
    }
}

enum class Season(val key: String, val label: String) {
    SPRING("spring", "Spring"), SUMMER("summer", "Summer"), FALL("fall", "Fall")
}

/**
 * One job in one year. [key] identifies it for checkmarks. [on] is the day it is due and
 * reminded (inside start..end). Repeating jobs give one occurrence per day, sharing [series].
 */
data class Occurrence(
    val key: String,
    val title: String,
    val how: String,
    val start: LocalDate,
    val end: LocalDate,
    val category: Category,
    val chips: List<String>,
    val year: Int,
    val on: LocalDate = start,
    val series: String? = null,
    /** Steps for a multi-step session (the reset), shown as a list. */
    val steps: List<String> = emptyList(),
    val note: String? = null,
    /** "Ready to pick" notices: not jobs, never checked off or missed. */
    val info: Boolean = false,
    /** A job that happens once (the reset, first-year planting) rather than every year. */
    val oneTime: Boolean = false,
    /** Goes on all window long (picking, canning): no checkbox, never missed, shown under "Going on now". */
    val ongoing: Boolean = false,
) {
    /** Only real jobs get a checkbox and can be missed. */
    val checkable: Boolean get() = !info && !ongoing
}

data class BedItem(val planting: Planting, val crop: Crop, val plantYear: Int, val carried: Boolean)

data class BedView(
    val bedId: String,
    val title: String,
    val sub: String,
    val label: String,
    val lines: List<String>,
    val trellis: Boolean,
)

data class Bar(val label: String, val type: Char, val start: LocalDate, val end: LocalDate)

data class ResolvedWindow(val window: CropWindow, val start: LocalDate, val end: LocalDate)

class Garden(val plan: Plan, val frost: Frost) {

    // ---- dates ------------------------------------------------------------

    /** README rule: the default date in [year], shifted by how far the user's frost date moved. */
    fun date(ep: Endpoint, year: Int): LocalDate {
        val base = ep.md.atYear(year)
        val shift = when (ep.anchor) {
            Anchor.FIXED -> 0L
            Anchor.LAST_FROST -> ChronoUnit.DAYS.between(plan.defaultLastFrost.atYear(year), frost.last.atYear(year))
            Anchor.FIRST_FROST -> ChronoUnit.DAYS.between(plan.defaultFirstFrost.atYear(year), frost.first.atYear(year))
        }
        return base.plusDays(shift)
    }

    fun range(start: Endpoint, end: Endpoint, year: Int): Pair<LocalDate, LocalDate> {
        val s = date(start, year)
        val e = date(end, year)
        return s to if (e < s) s else e
    }

    fun resolve(w: CropWindow, year: Int): ResolvedWindow {
        val (s, e) = range(w.start, w.end, year)
        return ResolvedWindow(w, s, e)
    }

    fun lastFrost(year: Int): LocalDate = frost.last.atYear(year)
    fun firstFrost(year: Int): LocalDate = frost.first.atYear(year)

    // ---- rotation ---------------------------------------------------------

    /** Row (N, M, S) a group holds in [year]. In the one-time fall of 2027, the row acting as that group. */
    fun rowOf(group: String, year: Int): String? {
        if (year >= plan.firstPlanYear) {
            val base = plan.baseRowIndex[group] ?: return null
            return ROWS[Math.floorMod(base + (year - plan.baseYear), 3)]
        }
        val ff = plan.firstFall ?: return null
        if (year == ff.year) return ff.rows.entries.firstOrNull { it.value.actsAs == group }?.key
        return null
    }

    fun groupOf(row: String, year: Int): String? =
        if (year >= plan.firstPlanYear) plan.baseRowIndex.keys.firstOrNull { rowOf(it, year) == row } else null

    fun groupName(group: String?): String =
        group?.let { plan.groupNames[it] ?: it } ?: ""

    fun shortGroup(group: String?): String = groupName(group).removeSuffix(" group").replaceFirstChar { it.uppercase() }

    fun rowsLine(year: Int): String {
        if (year < plan.firstPlanYear) return "$year: the garden is reset this year; the first fall crops go in from mid-August."
        val parts = ROWS.map { r -> "${ROW_NAMES[r]} = ${shortGroup(groupOf(r, year))}" }
        return "$year rows: ${parts.joinToString(", ")}."
    }

    fun trellisBeds(year: Int): List<String> {
        if (year < plan.firstPlanYear) return emptyList()
        return plan.trellisSides.flatMap { (g, sides) -> rowOf(g, year)?.let { r -> sides.map { "$r-$it" } } ?: emptyList() }
    }

    // ---- what grows where -------------------------------------------------

    fun seasonPlan(group: String, season: String, year: Int): SeasonPlan {
        var sp = plan.bedPlans[group]?.get(season) ?: SeasonPlan(null, emptyList(), emptyList())
        for (o in plan.overrides) {
            if (o.year != year || o.target == null) continue
            val path = o.target.split(".")
            if (path.size < 3 || path[0] != "bedPlans" || path[1] != group || path[2] != season) continue
            sp = when (path.getOrNull(3)) {
                "W" -> sp.copy(west = o.west ?: sp.west)
                "E" -> sp.copy(east = o.east ?: o.west ?: sp.east)
                else -> sp.copy(west = o.west ?: sp.west, east = o.east ?: sp.east)
            }
        }
        return sp
    }

    private fun fallPlantings(row: String, side: String, year: Int): List<Planting> {
        if (year >= plan.firstPlanYear) {
            val g = groupOf(row, year) ?: return emptyList()
            return seasonPlan(g, "fall", year).side(side)
        }
        val ff = plan.firstFall ?: return emptyList()
        return if (year == ff.year) ff.rows[row]?.side(side) ?: emptyList() else emptyList()
    }

    private fun raisedPlantings(bedId: String, season: String, year: Int): List<Planting> {
        if (year >= plan.firstPlanYear) return plan.raisedBedPlans[bedId]?.get(season) ?: emptyList()
        val ff = plan.firstFall ?: return emptyList()
        if (year == ff.year && season == "fall") return if (bedId == "RB1") ff.rb1 else ff.rb2
        return emptyList()
    }

    private fun carries(p: Planting) = p.harvest.any { it.startsWith("+1:") }

    private fun items(list: List<Planting>, year: Int, carried: Boolean): List<BedItem> =
        list.mapNotNull { p -> plan.crop(p.crop)?.let { BedItem(p, it, year, carried) } }

    /** Everything in a bed for a season: last fall's crops still growing (spring only), then this season's. */
    fun bedItems(bedId: String, year: Int, season: Season): List<BedItem> {
        val bed = plan.bed(bedId) ?: return emptyList()
        if (bed.kind == "raised") {
            val now = items(raisedPlantings(bedId, season.key, year), year, false)
            if (season == Season.SPRING) {
                val carried = items(raisedPlantings(bedId, "fall", year - 1).filter(::carries), year - 1, true)
                return carried + now
            }
            // Raised-bed crops like chard keep going from one season into the next.
            val seasonStart = LocalDate.of(year, if (season == Season.SUMMER) 6 else 9, 15)
            val earlier = Season.entries.filter { it.ordinal < season.ordinal }
                .flatMap { s -> items(raisedPlantings(bedId, s.key, year), year, false) }
                .filter { e -> now.none { it.crop.id == e.crop.id } && harvestRanges(e).any { it.end >= seasonStart } }
                .distinctBy { it.crop.id }
            return earlier + now
        }
        val row = bed.row ?: return emptyList()
        val side = bed.side ?: return emptyList()
        if (season == Season.FALL) return items(fallPlantings(row, side, year), year, false)
        if (year < plan.firstPlanYear) return emptyList()
        val group = groupOf(row, year) ?: return emptyList()
        val now = seasonPlan(group, season.key, year).side(side)
        if (season == Season.SUMMER) return items(now, year, false)
        val carried = items(fallPlantings(row, side, year - 1).filter(::carries), year - 1, true)
        return if (springBlocked(carried, now, year)) carried else carried + items(now, year, false)
    }

    /**
     * A bed still full of last fall's greens (zone "all") can't take the spring sowing.
     * Happens where kale replaced carrots (raw rule), e.g. North-West in spring 2028.
     */
    private fun springBlocked(carried: List<BedItem>, now: List<Planting>, year: Int): Boolean {
        if (now.isEmpty() || carried.isEmpty()) return false
        val firstSow = now.mapNotNull { p ->
            plan.crop(p.crop)?.let { c -> p.plant?.let(c::window)?.let { date(it.start, year) } }
        }.minOrNull() ?: return false
        return carried.any { item ->
            val end = harvestRanges(item).maxOfOrNull { it.end } ?: return@any false
            item.planting.zone == "all" && end > firstSow.plusDays(14)
        }
    }

    fun harvestRanges(item: BedItem): List<ResolvedWindow> = item.planting.harvest.mapNotNull { h ->
        val next = h.startsWith("+1:")
        item.crop.window(h.removePrefix("+1:"))?.let { resolve(it, item.plantYear + if (next) 1 else 0) }
    }

    fun plantRange(item: BedItem): ResolvedWindow? =
        item.planting.plant?.let(item.crop::window)?.let { resolve(it, item.plantYear) }

    fun startRange(item: BedItem): ResolvedWindow? {
        val startId = when (item.planting.plant) {
            "plant" -> "start"
            "springPlant" -> "springStart"
            "fallPlant" -> "fallStart"
            else -> null
        } ?: return null
        return item.crop.window(startId)?.takeIf { it.type == 'S' }?.let { resolve(it, item.plantYear) }
    }

    val gardenBeds: List<Bed> get() = plan.beds.filter { it.kind == "inGround" || it.kind == "raised" }

    /** Every planting that matters to [year], once each. */
    fun yearItems(year: Int): List<Pair<String, BedItem>> {
        val seen = HashSet<String>()
        val out = ArrayList<Pair<String, BedItem>>()
        for (bed in gardenBeds) for (s in Season.entries) for (item in bedItems(bed.id, year, s)) {
            val k = "${bed.id}|${item.crop.id}|${item.plantYear}|${item.planting.plant}"
            if (seen.add(k)) out += bed.id to item
        }
        return out
    }

    /** Fruit plantings: planted once (the task's onlyYear), picked from the following years. */
    fun fruitRanges(year: Int): List<Pair<Crop, ResolvedWindow>> {
        val out = ArrayList<Pair<Crop, ResolvedWindow>>()
        for ((cropId, firstPick) in FRUIT_FIRST_PICK) {
            val crop = plan.crop(cropId) ?: continue
            val plantYear = plan.tasks.firstOrNull { cropId in it.crops && it.onlyYear != null }?.onlyYear ?: plan.firstPlanYear
            if (year == plantYear) crop.windows.filter { it.type == 'P' }.forEach { out += crop to resolve(it, year) }
            if (year >= plantYear + firstPick) crop.windows.filter { it.type == 'H' }.forEach { out += crop to resolve(it, year) }
        }
        return out
    }

    fun readyToPick(day: LocalDate): List<String> {
        val names = LinkedHashSet<String>()
        for ((_, item) in yearItems(day.year)) {
            if (item.crop.isFlower) continue
            if (harvestRanges(item).any { day in it.start..it.end }) names += shortName(item.crop)
        }
        for ((crop, r) in fruitRanges(day.year)) if (r.window.type == 'H' && day in r.start..r.end) names += shortName(crop)
        return names.toList()
    }

    fun bedView(bedId: String, year: Int, season: Season): BedView {
        val bed = plan.bed(bedId)
        val items = bedItems(bedId, year, season)
        val raised = bed?.kind == "raised"
        val group = bed?.row?.let { groupOf(it, year) }
        val trellis = bedId in trellisBeds(year)
        val title = bedTitle(bedId)
        val label = items.filterNot { it.crop.isFlower }.map { shortName(it.crop) }.distinct().take(2).joinToString(" · ")
            .replace("Pole beans · Bush beans", "Pole + bush beans")
            .ifEmpty {
                when {
                    year < (plan.firstFall?.year ?: plan.firstPlanYear) -> "Reset"
                    year < plan.firstPlanYear && season != Season.FALL -> if (raised) "Lid shut" else "Reset"
                    else -> "Resting"
                }
            }
        val lines = items.map { line(it) }.ifEmpty {
            when {
                year < plan.firstPlanYear && season != Season.FALL && !raised ->
                    listOf("Under the black tarp, then clear plastic, until mid-August $year.")
                year < plan.firstPlanYear && season != Season.FALL ->
                    listOf("Built in July $year. Keep the lid shut until fall planting.")
                else -> listOf("Nothing planted this season. Keep it covered.")
            }
        }
        val sub = buildList {
            add(if (raised) "Outside the garden · lidded" else (group?.let { groupName(it) } ?: "One-time first fall"))
            add("${season.label} $year")
            if (trellis) add("trellis on the north edge")
        }.joinToString(" · ")
        return BedView(bedId, title, sub, label, lines, trellis)
    }

    private fun line(item: BedItem): String {
        val p = item.planting
        val c = item.crop
        if (item.carried) {
            val end = harvestRanges(item).filter { it.start.year > item.plantYear }.maxOfOrNull { it.end }
            val what = p.count?.let { "$it ${countName(c)}" } ?: shortName(c)
            return "From last fall: $what" + (end?.let { ", pick until ${fmt(it)}" } ?: "")
        }
        val base = p.count?.let { "$it ${countName(c)}" } ?: c.name
        val note = p.note?.takeIf { it.isNotBlank() }?.let { joinNote(it) } ?: ""
        val out = p.outBy?.let { " (out by ${fmt(date(it, item.plantYear))})" } ?: ""
        return base + note + out
    }

    private fun joinNote(note: String): String {
        val lower = note.replaceFirstChar { it.lowercase() }
        return when {
            note.startsWith("North edge") -> " on the $lower"
            PREPOSITIONS.any { note.startsWith(it) } -> " $lower"
            else -> ", $lower"
        }
    }

    // ---- jobs -------------------------------------------------------------

    fun occurrences(year: Int): List<Occurrence> {
        val out = ArrayList<Occurrence>()
        val ff = plan.firstFall
        for (t in plan.tasks) {
            if (year < t.fromYear) continue
            if (t.onlyYear != null && t.onlyYear != year) continue
            if (t.intervalYears != null && t.intervalYears > 0 && (year - t.fromYear) % t.intervalYears != 0) continue
            val ovs = plan.overrides.filter { it.year == year && it.task == t.id }
            if (ovs.any { it.action == "skip" }) continue
            var title = t.title
            var how = listOfNotNull(t.how.ifBlank { null }, t.note?.ifBlank { null }).joinToString(" ")
            var crops = t.crops
            var seeds = t.seedStarts
            var taskWhere = t.where
            for (o in ovs) when (o.action) {
                "seedCounts" -> { seeds = o.seedStarts ?: seeds; o.how?.let { how = it } }
                "howAppend" -> o.how?.let { how = "$how $it" }
                "replaceHow" -> {
                    o.title?.let { title = it }; o.how?.let { how = it }; o.crops?.let { crops = it }; o.where?.let { taskWhere = it }
                }
                "howReplace" -> o.how?.let { how = it }
            }
            val (s, e) = range(t.start, t.end, year)
            // The reset schedule covers everything up to the bed setup in 2027.
            if (ff != null && year == ff.year && plan.reset.isNotEmpty() && s < ff.takeover) continue
            val where = whereChip(taskWhere, year)
            val chips = crops.mapNotNull { plan.crop(it)?.let(::shortName) }.take(4) + listOfNotNull(where)
            val category = categoryOf(t, seeds)
            if (t.repeatDays.isNotEmpty()) {
                var d = s
                while (d <= e) {
                    if (d.dayOfWeek in t.repeatDays) {
                        out += Occurrence("${t.id}@$d", localize(title, year), localize(how, year), d, d, category, chips, year, d, t.id)
                    }
                    d = d.plusDays(1)
                }
                continue
            }
            val on = t.notifyOn?.let { date(it, year) }?.coerceIn(s, e) ?: s
            out += Occurrence(
                key = "${t.id}@$year",
                title = localize(title, year),
                how = localize(how, year),
                start = s, end = e,
                category = category,
                chips = chips,
                year = year,
                on = on,
                info = t.id.startsWith("pick-"),
                oneTime = t.onlyYear != null,
                ongoing = t.ongoing,
            )
        }
        val upkeepFrom = ff?.year ?: plan.firstPlanYear
        for (u in plan.upkeep) {
            if (year < (u.fromYear ?: upkeepFrom)) continue
            val (s, e) = range(u.start, u.end, year)
            if (ff != null && year == ff.year && s < ff.takeover) continue
            val on = u.notifyOn?.let { date(it, year) }?.coerceIn(s, e) ?: s
            out += Occurrence("cp:${u.id}@$year", localize(u.title, year), localize(u.how, year), s, e,
                Category.from(u.category) ?: Category.UPKEEP, listOf("Cat-proofing"), year, on)
        }
        for (f in plan.reset) {
            if (f.start.year != year) continue
            out += Occurrence(
                "reset:${f.id}", f.title, f.how, f.start, f.end,
                Category.from(f.category) ?: Category.UPKEEP, listOf("Garden reset"), year,
                steps = f.steps, note = f.notes.joinToString(" ").ifBlank { null }, oneTime = true,
            )
        }
        // plan.json may carry its own "Ready to pick" jobs; otherwise work them out from the harvest windows.
        if (plan.tasks.none { it.id.startsWith("pick-") }) out += pickOccurrences(year, out)
        return out.sortedWith(compareBy<Occurrence>({ it.on }, { it.category.ordinal }, { it.title }))
    }

    /** "Start picking ..." jobs when a harvest window opens, unless a harvest job already covers it. */
    private fun pickOccurrences(year: Int, jobs: List<Occurrence>): List<Occurrence> {
        val harvestJobs = plan.tasks.filter { (it.kind == "harvest") }
        val covered = HashMap<String, MutableList<LocalDate>>()
        for (j in harvestJobs) {
            if (year < j.fromYear) continue
            val s = date(j.start, year)
            j.crops.forEach { covered.getOrPut(it) { mutableListOf() } += s }
        }
        val byDate = sortedMapOf<LocalDate, Pair<MutableList<String>, LocalDate>>()
        fun add(crop: Crop, r: ResolvedWindow) {
            if (r.start.year != year || crop.isFlower) return
            if (covered[crop.id]?.any { kotlin.math.abs(ChronoUnit.DAYS.between(it, r.start)) <= 10 } == true) return
            val entry = byDate.getOrPut(r.start) { mutableListOf<String>() to r.end }
            if (shortName(crop) !in entry.first) entry.first += shortName(crop)
            byDate[r.start] = entry.first to maxOf(entry.second, r.end)
        }
        for ((_, item) in yearItems(year)) harvestRanges(item).forEach { add(item.crop, it) }
        for ((crop, r) in fruitRanges(year)) if (r.window.type == 'H') add(crop, r)
        return byDate.map { (d, v) ->
            val names = v.first
            Occurrence(
                key = "pick:$d",
                title = "Start picking ${listText(names.map { it.lowercase() })}",
                how = "Ready from now until about ${fmt(v.second)}. Rinse before eating.",
                start = d, end = d,
                category = Category.HARVEST,
                chips = names.take(4),
                year = year,
                info = true,
            )
        }
    }

    private fun categoryOf(t: PlanTask, seeds: List<SeedStart>): Category =
        Category.from(t.category) ?: when {
            t.kind == "harvest" -> Category.HARVEST
            seeds.isNotEmpty() -> Category.SEEDS
            PLANT_WORDS.containsMatchIn(t.title) -> Category.PLANT
            else -> Category.UPKEEP
        }

    fun whereChip(w: TaskWhere?, year: Int): String? {
        if (w == null) return null
        when (w.bed) {
            "RB1" -> return "Raised bed 1"
            "RB2" -> return "Raised bed 2"
            "BLUEBERRIES" -> return "Blueberry spot"
            "MUSCADINE-WIRE" -> return "North wire"
        }
        if (w.trellis) return "Trellis beds"
        val group = w.group ?: w.fallAfter ?: return null
        val row = rowOf(group, year) ?: return null
        return when (w.bed) {
            "W", "E" -> bedTitle("$row-${w.bed}").removeSuffix(" bed")
            else -> "${ROW_NAMES[row]} row"
        }
    }

    /** Swap "the tomato row" style wording for this year's actual row names. */
    fun localize(text: String, year: Int): String = ROW_WORDS.replace(text) { m ->
        val group = when (m.groupValues[2].lowercase()) {
            "tomato" -> "tomato"
            "bean" -> "bean"
            else -> "sweetPotato"
        }
        val row = rowOf(group, year) ?: return@replace m.value
        val side = m.groupValues[3].lowercase()
        val core = if (side.isNotEmpty()) "${ROW_NAMES[row]}-${side.replaceFirstChar { it.uppercase() }} bed" else "${ROW_NAMES[row]} row"
        if (m.groupValues[1].isNotEmpty()) "the $core" else core
    }

    // ---- calendar ---------------------------------------------------------

    fun monthBars(month: YearMonth): List<Bar> {
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        data class Seg(val crop: Crop, val type: Char, val s: LocalDate, val e: LocalDate, val rb1: Boolean)
        val segs = LinkedHashSet<Seg>()
        fun add(crop: Crop, type: Char, r: ResolvedWindow?, rb1: Boolean) {
            if (r == null || r.end < first || r.start > last || crop.isFlower && type != 'S') return
            segs += Seg(crop, type, maxOf(r.start, first), minOf(r.end, last), rb1)
        }
        for ((bedId, item) in yearItems(month.year)) {
            val rb1 = bedId == "RB1"
            add(item.crop, 'S', startRange(item), rb1)
            add(item.crop, 'P', plantRange(item), rb1)
            harvestRanges(item).forEach { add(item.crop, 'H', it, rb1) }
        }
        for ((crop, r) in fruitRanges(month.year)) add(crop, r.window.type, r, false)
        val groups = segs.groupBy { listOf(it.type, it.s, it.e, it.rb1) }
        return groups.map { (_, list) ->
            val names = list.sortedBy { plan.cropOrder.indexOf(it.crop.id) }.map { shortName(it.crop) }.distinct()
            val label = if (list.first().rb1 && names.size > 1) "Raised bed 1 greens"
            else names.mapIndexed { i, n -> if (i == 0) n else n.lowercase() }.joinToString(", ")
            Bar(label, list.first().type, list.first().s, list.first().e)
        }.sortedWith(compareBy({ "SPH".indexOf(it.type) }, { it.start }, { it.label }))
    }

    // ---- crops ------------------------------------------------------------

    fun cropBeds(cropId: String, year: Int): List<String> {
        val out = LinkedHashSet<String>()
        for (bed in gardenBeds) for (s in Season.entries) {
            if (bedItems(bed.id, year, s).any { !it.carried && it.crop.id == cropId }) out += "${s.label}: ${bedTitle(bed.id)}"
        }
        return out.toList()
    }

    fun bedTitle(bedId: String): String = when (bedId) {
        "RB1" -> "Raised bed 1"
        "RB2" -> "Raised bed 2"
        else -> {
            val parts = bedId.split("-")
            if (parts.size == 2) "${ROW_NAMES[parts[0]] ?: parts[0]}-${if (parts[1] == "W") "West" else "East"} bed"
            else plan.bed(bedId)?.name ?: bedId
        }
    }

    companion object {
        val ROWS = listOf("N", "M", "S")
        val ROW_NAMES = mapOf("N" to "North", "M" to "Middle", "S" to "South")
        private val FRUIT_FIRST_PICK = mapOf("blueberry" to 1, "muscadine" to 2)
        private val PREPOSITIONS = listOf("On ", "Along ", "Down ", "In ", "At ", "Where ")
        private val PLANT_WORDS = Regex("""(?i)\b(plant|sow|set out)\b""")
        private val ROW_WORDS = Regex("""(?i)\b(the |this year's )?(tomato|bean|sweet-potato)[ -]row(?: (west|east) bed)?""")

        private val SHORT = mapOf(
            "pole_bean" to "Pole beans", "bush_bean" to "Bush beans", "southern_pea" to "Southern peas",
            "squash" to "Squash", "mustard" to "Mustard", "lettuce" to "Lettuce", "chard" to "Chard",
            "strawberry" to "Strawberries", "blueberry" to "Blueberries", "muscadine" to "Muscadines",
        )
        private val COUNT_NAMES = mapOf(
            "tomato" to "tomatoes", "pepper" to "peppers", "basil" to "basil", "marigold" to "marigolds",
            "cucumber" to "cucumbers", "squash" to "squash and zucchini", "okra" to "okra",
            "sweet_potato" to "sweet potato slips", "collards" to "collards", "cabbage" to "cabbage",
            "broccoli" to "broccoli", "kale" to "kale", "garlic" to "garlic cloves", "onion" to "onions",
            "strawberry" to "'Chandler' strawberries", "blueberry" to "blueberries", "muscadine" to "muscadine vines",
        )

        fun shortName(c: Crop): String = SHORT[c.id] ?: c.name.substringBefore(" (")
        fun countName(c: Crop): String = COUNT_NAMES[c.id] ?: c.name.lowercase()

        fun fmt(d: LocalDate): String =
            d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US) + " " + d.dayOfMonth

        fun listText(items: List<String>): String = when (items.size) {
            0 -> ""
            1 -> items[0]
            2 -> "${items[0]} and ${items[1]}"
            else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
        }
    }
}
