package com.ngstudio.solveblock.levelgen

import com.ngstudio.solveblock.engine.Candidate
import com.ngstudio.solveblock.engine.Generator
import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.LevelCodec
import com.ngstudio.solveblock.engine.Symmetry
import com.ngstudio.solveblock.engine.TierSpec
import com.ngstudio.solveblock.engine.Tutorials
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.system.exitProcess

/**
 * Level pack builder.
 *
 *   ./gradlew :levelgen:run --args="calibrate [samples]"   print what each tier produces
 *   ./gradlew :levelgen:run --args="build"                 write the 10,000-level + daily packs
 */
fun main(args: Array<String>) {
    val threads = Runtime.getRuntime().availableProcessors().coerceAtMost(10)
    val pool = Executors.newFixedThreadPool(threads)
    try {
        when (args.firstOrNull() ?: "build") {
            "calibrate" -> calibrate(pool, args.getOrNull(1)?.toInt() ?: 40, args.getOrNull(2))
            "build" -> build(pool)
            "quick" -> quick(pool)
            else -> {
                System.err.println("usage: calibrate [samples] [tier] | build")
                exitProcess(2)
            }
        }
    } finally {
        pool.shutdownNow()
    }
}

private fun seedFor(tier: TierSpec, i: Long) = tier.name.hashCode().toLong() * 1_000_003L + i * 7_919L + 17L

private fun generateBatch(pool: java.util.concurrent.ExecutorService, tier: TierSpec, from: Long, count: Int): List<Candidate> {
    val tasks = (0 until count).map { k -> Callable { Generator.generate(tier, seedFor(tier, from + k)) } }
    return pool.invokeAll(tasks).mapNotNull { it.get() }
}

private fun calibrate(pool: java.util.concurrent.ExecutorService, samples: Int, only: String?) {
    for (tier in Tiers.main + Tiers.daily) {
        if (only != null && tier.name != only) continue
        val t0 = System.nanoTime()
        val c = generateBatch(pool, tier, 0, samples)
        val secs = (System.nanoTime() - t0) / 1e9
        if (c.isEmpty()) {
            println("%-8s made 0/%d in %.1fs".format(tier.name, samples, secs)); continue
        }
        val pars = c.map { it.par }.sorted()
        val ds = c.map { it.difficulty }.sorted()
        val ex = c.map { it.explored }.sorted()
        println(
            "%-8s %dx%d made %3d/%d  par %2d/%2d/%2d  D %3d/%3d/%3d  states med %d max %d  %.2fs/candidate".format(
                tier.name, tier.size, tier.size, c.size, samples, pars.first(), pars[pars.size / 2], pars.last(),
                ds.first(), ds[ds.size / 2], ds.last(), ex[ex.size / 2], ex.last(), secs * threadsUsed() / samples,
            )
        )
    }
}

private fun threadsUsed() = Runtime.getRuntime().availableProcessors().coerceAtMost(10)

