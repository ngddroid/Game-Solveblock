package com.ngstudio.solveblock.render

/** Ambient particles drawn over a theme's background. */
enum class Ambient { DUST, POLLEN, SNOW, BUBBLES, NEON, FIREFLIES, STARS, EMBERS, CLOUDS }

enum class BallPattern { NONE, SWIRL, STRIPES, SPECKLE, CRACKS, STARS, GRID, PRISM, CRYSTAL }

enum class BallFinish { GLASS, METAL, SOLID, GLOW }

enum class TrailKind { NONE, SPARKLE, BUBBLES, FIRE, RAINBOW, STARDUST }

private fun c(hex: Long) = hex.toInt()

class BoardTheme(
    val id: String,
    val name: String,
    val price: Int,
    val bgTop: Int,
    val bgBottom: Int,
    val bgGlow: Int,
    val ambient: Ambient,
    val frame: MaterialSpec,
    val well: MaterialSpec,
    val tile: MaterialSpec,
    val stone: MaterialSpec,
    val ice: MaterialSpec,
    val metalLight: Int,
    val metalMid: Int,
    val metalDark: Int,
    val grooveShadow: Int,
    val goal: Int,
    val goalDark: Int,
    val glow: Int,
    val portalA: Int = c(0xFFB06CFF),
    val portalB: Int = c(0xFFFF9A3C),
    /** Optional custom colours for grooves in movable tiles (0 = derive from the tile material). */
    val channelLight: Int = 0,
    val channelMid: Int = 0,
    val channelDark: Int = 0,
    /** Optional custom colours for grooves in fixed tiles (0 = polished chrome). */
    val fixedLight: Int = 0,
    val fixedMid: Int = 0,
    val fixedDark: Int = 0,
)

class BallSkin(
    val id: String,
    val name: String,
    val price: Int,
    val light: Int,
    val base: Int,
    val dark: Int,
    val pattern: BallPattern,
    val accent: Int,
    val finish: BallFinish,
)

class TrailStyle(val id: String, val name: String, val price: Int, val kind: TrailKind, val color: Int)

