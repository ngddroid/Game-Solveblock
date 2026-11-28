package com.ngstudio.solveblock.data

import com.ngstudio.solveblock.engine.Mechanic
import com.ngstudio.solveblock.render.Themes

enum class ItemType { BALL, BOARD, TRAIL }

class ShopItem(val id: String, val type: ItemType, val name: String, val price: Int)

object Catalog {
    val balls = Themes.balls.map { ShopItem(it.id, ItemType.BALL, it.name, it.price) }
    val boards = Themes.boards.map { ShopItem(it.id, ItemType.BOARD, it.name, it.price) }
    val trails = Themes.trails.map { ShopItem(it.id, ItemType.TRAIL, it.name, it.price) }
    val all = balls + boards + trails

    fun owned(state: PlayerState, item: ShopItem) = item.price == 0 || when (item.type) {
        ItemType.BALL -> item.id in state.ownedBalls
        ItemType.BOARD -> item.id in state.ownedBoards
        ItemType.TRAIL -> item.id in state.ownedTrails
    }

    fun equipped(state: PlayerState, item: ShopItem) = when (item.type) {
        ItemType.BALL -> state.ball == item.id
        ItemType.BOARD -> state.board == item.id
        ItemType.TRAIL -> state.trail == item.id
    }
}

/** Reward rules in one place. */
object Economy {
    const val HINT_COST = 30
    const val DAILY_REWARD = 100
    const val AD_COINS = 50

    fun stars(moves: Int, par: Int): Int = when {
        moves <= par -> 3
        moves <= par + maxOf(2, (par + 1) / 2) -> 2
        else -> 1
    }

    fun clearCoins(stars: Int, previousStars: Int): Int =
        if (previousStars == 0) 10 + 5 * stars else maxOf(0, stars - previousStars) * 5

    fun chestCoins(level: Int): Int = if (level % 10 == 0) 50 + ((level / 10) % 6) * 10 else 0

    fun dailyCoins(streak: Int) = DAILY_REWARD + minOf(streak * 10, 100)

    /** Lucky wheel segments: label, coins, hints, weight. */
    data class WheelPrize(val label: String, val coins: Int, val hints: Int, val weight: Int, val color: Long)

    val wheel = listOf(
        WheelPrize("20", 20, 0, 24, 0xFFFFB347),
        WheelPrize("50", 50, 0, 20, 0xFF6FD3FF),
        WheelPrize("HINT", 0, 1, 14, 0xFF8DEB6F),
        WheelPrize("100", 100, 0, 14, 0xFFFF7FB5),
        WheelPrize("30", 30, 0, 12, 0xFFC79BFF),
        WheelPrize("200", 200, 0, 7, 0xFFFFD34D),
        WheelPrize("2 HINTS", 0, 2, 6, 0xFF7ED8FF),
        WheelPrize("300", 300, 0, 3, 0xFFFF8A78),
    )
}

/** Names for every 500-level world, shown in level-select headers. */
object Worlds {
    private val names = listOf(
        "Cloud Isle", "Meadow", "Harbor", "Canyon", "Frost Peak", "Jungle Ruins", "Neon City", "Jade Temple",
        "Desert Sun", "Deep Space", "Volcano", "Crystal Cave", "Sky Garden", "Clockwork", "Coral Reef",
        "Moonbase", "Lava Lake", "Aurora", "Galaxy Core", "Grandmaster",
    )

    fun of(level: Int) = names[((level - 1) / 500).coerceIn(0, names.size - 1)]
    fun chapterOf(level: Int) = (level - 1) / LEVELS_PER_CHAPTER + 1
}

/** One-time intro cards for each special mechanic. */
object MechanicIntro {
    data class Info(val flag: Int, val title: String, val text: String)

    val all = listOf(
        Info(Mechanic.GEM, "Gems", "Gems ride on tiles. Roll the marble over them for bonus coins on your first clear."),
        Info(Mechanic.CROSS, "Cross Tile", "The marble rolls straight through a cross — your path can cross itself!"),
        Info(Mechanic.PORTAL, "Portals", "Roll into one portal and pop out of its twin, still heading the same way."),
        Info(Mechanic.ROTATOR, "Rotators", "Tap a rotator disk to turn its groove 90°. Each turn counts as a move."),
        Info(Mechanic.ONEWAY, "One-Way Gates", "The marble may only pass in the direction of the arrows."),
        Info(Mechanic.GLIDE, "Ice Tiles", "Ice tiles glide until they hit something. Plan where they'll stop!"),
    )

    fun firstUnseen(levelMechanics: Int, seen: Int): Info? = all.firstOrNull { levelMechanics and it.flag != 0 && seen and it.flag == 0 }
}

/** Achievements with progress derived from saved stats. */
object Achievements {
    enum class Metric { SOLVED, PERFECT, GEMS, DAILY_TOTAL, DAILY_STREAK, LOGIN_DAYS, PURCHASES, OWNED, HINTS, NO_HINT, MECHANIC, ALL_BALLS }

