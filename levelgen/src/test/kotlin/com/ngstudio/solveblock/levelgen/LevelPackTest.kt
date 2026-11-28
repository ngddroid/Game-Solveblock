package com.ngstudio.solveblock.levelgen

import com.ngstudio.solveblock.engine.Level
import com.ngstudio.solveblock.engine.LevelCodec
import com.ngstudio.solveblock.engine.Mechanic
import com.ngstudio.solveblock.engine.Rules
import com.ngstudio.solveblock.engine.Solver
import com.ngstudio.solveblock.engine.Symmetry
import com.ngstudio.solveblock.engine.Tracer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Validates the shipped packs against the guarantees in docs/GAME_MASTER_PLAN.md §4.4.
 * Every level is re-solved from scratch, so this takes a few minutes.
 */
class LevelPackTest {
    private val levelsFile = File("app/src/main/assets/levels/levels.sblv")
    private val dailyFile = File("app/src/main/assets/levels/daily.sblv")

    private fun load(f: File): List<Level> {
        assertTrue("${f.path} missing — run ./gradlew :levelgen:run --args=build", f.exists())
        val pack = LevelCodec.Pack(f.readBytes())
        return (1..pack.count).map { pack.level(it) }
    }

    /** Introduction level of each special mechanic; nothing may appear earlier (except gems in tutorials). */
    private val intro = mapOf(
        Mechanic.CROSS to 31,
        Mechanic.PORTAL to 121,
        Mechanic.ROTATOR to 301,
        Mechanic.ONEWAY to 701,
        Mechanic.GLIDE to 2001,
    )

    private fun verifyAll(levels: List<Level>, label: String) {
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceAtMost(10))
        try {
            val failures = pool.invokeAll(levels.map { l -> Callable { verify(l) } }).mapNotNull { it.get() }
            assertTrue("$label failures (${failures.size}):\n" + failures.take(20).joinToString("\n"), failures.isEmpty())
        } finally {
            pool.shutdownNow()
        }
    }

    /** Returns an error message, or null when the level is perfect. */
    private fun verify(l: Level): String? {
        val n = l.size
        val start = Tracer.findStart(l.cells)
        if (start < 0 || Tracer.findGoal(l.cells) < 0) return "L${l.number}: missing launcher or hole"
        if (Tracer.connects(l.cells, n, start)) return "L${l.number}: already solved at start"
        if (l.solution.size != l.par) return "L${l.number}: solution length ${l.solution.size} != par ${l.par}"
        val replay = l.copyCells()
        for (m in l.solution) {
            if (!Rules.isLegal(replay, n, m)) return "L${l.number}: illegal stored move"
            Rules.apply(replay, m)
        }
        if (!Tracer.trace(replay, n).success) return "L${l.number}: stored solution does not solve"
        val res = Solver.solve(l.cells, n, 4_000_000).result ?: return "L${l.number}: re-solve failed"
        if (res.par != l.par) return "L${l.number}: re-solved par ${res.par} != stored ${l.par}"
        if (Mechanic.of(l.cells) != l.mechanics) return "L${l.number}: mechanics flags mismatch"
        return null
    }

    @Test
    fun mainPackIsPerfect() {
        val levels = load(levelsFile)
        assertEquals(10_000, levels.size)
        // Tutorials.
        assertEquals(listOf(1, 2, 2, 3, 3), levels.take(5).map { it.par })
        // Difficulty never drops from level 6 on; board size never shrinks.
        for (i in 6 until levels.size) {
            val a = levels[i - 1]
            val b = levels[i]
            assertTrue("D drops at L${b.number}: ${a.difficulty} -> ${b.difficulty}", b.difficulty >= a.difficulty)
            assertTrue("size shrinks at L${b.number}", b.size >= a.size)
        }
        // Tier schedule: board size, required mechanic on the intro tier, nothing introduced early.
        for (tier in Tiers.main) {
            for (num in tier.levels) {
                val l = levels[num - 1]
                assertEquals("L$num size", tier.size, l.size)
                if (tier.require != 0) assertTrue("L$num lacks ${tier.name} mechanic", l.mechanics and tier.require != 0)
                assertTrue("L$num par ${l.par} outside ${tier.minPar}..${tier.maxPar}", l.par in tier.minPar..tier.maxPar)
            }
        }
        for ((mech, from) in intro) {
            for (l in levels.take(from - 1)) assertTrue("L${l.number} uses mechanic $mech before L$from", l.mechanics and mech == 0)
        }
        // No duplicates, including rotations and mirrors, across both packs.
        val daily = load(dailyFile)
        val hashes = HashSet<Long>()
        for (l in levels + daily) assertTrue("duplicate puzzle L${l.number}", hashes.add(Symmetry.canonicalHash(l.cells, l.size)))
        verifyAll(levels, "main pack")
    }

    @Test
    fun dailyPackIsPerfect() {
        val daily = load(dailyFile)
        assertEquals(2_000, daily.size)
        verifyAll(daily, "daily pack")
    }
}