object Themes {
    val boards: List<BoardTheme> = listOf(
        BoardTheme(
            id = "royal", name = "Royal Sky", price = 0,
            bgTop = c(0xFF5FC4FF), bgBottom = c(0xFF2630A3), bgGlow = c(0xFFFFFFFF), ambient = Ambient.CLOUDS,
            frame = MaterialSpec(Material.CERAMIC, c(0xFF4457D8), c(0xFF26329A), c(0xFF121A5C)),
            well = MaterialSpec(Material.FELT, c(0xFF1E2A78), c(0xFF141D58), c(0xFF0A1036)),
            tile = MaterialSpec(Material.CERAMIC, c(0xFFFFFFFF), c(0xFFEDF3FF), c(0xFFC3D2F0)),
            stone = MaterialSpec(Material.MARBLE, c(0xFFC2A8FF), c(0xFF8460EA), c(0xFF40239C), accent = c(0xFFE8DCFF)),
            ice = MaterialSpec(Material.ICE, c(0xFFF4FCFF), c(0xFFBDE6F7), c(0xFF6AB2D4)),
            metalLight = c(0xFFFFF8C4), metalMid = c(0xFFFFD23A), metalDark = c(0xFFEBA000),
            grooveShadow = c(0xFF0B44C8), goal = c(0xFF2EE59D), goalDark = c(0xFF0B5E3B), glow = c(0xFFB8F2FF),
            channelLight = c(0xFFC4F0FF), channelMid = c(0xFF2FA6FF), channelDark = c(0xFF0A66F5),
            fixedLight = c(0xFFFFFBDC), fixedMid = c(0xFFFFCC33), fixedDark = c(0xFFD48600),
        ),
        BoardTheme(
            id = "workshop", name = "Golden Workshop", price = 1000,
            bgTop = c(0xFF3B2414), bgBottom = c(0xFF120904), bgGlow = c(0xFFFFB45A), ambient = Ambient.DUST,
            frame = MaterialSpec(Material.WOOD_SOFT, c(0xFF9A6036), c(0xFF5E331B), c(0xFF2A140A)),
            well = MaterialSpec(Material.FELT, c(0xFF3A281C), c(0xFF261810), c(0xFF120A06)),
            tile = MaterialSpec(Material.WOOD, c(0xFFFBE0AE), c(0xFFEBB872), c(0xFFB0753A)),
            stone = MaterialSpec(Material.METAL, c(0xFFA9B3BE), c(0xFF6E7985), c(0xFF39414B)),
            ice = MaterialSpec(Material.ICE, c(0xFFF4FCFF), c(0xFFBDE6F7), c(0xFF6AB2D4)),
            metalLight = c(0xFFFFEDB3), metalMid = c(0xFFCDA24A), metalDark = c(0xFF6A4510),
            grooveShadow = c(0xFF1E0E04), goal = c(0xFF2EE59D), goalDark = c(0xFF0B5E3B), glow = c(0xFFFFE08A),
        ),
        BoardTheme(
            id = "maple", name = "Maple Daylight", price = 1200,
            bgTop = c(0xFFFFE3B0), bgBottom = c(0xFFD9823C), bgGlow = c(0xFFFFFBEA), ambient = Ambient.POLLEN,
            frame = MaterialSpec(Material.WOOD, c(0xFFEAC48E), c(0xFFC48E52), c(0xFF83552A)),
            well = MaterialSpec(Material.FELT, c(0xFF6E8A44), c(0xFF4F6A2E), c(0xFF2C3E1A)),
            tile = MaterialSpec(Material.WOOD, c(0xFFFFF4DE), c(0xFFF3D9A8), c(0xFFC79C62)),
            stone = MaterialSpec(Material.MARBLE, c(0xFFFFFFFF), c(0xFFE6E1D7), c(0xFFB5AC9D), accent = c(0xFF9A8F80)),
            ice = MaterialSpec(Material.ICE, c(0xFFF7FDFF), c(0xFFC8ECFA), c(0xFF7CC0DE)),
            metalLight = c(0xFFFFDCC0), metalMid = c(0xFFD07A45), metalDark = c(0xFF6E3214),
            grooveShadow = c(0xFF4A2A10), goal = c(0xFF36C3FF), goalDark = c(0xFF0E4E7A), glow = c(0xFFFFFFFF),
        ),
        BoardTheme(
            id = "frost", name = "Frozen Lake", price = 1800,
            bgTop = c(0xFF234870), bgBottom = c(0xFF081322), bgGlow = c(0xFF8FE3FF), ambient = Ambient.SNOW,
            frame = MaterialSpec(Material.ICE, c(0xFFD4F1FF), c(0xFF7FB8D9), c(0xFF34688E)),
            well = MaterialSpec(Material.ICE, c(0xFF3A6E94), c(0xFF1E4466), c(0xFF0B2036)),
            tile = MaterialSpec(Material.ICE, c(0xFFFFFFFF), c(0xFFDDF3FF), c(0xFF94CCEA)),
            stone = MaterialSpec(Material.STONE, c(0xFFB0C6D6), c(0xFF6E8799), c(0xFF34485A)),
            ice = MaterialSpec(Material.ICE, c(0xFFE0FFFF), c(0xFF8EE6F5), c(0xFF2EA7C8)),
            metalLight = c(0xFFFFFFFF), metalMid = c(0xFFB8C8D6), metalDark = c(0xFF4E6070),
            grooveShadow = c(0xFF0C2238), goal = c(0xFF6CF3FF), goalDark = c(0xFF0E5068), glow = c(0xFFCFF8FF),
        ),
        BoardTheme(
            id = "candy", name = "Candy Land", price = 2500,
            bgTop = c(0xFFFFA6CC), bgBottom = c(0xFF9C3C88), bgGlow = c(0xFFFFE6F3), ambient = Ambient.BUBBLES,
            frame = MaterialSpec(Material.CANDY, c(0xFFFFC6E0), c(0xFFFF7FB5), c(0xFFB8407A)),
            well = MaterialSpec(Material.CANDY, c(0xFF8E3C6E), c(0xFF6A2450), c(0xFF3E102C)),
            tile = MaterialSpec(Material.CANDY, c(0xFFEFFFF8), c(0xFFAEF0DA), c(0xFF52BE98)),
            stone = MaterialSpec(Material.CANDY, c(0xFFAA7252), c(0xFF6E3E24), c(0xFF3A1D0D)),
            ice = MaterialSpec(Material.ICE, c(0xFFFFFFFF), c(0xFFD7F2FF), c(0xFF86C6EA)),
            metalLight = c(0xFFFFF6C0), metalMid = c(0xFFFFC94A), metalDark = c(0xFFB06A0A),
            grooveShadow = c(0xFF5A1A40), goal = c(0xFFFF5EA8), goalDark = c(0xFF7A0E48), glow = c(0xFFFFFFFF),
        ),
        BoardTheme(
            id = "neon", name = "Neon Grid", price = 3500,
            bgTop = c(0xFF1A0838), bgBottom = c(0xFF04010C), bgGlow = c(0xFFFF2BD6), ambient = Ambient.NEON,
            frame = MaterialSpec(Material.NEON, c(0xFF44347A), c(0xFF221848), c(0xFF0A0620), accent = c(0xFFFF2BD6)),
            well = MaterialSpec(Material.NEON, c(0xFF1C1440), c(0xFF0E0A24), c(0xFF05030F), accent = c(0xFF00E5FF)),
            tile = MaterialSpec(Material.NEON, c(0xFF4A3E96), c(0xFF2C2468), c(0xFF140F36), accent = c(0xFF00E5FF)),
            stone = MaterialSpec(Material.NEON, c(0xFF30303F), c(0xFF1C1C28), c(0xFF0A0A12), accent = c(0xFFFF2BD6)),
            ice = MaterialSpec(Material.ICE, c(0xFFB8FFFF), c(0xFF4FD8F0), c(0xFF0E6A88)),
            metalLight = c(0xFFC8FFFF), metalMid = c(0xFF00D5F0), metalDark = c(0xFF00566A),
            grooveShadow = c(0xFF02010A), goal = c(0xFFFF2BD6), goalDark = c(0xFF5A0A4C), glow = c(0xFF00E5FF),
        ),
        BoardTheme(
            id = "jade", name = "Jade Temple", price = 4500,
            bgTop = c(0xFF114432), bgBottom = c(0xFF02110A), bgGlow = c(0xFF7CFFB2), ambient = Ambient.FIREFLIES,
            frame = MaterialSpec(Material.WOOD, c(0xFF9A4632), c(0xFF5E2218), c(0xFF2A0C06)),
            well = MaterialSpec(Material.MARBLE, c(0xFF2A4A3A), c(0xFF1A3226), c(0xFF0A1A12), accent = c(0xFF5E8E6E)),
            tile = MaterialSpec(Material.MARBLE, c(0xFFCDF7DC), c(0xFF74CE98), c(0xFF2C7A4C), accent = c(0xFFEFFFF4)),
            stone = MaterialSpec(Material.STONE, c(0xFFEBD6A4), c(0xFFB89A62), c(0xFF6E5228)),
            ice = MaterialSpec(Material.ICE, c(0xFFF2FFFC), c(0xFFB0F0E0), c(0xFF4AB8A0)),
            metalLight = c(0xFFFFF2B8), metalMid = c(0xFFD8A838), metalDark = c(0xFF6E500C),
            grooveShadow = c(0xFF041A10), goal = c(0xFFFFD34D), goalDark = c(0xFF7A5A08), glow = c(0xFFB8FFD0),
        ),
        BoardTheme(
            id = "space", name = "Deep Space", price = 6000,
            bgTop = c(0xFF1C0C3E), bgBottom = c(0xFF02010A), bgGlow = c(0xFF7A5CFF), ambient = Ambient.STARS,
            frame = MaterialSpec(Material.METAL, c(0xFFD0D4E0), c(0xFF7A8090), c(0xFF2A2E3C)),
            well = MaterialSpec(Material.NEBULA, c(0xFF3E1E70), c(0xFF1A0A3A), c(0xFF040210), accent = c(0xFFFF6AD5)),
            tile = MaterialSpec(Material.MARBLE, c(0xFFF1EFF8), c(0xFFBDB8D2), c(0xFF6A668A), accent = c(0xFFFFFFFF)),
            stone = MaterialSpec(Material.BASALT, c(0xFF5E5E74), c(0xFF30303F), c(0xFF111118), accent = c(0xFF8A6CFF)),
            ice = MaterialSpec(Material.ICE, c(0xFFF0F6FF), c(0xFFB8CCFF), c(0xFF5A78D8)),
            metalLight = c(0xFFEEF4FF), metalMid = c(0xFF8FA8FF), metalDark = c(0xFF33428E),
            grooveShadow = c(0xFF06041A), goal = c(0xFF8A6CFF), goalDark = c(0xFF240E6E), glow = c(0xFFD0C4FF),
        ),
        BoardTheme(
            id = "volcano", name = "Volcano Forge", price = 8000,
            bgTop = c(0xFF4A0E04), bgBottom = c(0xFF0A0201), bgGlow = c(0xFFFF6A1A), ambient = Ambient.EMBERS,
            frame = MaterialSpec(Material.BASALT, c(0xFF5E4E48), c(0xFF2E2420), c(0xFF100A08), accent = c(0xFFFF5A10)),
            well = MaterialSpec(Material.BASALT, c(0xFF2E1C16), c(0xFF170C08), c(0xFF050201), accent = c(0xFFFF3A00)),
            tile = MaterialSpec(Material.WOOD, c(0xFFF0A878), c(0xFFBE6036), c(0xFF6A2810)),
            stone = MaterialSpec(Material.BASALT, c(0xFF4E423E), c(0xFF2A2220), c(0xFF0E0A08), accent = c(0xFFFF6A1A)),
            ice = MaterialSpec(Material.ICE, c(0xFFFFF6EE), c(0xFFFFD2B8), c(0xFFE08A60)),
            metalLight = c(0xFFFFD898), metalMid = c(0xFFE0782A), metalDark = c(0xFF6E2406),
            grooveShadow = c(0xFF120402), goal = c(0xFFFFB000), goalDark = c(0xFF7A2A00), glow = c(0xFFFFD08A),
        ),
    )