private fun build(pool: java.util.concurrent.ExecutorService) {
    val started = System.nanoTime()
    val seen = HashSet<Long>()
    val levels = ArrayList<Level>()
    for (i in 1..Tutorials.count) {
        val l = Tutorials.level(i)
        levels += l
        seen += Symmetry.canonicalHash(l.cells, l.size)
    }
    val report = StringBuilder("level,tier,size,par,difficulty,explored,mechanics,seed\n")
    for (l in levels) report.append("${l.number},tutorial,${l.size},${l.par},${l.difficulty},0,${l.mechanics},${l.seed}\n")

    // Allocate from the hardest tier down: each tier takes its hardest candidates that are still
    // no harder than the easiest level of the tier after it. Difficulty therefore never drops,
    // and the expensive late tiers never have to hunt for rare outliers.
    val picks = HashMap<String, List<Candidate>>()
    var ceiling = Int.MAX_VALUE
    for (tier in Tiers.main.reversed()) {
        val need = tier.levels.last - tier.levels.first + 1
        val picked = fillTierBelow(pool, tier, need, ceiling, seen)
        for (c in picked) seen += Symmetry.canonicalHash(c.cells, c.size)
        picks[tier.name] = picked
        ceiling = picked.first().difficulty
        val pars = picked.map { it.par }
        println(
            "[%s] levels %d..%d  par %d..%d  D %d..%d  (%.0fs elapsed)".format(
                tier.name, tier.levels.first, tier.levels.last, pars.min(), pars.max(),
                picked.first().difficulty, picked.last().difficulty, (System.nanoTime() - started) / 1e9,
            )
        )
    }
    for (tier in Tiers.main) {
        for ((k, c) in picks.getValue(tier.name).withIndex()) {
            val number = tier.levels.first + k
            levels += c.toLevel(number)
            report.append("$number,${tier.name},${c.size},${c.par},${c.difficulty},${c.explored},${c.mechanics},${c.seed}\n")
        }
    }
    check(levels.size == 10_000) { "expected 10,000 levels, got ${levels.size}" }
    val out = File("app/src/main/assets/levels").apply { mkdirs() }
    File(out, "levels.sblv").writeBytes(LevelCodec.encode(levels))

    // Daily challenges: no ordering requirement, just verified and unique.
    val daily = ArrayList<Level>()
    for (tier in Tiers.daily) {
        val need = tier.levels.last - tier.levels.first + 1
        val got = fillTierBelow(pool, tier, need, Int.MAX_VALUE, seen, spread = false)
        for (c in got) {
            daily += c.toLevel(daily.size + 1)
            seen += Symmetry.canonicalHash(c.cells, c.size)
        }
    }
    // Interleave 5x5 and 6x6 days.
    val five = daily.filter { it.size == 5 }
    val six = daily.filter { it.size == 6 }
    val mixed = ArrayList<Level>()
    for (i in 0 until maxOf(five.size, six.size)) {
        five.getOrNull(i)?.let { mixed += it }
        six.getOrNull(i)?.let { mixed += it }
    }
    val dailyLevels = mixed.mapIndexed { i, l -> Level(i + 1, l.size, l.cells, l.par, l.solution, l.difficulty, l.seed) }
    File(out, "daily.sblv").writeBytes(LevelCodec.encode(dailyLevels))
    File("levelgen/build").mkdirs()
    File("levelgen/build/levels_report.csv").writeText(report.toString())
    println("Wrote ${levels.size} levels + ${dailyLevels.size} daily in %.0fs".format((System.nanoTime() - started) / 1e9))
}

/**
 * Generates candidates for one tier until there are enough at or below [maxD], then picks [need]
 * of them evenly from the hardest 120% of what's needed (sorted ascending, so the tier ramps up).
 */
private fun fillTierBelow(
    pool: java.util.concurrent.ExecutorService,
    tier: TierSpec,
    need: Int,
    maxD: Int,
    seen: Set<Long>,
    spread: Boolean = true,
): List<Candidate> {
    val candidates = ArrayList<Candidate>()
    val local = HashSet<Long>()
    var next = 0L
    val target = if (!spread) need else (need * (if (maxD == Int.MAX_VALUE) 1.6 else 1.25)).toInt() + 4
    val batch = maxOf(64, minOf(2000, need / 2))
    var rounds = 0
    while (candidates.size < target) {
        val got = generateBatch(pool, tier, next, batch)
        next += batch
        rounds++
        for (c in got) {
            if (c.difficulty > maxD) continue
            val h = Symmetry.canonicalHash(c.cells, c.size)
            if (h in seen || !local.add(h)) continue
            candidates += c
        }
        if (rounds % 5 == 0) println("  ${tier.name}: ${candidates.size}/$target candidates after $next seeds")
        check(rounds < 4000) { "Tier ${tier.name} can't produce enough levels at or below D=$maxD" }
    }
    if (!spread) return candidates.take(need)
    candidates.sortBy { it.difficulty }
    val usable = minOf(candidates.size, (need * 1.2).toInt())
    val top = candidates.subList(candidates.size - usable, candidates.size)
    return (0 until need).map { k ->
        val idx = if (need == 1) usable - 1 else (k.toLong() * (usable - 1) / (need - 1)).toInt()
        top[idx]
    }
}

/** Fast placeholder pack for UI testing only (no difficulty ordering). Never ship this. */
private fun quick(pool: java.util.concurrent.ExecutorService) {
    val levels = ArrayList<Level>()
    for (i in 1..Tutorials.count) levels += Tutorials.level(i)
    val specs = Tiers.main.take(5)
    var seed = 0L
    while (levels.size < 10_000) {
        val tier = specs[(levels.size / 40) % specs.size]
        for (c in generateBatch(pool, tier, seed, 400)) if (levels.size < 10_000) levels += c.toLevel(levels.size + 1)
        seed += 400
    }
    val out = File("app/src/main/assets/levels").apply { mkdirs() }
    File(out, "levels.sblv").writeBytes(LevelCodec.encode(levels))
    File(out, "daily.sblv").writeBytes(LevelCodec.encode(levels.drop(100).take(2000).mapIndexed { i, l -> Level(i + 1, l.size, l.cells, l.par, l.solution, l.difficulty, l.seed) }))
    println("quick pack written")
}
