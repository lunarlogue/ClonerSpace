package app.clonespace.container.container

data class CloneRecord(
    val id: String,
    val label: String,
    val sourcePackage: String,
    val slotIndex: Int,
    val dataPath: String,
    val createdAtMs: Long,
    val lastLaunchedMs: Long = 0L,
    val isAntiCheatSensitive: Boolean = false
)

data class CloneSeed(
    val label: String,
    val sourcePackage: String,
    val slotIndex: Int
)

object AntiCheatRegistry {
    private val sensitiveKeywords = listOf(
        "roblox",
        "genshin",
        "pubg",
        "callofduty",
        "freefire",
        "fortnite",
        "valorant",
        "supercell",
        "brawlstars",
        "honkai"
    )

    fun isSensitive(packageName: String, label: String): Boolean {
        val hay = "$packageName $label".lowercase()
        return sensitiveKeywords.any { hay.contains(it) }
    }
}
