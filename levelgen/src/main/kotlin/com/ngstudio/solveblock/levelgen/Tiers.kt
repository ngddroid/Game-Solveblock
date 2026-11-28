package com.ngstudio.solveblock.levelgen

import com.ngstudio.solveblock.engine.Mechanic
import com.ngstudio.solveblock.engine.TierSpec

/** The difficulty schedule for levels 6..10,000 (levels 1-5 are the hand-made tutorials). */
object Tiers {
    val main: List<TierSpec> = listOf(
        TierSpec(
            "warmup", 6..10, size = 4, pathLen = 3..5, empties = 2..3, fixedPathFrac = 0.45, decoys = 1..2,
            minPar = 3, scramble = 6..16, tries = 2, gems = 1..2, stateCap = 200_000,
        ),
        TierSpec(
            "easy", 11..30, size = 4, pathLen = 4..7, empties = 2..2, fixedPathFrac = 0.35, decoys = 2..3,
            minPar = 5, scramble = 15..45, tries = 2, gems = 1..3, stateCap = 300_000,
        ),
        TierSpec(
            "cross", 31..60, size = 4, pathLen = 5..8, empties = 2..2, fixedPathFrac = 0.3, decoys = 2..4,
            minPar = 7, scramble = 30..90, tries = 3, cross = 1.0, gems = 1..3, require = Mechanic.CROSS,
            stateCap = 400_000,
        ),
        TierSpec(
            "big", 61..120, size = 5, pathLen = 6..10, empties = 2..3, fixedPathFrac = 0.3, decoys = 3..6,
            minPar = 8, scramble = 40..140, tries = 3, cross = 0.3, gems = 1..3, stateCap = 700_000,
        ),
        TierSpec(
            "portal", 121..300, size = 5, pathLen = 7..12, empties = 2..2, fixedPathFrac = 0.25, decoys = 4..7,
            minPar = 11, scramble = 80..220, tries = 3, cross = 0.3, portal = 1.0, gems = 1..3,
            require = Mechanic.PORTAL, stateCap = 900_000,
        ),
        TierSpec(
            "rotator", 301..700, size = 6, pathLen = 9..14, empties = 2..3, fixedPathFrac = 0.25, decoys = 5..9,
            minPar = 13, scramble = 120..320, tries = 2, cross = 0.3, portal = 0.3, rotators = 1..2, gems = 2..3,
            require = Mechanic.ROTATOR, stateCap = 800_000,
        ),
        TierSpec(
            "oneway", 701..2000, size = 6, pathLen = 10..15, empties = 1..2, fixedPathFrac = 0.22, decoys = 6..9,
            minPar = 15, maxPar = 36, scramble = 200..450, tries = 3, cross = 0.3, portal = 0.3, rotators = 0..1, oneway = 1.0,
            gems = 2..3, require = Mechanic.ONEWAY, stateCap = 900_000,
        ),
        TierSpec(
            "glide", 2001..5000, size = 6, pathLen = 11..16, empties = 1..2, fixedPathFrac = 0.2, decoys = 6..10,
            minPar = 17, maxPar = 40, scramble = 250..550, tries = 3, cross = 0.35, portal = 0.35, rotators = 0..2, oneway = 0.5,
            glide = 1.0, gems = 2..3, require = Mechanic.GLIDE, stateCap = 1_000_000,
        ),
        TierSpec(
            "master", 5001..10000, size = 6, pathLen = 12..18, empties = 1..1, fixedPathFrac = 0.15, decoys = 6..9,
            minPar = 20, maxPar = 45, scramble = 300..700, tries = 3, cross = 0.6, portal = 0.6, rotators = 1..3, oneway = 0.6,
            glide = 0.6, gems = 2..3, require = Mechanic.ROTATOR, stateCap = 1_200_000,
        ),
    )

    /** Daily challenges: medium-hard 5×5 / 6×6 boards with a mix of mechanics. */
    val daily: List<TierSpec> = listOf(
        TierSpec(
            "daily5", 1..1000, size = 5, pathLen = 7..12, empties = 2..2, fixedPathFrac = 0.25, decoys = 4..7,
            minPar = 10, scramble = 80..240, tries = 3, cross = 0.4, portal = 0.4, rotators = 0..1, oneway = 0.3,
            glide = 0.2, gems = 3..3, stateCap = 900_000,
        ),
        TierSpec(
            "daily6", 1001..2000, size = 6, pathLen = 9..14, empties = 2..3, fixedPathFrac = 0.22, decoys = 6..10,
            minPar = 12, scramble = 120..320, tries = 3, cross = 0.4, portal = 0.4, rotators = 0..2, oneway = 0.3,
            glide = 0.3, gems = 3..3, stateCap = 1_500_000,
        ),
    )
}