    data class Def(val id: String, val title: String, val desc: String, val metric: Metric, val target: Int, val reward: Int, val mechanic: Int = 0)

    val all = listOf(
        Def("solve1", "First Roll", "Solve your first level", Metric.SOLVED, 1, 50),
        Def("solve10", "Warming Up", "Solve 10 levels", Metric.SOLVED, 10, 100),
        Def("solve50", "Puzzler", "Solve 50 levels", Metric.SOLVED, 50, 200),
        Def("solve100", "Century", "Solve 100 levels", Metric.SOLVED, 100, 300),
        Def("solve250", "Path Finder", "Solve 250 levels", Metric.SOLVED, 250, 400),
        Def("solve500", "Groove Master", "Solve 500 levels", Metric.SOLVED, 500, 600),
        Def("solve1000", "Thousand Rolls", "Solve 1,000 levels", Metric.SOLVED, 1000, 1000),
        Def("solve2500", "Legend", "Solve 2,500 levels", Metric.SOLVED, 2500, 1500),
        Def("solve5000", "Grandmaster", "Solve 5,000 levels", Metric.SOLVED, 5000, 2500),
        Def("solve10000", "Ten Thousand", "Solve every level", Metric.SOLVED, 10000, 5000),
        Def("perfect10", "Perfectionist I", "Earn 3 stars on 10 levels", Metric.PERFECT, 10, 100),
        Def("perfect100", "Perfectionist II", "Earn 3 stars on 100 levels", Metric.PERFECT, 100, 400),
        Def("perfect500", "Perfectionist III", "Earn 3 stars on 500 levels", Metric.PERFECT, 500, 1000),
        Def("gems25", "Gem Hunter", "Collect 25 gems", Metric.GEMS, 25, 100),
        Def("gems250", "Gem Collector", "Collect 250 gems", Metric.GEMS, 250, 400),
        Def("gems1000", "Gem Hoarder", "Collect 1,000 gems", Metric.GEMS, 1000, 1000),
        Def("daily1", "Daily Starter", "Finish a daily challenge", Metric.DAILY_TOTAL, 1, 100),
        Def("streak7", "Daily Habit", "Reach a 7-day daily streak", Metric.DAILY_STREAK, 7, 400),
        Def("daily30", "Daily Devotee", "Finish 30 daily challenges", Metric.DAILY_TOTAL, 30, 1000),
        Def("login7", "Loyal Player", "Claim 7 login rewards", Metric.LOGIN_DAYS, 7, 200),
        Def("buy1", "Shopper", "Buy something in the shop", Metric.PURCHASES, 1, 100),
        Def("own10", "Collector", "Own 10 shop items", Metric.OWNED, 10, 500),
        Def("allballs", "Fashionista", "Own every ball", Metric.ALL_BALLS, 12, 2000),
        Def("hint1", "Bright Idea", "Use a hint", Metric.HINTS, 1, 50),
        Def("nohint50", "Self Made", "Solve 50 levels without hints", Metric.NO_HINT, 50, 300),
        Def("cross", "Cross Roads", "Meet the cross tile", Metric.MECHANIC, 1, 100, Mechanic.CROSS),
        Def("portal", "Portal Jumper", "Meet the portals", Metric.MECHANIC, 1, 150, Mechanic.PORTAL),
        Def("rotator", "Spin Doctor", "Meet the rotators", Metric.MECHANIC, 1, 200, Mechanic.ROTATOR),
        Def("oneway", "One-Way Ticket", "Meet the one-way gates", Metric.MECHANIC, 1, 250, Mechanic.ONEWAY),
        Def("glide", "On Thin Ice", "Meet the ice tiles", Metric.MECHANIC, 1, 300, Mechanic.GLIDE),
    )

    fun progress(d: Def, p: PlayerState, solved: Int, perfect: Int): Int = when (d.metric) {
        Metric.SOLVED -> solved
        Metric.PERFECT -> perfect
        Metric.GEMS -> p.gemsTotal
        Metric.DAILY_TOTAL -> p.dailyTotal
        Metric.DAILY_STREAK -> p.dailyStreak
        Metric.LOGIN_DAYS -> p.loginDays
        Metric.PURCHASES -> p.purchases
        Metric.OWNED -> p.ownedCount
        Metric.HINTS -> p.hintsUsed
        Metric.NO_HINT -> p.noHintSolves
        Metric.MECHANIC -> if (p.seenMechanics and d.mechanic != 0) 1 else 0
        Metric.ALL_BALLS -> p.ownedBalls.size
    }.coerceAtMost(d.target)

    fun claimableCount(p: PlayerState, solved: Int, perfect: Int) =
        all.count { it.id !in p.claimed && progress(it, p, solved, perfect) >= it.target }
}
