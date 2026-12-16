package id.allonline.prematch

enum class Tier(val label: String) {
    Warrior("Warrior"),
    Elite("Elite"),
    Master("Master"),
    Grandmaster("Grandmaster"),
    EpicPlus("Epic+")
}

fun tierFromLabel(label: String?): Tier =
    Tier.values().firstOrNull { it.label == label } ?: Tier.Warrior

/** Tier diturunkan dari skor skill 1–100. */
fun tierForSkill(skill: Int): Tier = when {
    skill < 20 -> Tier.Warrior
    skill < 40 -> Tier.Elite
    skill < 60 -> Tier.Master
    skill < 80 -> Tier.Grandmaster
    else -> Tier.EpicPlus
}

object Genres {
    const val ALL = "Semua Game Online"
    val list = listOf(
        "MOBA Online",
        "Shooter Online",
        "Battle Royale Online",
        "Strategy/RPG Online"
    )
}

data class Opponent(
    val id: String,
    val name: String,
    val gameTitle: String,
    val onlineGenre: String,
    val isBot: Boolean,
    val level: Int,
    val skillScore: Int,
    val isNewPlayer: Boolean,
    val tier: Tier,
    val notes: String = "",
    val createdAt: Long = 0L
)

data class PlayerProfile(
    val playerLevel: Int = 40,
    val playerSkillScore: Int = 55,
    val preMatchActive: Boolean = false,
    val lockedId: String? = null
) {
    val playerTier: Tier get() = tierForSkill(playerSkillScore)
}

data class MatchLog(
    val id: String,
    val opponentId: String,
    val opponentName: String,
    val gameTitle: String,
    val result: String,
    val notes: String,
    val createdAt: Long
)

enum class Comparison(val label: String) {
    LOWER("Di bawah Anda"),
    EQUAL("Setara"),
    HIGHER("Di atas Anda")
}

fun compareTo(value: Int, mine: Int): Comparison = when {
    value < mine -> Comparison.LOWER
    value == mine -> Comparison.EQUAL
    else -> Comparison.HIGHER
}

object SampleData {
    private fun o(
        n: Int, name: String, game: String, genre: String,
        bot: Boolean, level: Int, skill: Int, newPlayer: Boolean = false
    ) = Opponent(
        id = "s" + n.toString().padStart(2, '0'),
        name = name, gameTitle = game, onlineGenre = genre, isBot = bot,
        level = level, skillScore = skill, isNewPlayer = newPlayer,
        tier = tierForSkill(skill), notes = "", createdAt = 1_700_000_000_000L + n
    )

    val opponents = listOf(
        o(1, "Bot Rookie", "Mobile Legends", "MOBA Online", true, 10, 15),
        o(2, "Bot Standar", "Mobile Legends", "MOBA Online", true, 30, 40),
        o(3, "NoobMaster69", "Mobile Legends", "MOBA Online", false, 12, 18, true),
        o(4, "RajaLane", "Mobile Legends", "MOBA Online", false, 55, 78),
        o(5, "Bot Latihan", "PUBG Mobile", "Battle Royale Online", true, 12, 20),
        o(6, "SniperPro", "PUBG Mobile", "Battle Royale Online", false, 60, 85),
        o(7, "Pemula_Baru", "PUBG Mobile", "Battle Royale Online", false, 5, 10, true),
        o(8, "Bot Sedang", "Free Fire", "Battle Royale Online", true, 35, 45),
        o(9, "FF_Santai", "Free Fire", "Battle Royale Online", false, 25, 35),
        o(10, "Bot Recruit", "Call of Duty Mobile", "Shooter Online", true, 8, 14),
        o(11, "HeadshotKing", "Call of Duty Mobile", "Shooter Online", false, 70, 92),
        o(12, "Bot Kartu", "Clash Royale", "Strategy/RPG Online", true, 6, 20),
        o(13, "DeckNewbie", "Clash Royale", "Strategy/RPG Online", false, 4, 12, true),
        o(14, "Bot Penjelajah", "Genshin Impact", "Strategy/RPG Online", true, 15, 25),
        o(15, "Veteran RPG", "Genshin Impact", "Strategy/RPG Online", false, 58, 66)
    )
}