    val balls: List<BallSkin> = listOf(
        BallSkin("steel", "Steel", 0, c(0xFFFFFFFF), c(0xFFA7B0BA), c(0xFF2E333B), BallPattern.NONE, 0, BallFinish.METAL),
        BallSkin("aqua", "Aqua Marble", 0, c(0xFFD8F4FF), c(0xFF3FA9F5), c(0xFF0B3D7A), BallPattern.SWIRL, c(0xFFFFFFFF), BallFinish.GLASS),
        BallSkin("ruby", "Ruby", 0, c(0xFFFFD0D0), c(0xFFE0243A), c(0xFF5A0410), BallPattern.SWIRL, c(0xFFFFD36A), BallFinish.GLASS),
        BallSkin("emerald", "Emerald", 600, c(0xFFD8FFE8), c(0xFF19B864), c(0xFF033E1E), BallPattern.SWIRL, c(0xFFE8FFF2), BallFinish.GLASS),
        BallSkin("gold", "Sun Gold", 1500, c(0xFFFFF6C8), c(0xFFF2B630), c(0xFF6A4204), BallPattern.NONE, 0, BallFinish.METAL),
        BallSkin("moon", "Moon Rock", 900, c(0xFFF0F0F0), c(0xFFA8A8AE), c(0xFF4A4A52), BallPattern.SPECKLE, c(0xFF5E5E66), BallFinish.SOLID),
        BallSkin("frost", "Frost", 1200, c(0xFFFFFFFF), c(0xFFBCEBFF), c(0xFF3C8EBA), BallPattern.CRYSTAL, c(0xFFFFFFFF), BallFinish.GLASS),
        BallSkin("candy", "Candy Swirl", 1200, c(0xFFFFFFFF), c(0xFFFF7FB5), c(0xFFA0285E), BallPattern.STRIPES, c(0xFFFFFFFF), BallFinish.SOLID),
        BallSkin("lava", "Lava Core", 2500, c(0xFF8A5A48), c(0xFF3A2420), c(0xFF120806), BallPattern.CRACKS, c(0xFFFF7A1A), BallFinish.GLOW),
        BallSkin("galaxy", "Galaxy", 3500, c(0xFFC8A8FF), c(0xFF4A1E9E), c(0xFF0C0428), BallPattern.STARS, c(0xFFFF8AE8), BallFinish.GLOW),
        BallSkin("neon", "Neon Pulse", 3000, c(0xFF6AF0FF), c(0xFF0E1A3A), c(0xFF02040E), BallPattern.GRID, c(0xFF00F0FF), BallFinish.GLOW),
        BallSkin("prism", "Rainbow Prism", 5000, c(0xFFFFFFFF), c(0xFFE8E8FF), c(0xFF6A6A9A), BallPattern.PRISM, 0, BallFinish.GLASS),
    )

    val trails: List<TrailStyle> = listOf(
        TrailStyle("none", "No Trail", 0, TrailKind.NONE, 0),
        TrailStyle("sparkle", "Sparkle", 800, TrailKind.SPARKLE, c(0xFFFFF2A8)),
        TrailStyle("bubbles", "Bubbles", 1200, TrailKind.BUBBLES, c(0xFFB8F0FF)),
        TrailStyle("fire", "Fire", 2000, TrailKind.FIRE, c(0xFFFF7A1A)),
        TrailStyle("rainbow", "Rainbow", 3000, TrailKind.RAINBOW, c(0xFFFFFFFF)),
        TrailStyle("stardust", "Stardust", 4000, TrailKind.STARDUST, c(0xFFFFD34D)),
    )

    fun board(id: String) = boards.firstOrNull { it.id == id } ?: boards.first()
    fun ball(id: String) = balls.firstOrNull { it.id == id } ?: balls.first()
    fun trail(id: String) = trails.firstOrNull { it.id == id } ?: trails.first()
}
