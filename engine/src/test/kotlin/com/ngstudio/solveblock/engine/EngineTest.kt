package com.ngstudio.solveblock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EngineTest {

    @Test
    fun rotateMaskAndKinds() {
        assertEquals(Tile.V, Tile.kind(Tile.rotateCw(Tile.make(Tile.H))))
        assertEquals(Tile.ES, Tile.kind(Tile.rotateCw(Tile.make(Tile.NE))))
        assertEquals(Tile.NE, Tile.kind(Tile.rotateCw(Tile.make(Tile.WN))))
        val t = Tile.make(Tile.SW, fixed = true, rotator = true, gem = true)
        assertEquals(t, Tile.rotateCcw(Tile.rotateCw(t)))
        assertTrue(Tile.isRotator(Tile.rotateCw(t)) && Tile.hasGem(Tile.rotateCw(t)))
    }

    @Test
    fun tutorialParsAreAsDesigned() {
        val expected = listOf(1, 2, 2, 3, 3)
        for (i in 1..Tutorials.count) {
            val l = Tutorials.level(i)
            assertEquals("tutorial $i par", expected[i - 1], l.par)
            assertFalse("tutorial $i must not start solved", Tracer.connects(l.cells, l.size, Tracer.findStart(l.cells)))
            // Replaying the stored solution must solve it.
            val c = l.copyCells()
            for (m in l.solution) {
                assertTrue(Rules.isLegal(c, l.size, m))
                Rules.apply(c, m)
            }
            val tr = Tracer.trace(c, l.size)
            assertTrue("tutorial $i solution works", tr.success)
        }
    }

    @Test
    fun traceCollectsGemsAndReportsRoute() {
        val l = Tutorials.level(2)
        val c = l.copyCells()
        for (m in l.solution) Rules.apply(c, m)
        val tr = Tracer.trace(c, l.size)
        assertTrue(tr.success)
        assertEquals(Tile.START, Tile.kind(c[tr.route.first().cell]))
        assertEquals(Tile.GOAL, Tile.kind(c[tr.route.last().cell]))
        assertEquals(1, tr.gems.size)
    }

    @Test
    fun crossLetsPathCrossItself() {
        // Launcher goes east into a loop that passes the centre-left cross twice.
        val loop = Tutorials.parse(
            listOf(
                "#f bf cf #f",
                "SE +f df #f",
                "#f Vf #f #f",
                "#f GN #f #f",
            )
        )
        val n = loop.first
        // (1,0)E -> (1,1)+ straight E -> (1,2) d: W-N, exits N -> (0,2) c: S-W exits W -> (0,1) b: E-S exits S
        // -> (1,1)+ straight S -> (2,1) V -> (3,1) goal opening N.
        assertTrue(Tracer.trace(loop.second, n).success)
    }

    @Test
    fun portalTeleports() {
        val n = 4
        val cells = IntArray(16) { Tile.make(Tile.BLOCK, fixed = true) }
        cells[0] = Tile.make(Tile.START, dir = Dir.E, fixed = true)
        cells[1] = Tile.make(Tile.PORTAL, fixed = true)
        cells[14] = Tile.make(Tile.PORTAL, fixed = true)
        cells[15] = Tile.make(Tile.GOAL, dir = Dir.W, fixed = true)
        val tr = Tracer.trace(cells, n)
        assertTrue(tr.success)
        assertEquals(14, tr.route[1].teleportTo)
    }

    @Test
    fun oneWayBlocksWrongDirection() {
        val n = 4
        val cells = IntArray(16) { Tile.make(Tile.BLOCK, fixed = true) }
        cells[0] = Tile.make(Tile.START, dir = Dir.E, fixed = true)
        cells[1] = Tile.make(Tile.ONEWAY, dir = Dir.E, fixed = true)
        cells[2] = Tile.make(Tile.GOAL, dir = Dir.W, fixed = true)
        assertTrue(Tracer.trace(cells, n).success)
        cells[1] = Tile.make(Tile.ONEWAY, dir = Dir.W, fixed = true)
        assertFalse(Tracer.trace(cells, n).success)
    }

    @Test
    fun glideSlidesUntilBlocked() {
        val n = 4
        val cells = IntArray(16) { Tile.EMPTY }
        cells[0] = Tile.make(Tile.H, glide = true)
        cells[3] = Tile.make(Tile.BLOCK, fixed = true)
        assertEquals(2, Rules.slideTarget(cells, n, 0, Dir.E))
        cells[0] = Tile.make(Tile.H)
        assertEquals(1, Rules.slideTarget(cells, n, 0, Dir.E))
    }

    @Test
    fun solverIsOptimalAgainstBruteForce() {
        // Iterative-deepening brute force on small random boards must agree with BFS par.
        val spec = TierSpec(
            name = "t", levels = 1..1, size = 4, pathLen = 3..6, empties = 2..3, fixedPathFrac = 0.3,
            decoys = 1..3, minPar = 1, scramble = 4..14, tries = 1, rotators = 0..1, glide = 0.3,
        )
        var checked = 0
        for (seed in 1L..400L) {
            val c = Generator.generate(spec, seed) ?: continue
            if (c.par > 7) continue
            val brute = (0..c.par).first { depth -> dfs(c.cells.copyOf(), c.size, depth) }
            assertEquals("seed $seed", c.par, brute)
            checked++
        }
        assertTrue("checked $checked", checked > 50)
    }

    private fun dfs(cells: IntArray, n: Int, depth: Int): Boolean {
        if (Tracer.connects(cells, n, Tracer.findStart(cells))) return true
        if (depth == 0) return false
        val buf = IntArray(Rules.maxMoves(n))
        val count = Rules.legalMoves(cells, n, buf)
        for (i in 0 until count) {
            Rules.apply(cells, buf[i])
            val ok = dfs(cells, n, depth - 1)
            Rules.applyInverse(cells, buf[i])
            if (ok) return true
        }
        return false
    }

    @Test
    fun unsolvableIsReported() {
        val n = 4
        val cells = IntArray(16) { Tile.make(Tile.BLOCK, fixed = true) }
        cells[0] = Tile.make(Tile.START, dir = Dir.E, fixed = true)
        cells[1] = Tile.EMPTY
        cells[2] = Tile.make(Tile.GOAL, dir = Dir.W, fixed = true)
        val out = Solver.solve(cells, n)
        assertNull(out.result)
        assertTrue(out.exhausted)
    }

    @Test
    fun codecRoundTrip() {
        val levels = (1..5).map { Tutorials.level(it) }
        val pack = LevelCodec.Pack(LevelCodec.encode(levels))
        assertEquals(5, pack.count)
        for (l in levels) {
            val r = pack.level(l.number)
            assertTrue(r.cells.contentEquals(l.cells))
            assertTrue(r.solution.contentEquals(l.solution))
            assertEquals(l.par, r.par)
            assertEquals(l.size, pack.sizeOf(l.number))
        }
    }

    @Test
    fun symmetryHashIsInvariant() {
        val l = Tutorials.level(4)
        val h = Symmetry.canonicalHash(l.cells, l.size)
        for (s in 0 until 8) assertEquals(h, Symmetry.canonicalHash(Symmetry.transform(l.cells, l.size, s), l.size))
        // And a transformed board is still solvable in the same number of moves.
        val t = Symmetry.transform(l.cells, l.size, 5)
        assertEquals(l.par, Solver.solveOrNull(t, l.size)!!.par)
    }

    @Test
    fun generatorProducesVerifiedMechanics() {
        val specs = listOf(
            TierSpec("cross", 1..1, 4, 5..8, 2..2, 0.2, 2..4, minPar = 3, scramble = 20..60, cross = 1.0, require = Mechanic.CROSS),
            TierSpec("portal", 1..1, 5, 6..10, 2..3, 0.2, 3..5, minPar = 3, scramble = 30..80, portal = 1.0, require = Mechanic.PORTAL),
            TierSpec("rot", 1..1, 5, 6..10, 2..3, 0.2, 3..5, minPar = 3, scramble = 30..80, rotators = 1..2, require = Mechanic.ROTATOR),
            TierSpec("one", 1..1, 5, 6..10, 2..3, 0.2, 3..5, minPar = 3, scramble = 30..80, oneway = 1.0, require = Mechanic.ONEWAY),
            TierSpec("ice", 1..1, 5, 6..10, 2..3, 0.2, 3..5, minPar = 3, scramble = 30..80, glide = 1.0, require = Mechanic.GLIDE),
        )
        for (spec in specs) {
            var made = 0
            var seed = Random(spec.name.hashCode()).nextLong()
            repeat(80) {
                val c = Generator.generate(spec, seed++) ?: return@repeat
                assertTrue(spec.name, c.mechanics and spec.require != 0)
                val replay = c.cells.copyOf()
                for (m in c.solution) {
                    assertTrue(Rules.isLegal(replay, c.size, m))
                    Rules.apply(replay, m)
                }
                assertTrue(Tracer.trace(replay, c.size).success)
                made++
            }
            assertTrue("${spec.name} made=$made", made >= 5)
        }
    }
}
