package app.clonespace.container.container

data class CloneRecord(
    val id: String,
    val label: String,
    val sourcePackage: String,
    val userId: Int,
    val installedInEngine: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastLaunchedMs: Long = 0L,
    val isAntiCheatSensitive: Boolean = false
)

data class CloneSeed(
    val label: String,
    val sourcePackage: String,
    val userId: Int
)

data class CloneOpResult(
    val success: Boolean,
    val message: String,
    val record: CloneRecord? = null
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
