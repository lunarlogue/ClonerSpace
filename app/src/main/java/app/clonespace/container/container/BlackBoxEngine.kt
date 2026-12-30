package app.clonespace.container.container

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.UserManager
import org.json.JSONArray
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.entity.pm.InstallResult
import java.io.File
import java.util.UUID

/**
 * Production wrapper around [BlackBoxCore] (FBlackBox / NewBlackbox Bcore).
 *
 * Each cloned instance maps to a BlackBox virtual userId (0, 1, 2, ...),
 * allowing multiple independent accounts of the same app to run alongside
 * the host device's original installation.
 *
 * Call install/clear/remove/launch methods on a background dispatcher (Dispatchers.IO)
 * because BlackBoxCore copies APK/native metadata and performs Binder IPC.
 */
class BlackBoxEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val core: BlackBoxCore
        get() = BlackBoxCore.get()

    val configuredSeeds: List<CloneSeed> = listOf(
        CloneSeed(
            label = "Roblox Alt",
            sourcePackage = "com.roblox.client",
            userId = 0
        ),
        CloneSeed(
            label = "Roblox Alt",
            sourcePackage = "com.roblox.client",
            userId = 1
        )
    )

    fun loadClones(): List<CloneRecord> {
        val raw = prefs.getString(KEY_CLONES_JSON, null)
        val stored = if (raw.isNullOrBlank()) {
            // Seed records from the web workspace without blocking startup on APK cloning.
            val seeded = configuredSeeds.map { seed ->
                CloneRecord(
                    id = UUID.randomUUID().toString(),
                    label = seed.label,
                    sourcePackage = seed.sourcePackage,
                    userId = seed.userId,
                    installedInEngine = safeIsInstalled(seed.sourcePackage, seed.userId),
                    isAntiCheatSensitive = AntiCheatRegistry.isSensitive(seed.sourcePackage, seed.label)
                )
            }
            saveClones(seeded)
            seeded
        } else {
            parseClones(raw)
        }

        // Refresh real install status from BlackBoxCore
        return stored.map { item ->
            item.copy(installedInEngine = safeIsInstalled(item.sourcePackage, item.userId))
        }
    }

    fun installOrCloneApp(label: String, sourcePackage: String): CloneOpResult {
        val current = loadClones().toMutableList()
        val usedUserIds = current
            .filter { it.sourcePackage == sourcePackage }
            .map { it.userId }
            .toSet()

        var nextUserId = 0
        while (nextUserId in usedUserIds) nextUserId += 1

        val result: InstallResult = try {
            core.installPackageAsUser(sourcePackage, nextUserId)
        } catch (t: Throwable) {
            return CloneOpResult(
                success = false,
                message = "BlackBox install error: ${t.message ?: t.javaClass.simpleName}"
            )
        }

        if (!result.success) {
            return CloneOpResult(
                success = false,
                message = result.msg?.takeIf { it.isNotBlank() }
                    ?: "Failed to clone $sourcePackage into virtual user #$nextUserId"
            )
        }

        val recordLabel = if (nextUserId == 0) label else "$label #${nextUserId + 1}"
        val record = CloneRecord(
            id = UUID.randomUUID().toString(),
            label = recordLabel,
            sourcePackage = sourcePackage,
            userId = nextUserId,
            installedInEngine = true,
            createdAtMs = System.currentTimeMillis(),
            isAntiCheatSensitive = AntiCheatRegistry.isSensitive(sourcePackage, label)
        )
        current.add(0, record)
        saveClones(current)
        return CloneOpResult(
            success = true,
            message = "Cloned $recordLabel into BlackBox user #$nextUserId",
            record = record
        )
    }

    fun launchClone(record: CloneRecord): CloneOpResult {
        return try {
            if (!safeIsInstalled(record.sourcePackage, record.userId)) {
                val installResult = core.installPackageAsUser(record.sourcePackage, record.userId)
                if (!installResult.success) {
                    return CloneOpResult(
                        success = false,
                        message = installResult.msg ?: "Could not install ${record.sourcePackage} into user #${record.userId}"
                    )
                }
            }

            val launched = core.launchApk(record.sourcePackage, record.userId)
            if (launched) {
                val now = System.currentTimeMillis()
                val updated = loadClones().map {
                    if (it.id == record.id) {
                        it.copy(lastLaunchedMs = now, installedInEngine = true)
                    } else {
                        it
                    }
                }
                saveClones(updated)
                CloneOpResult(true, "Launched ${record.label} (user #${record.userId})")
            } else {
                CloneOpResult(false, "BlackBox could not launch ${record.sourcePackage} (user #${record.userId})")
            }
        } catch (t: Throwable) {
            CloneOpResult(false, "Launch failed: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun stopClone(record: CloneRecord): CloneOpResult {
        return try {
            core.stopPackage(record.sourcePackage, record.userId)
            CloneOpResult(true, "Stopped ${record.label} (user #${record.userId})")
        } catch (t: Throwable) {
            CloneOpResult(false, "Stop failed: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun clearCloneData(cloneId: String): CloneOpResult {
        val target = loadClones().firstOrNull { it.id == cloneId }
            ?: return CloneOpResult(false, "Clone record not found")
        return try {
            core.stopPackage(target.sourcePackage, target.userId)
            core.clearPackage(target.sourcePackage, target.userId)
            CloneOpResult(true, "Cleared virtual data for ${target.label}")
        } catch (t: Throwable) {
            CloneOpResult(false, "Clear failed: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun removeClone(cloneId: String): CloneOpResult {
        val current = loadClones()
        val target = current.firstOrNull { it.id == cloneId }
            ?: return CloneOpResult(false, "Clone record not found")
        try {
            if (safeIsInstalled(target.sourcePackage, target.userId)) {
                core.stopPackage(target.sourcePackage, target.userId)
                core.uninstallPackageAsUser(target.sourcePackage, target.userId)
            }
        } catch (_: Throwable) {
            // Proceed to clean local UI record even if engine entry was already removed
        }
        saveClones(current.filterNot { it.id == cloneId })
        return CloneOpResult(true, "Removed ${target.label}")
    }

    fun getInstalledVirtualApps(userId: Int = 0): List<ApplicationInfo> {
        return try {
            core.getInstalledApplications(0, userId) ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun getCloneStorageBytes(record: CloneRecord): Long {
        // BlackBox stores per-user virtual app data beneath filesDir / virtual / data / user / <userId> / <pkg>
        val candidates = listOf(
            File(context.filesDir, "blackbox/data/user/${record.userId}/${record.sourcePackage}"),
            File(context.filesDir, "virtual/data/user/${record.userId}/${record.sourcePackage}"),
            File(context.dataDir, "blackbox/data/user/${record.userId}/${record.sourcePackage}")
        )
        val dir = candidates.firstOrNull { it.exists() } ?: return 0L
        return try {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } catch (_: Throwable) {
            0L
        }
    }

    fun hasWorkProfile(): Boolean {
        val um = context.getSystemService(Context.USER_SERVICE) as UserManager
        return um.userProfiles.any { it != Process.myUserHandle() }
    }

    private fun safeIsInstalled(packageName: String, userId: Int): Boolean {
        return try {
            core.isInstalled(packageName, userId)
        } catch (_: Throwable) {
            false
        }
    }

    private fun parseClones(raw: String): List<CloneRecord> {
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        CloneRecord(
                            id = obj.getString("id"),
                            label = obj.getString("label"),
                            sourcePackage = obj.getString("sourcePackage"),
                            userId = obj.optInt("userId", 0),
                            installedInEngine = obj.optBoolean("installedInEngine", false),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            lastLaunchedMs = obj.optLong("lastLaunchedMs", 0L),
                            isAntiCheatSensitive = obj.optBoolean("isAntiCheatSensitive", false)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun saveClones(list: List<CloneRecord>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("sourcePackage", item.sourcePackage)
                    .put("userId", item.userId)
                    .put("installedInEngine", item.installedInEngine)
                    .put("createdAtMs", item.createdAtMs)
                    .put("lastLaunchedMs", item.lastLaunchedMs)
                    .put("isAntiCheatSensitive", item.isAntiCheatSensitive)
            )
        }
        prefs.edit().putString(KEY_CLONES_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "clone_space_blackbox_prefs"
        private const val KEY_CLONES_JSON = "clones_json"
    }
}
