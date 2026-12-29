package app.clonespace.container.container

import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.UserManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Isolated multi-slot container storage and lifecycle manager.
 *
 * IMPORTANT ARCHITECTURE NOTE:
 * This class manages real per-clone sandbox directories on disk
 * (filesDir/virtual_spaces/<pkg>/slot_<n>/{data,files,cache,shared_prefs})
 * and launches each clone into a dedicated Android process/taskAffinity slot.
 *
 * It does NOT include a proprietary NDK Binder/IO hooking engine (such as
 * VirtualApp / BlackBox / ByteHook). To execute unmodified third-party APKs
 * with full syscall/Binder redirection inside those directories, plug a
 * native virtualization core into [launchClone] where indicated below.
 */
class VirtualContainerEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val rootDir = File(context.filesDir, "virtual_spaces").apply { mkdirs() }

    val configuredSeeds: List<CloneSeed> = listOf(
        CloneSeed(
            label = "Roblox Alt",
            sourcePackage = "com.roblox.client",
            slotIndex = 1
        ),
        CloneSeed(
            label = "Roblox Alt",
            sourcePackage = "com.roblox.client",
            slotIndex = 2
        )
    )

    fun loadClones(): List<CloneRecord> {
        val raw = prefs.getString(KEY_CLONES_JSON, null)
        if (raw.isNullOrBlank()) {
            // Seed initial clones configured in the web workspace on first launch
            val seeded = configuredSeeds.map { seed ->
                createCloneRecordInternal(
                    label = seed.label,
                    sourcePackage = seed.sourcePackage,
                    slotIndex = seed.slotIndex
                )
            }
            saveClones(seeded)
            return seeded
        }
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
                            slotIndex = obj.getInt("slotIndex"),
                            dataPath = obj.getString("dataPath"),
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

    fun addClone(label: String, sourcePackage: String): CloneRecord {
        val current = loadClones().toMutableList()
        val usedSlots = current.filter { it.sourcePackage == sourcePackage }.map { it.slotIndex }.toSet()
        var slotIndex = 1
        while (slotIndex in usedSlots) slotIndex += 1

        val record = createCloneRecordInternal(
            label = label.ifBlank { "Clone #$slotIndex" },
            sourcePackage = sourcePackage,
            slotIndex = slotIndex
        )
        current.add(0, record)
        saveClones(current)
        return record
    }

    fun removeClone(cloneId: String): List<CloneRecord> {
        val current = loadClones()
        val target = current.firstOrNull { it.id == cloneId }
        if (target != null) {
            File(target.dataPath).deleteRecursively()
        }
        val updated = current.filterNot { it.id == cloneId }
        saveClones(updated)
        return updated
    }

    fun clearCloneData(cloneId: String): Long {
        val target = loadClones().firstOrNull { it.id == cloneId } ?: return 0L
        val dir = File(target.dataPath)
        dir.deleteRecursively()
        provisionSandboxDirs(dir)
        writeSandboxMetadata(target, dir)
        return calculateDirSizeBytes(dir)
    }

    fun getCloneStorageBytes(record: CloneRecord): Long {
        return calculateDirSizeBytes(File(record.dataPath))
    }

    fun markLaunched(cloneId: String): List<CloneRecord> {
        val now = System.currentTimeMillis()
        val updated = loadClones().map {
            if (it.id == cloneId) it.copy(lastLaunchedMs = now) else it
        }
        saveClones(updated)
        return updated
    }

    fun hasWorkProfile(): Boolean {
        val um = context.getSystemService(Context.USER_SERVICE) as UserManager
        return um.userProfiles.any { it != Process.myUserHandle() }
    }

    fun buildLaunchIntent(record: CloneRecord): Intent {
        val slotClass = if (record.slotIndex % 2 == 0) {
            VirtualSlot1Activity::class.java
        } else {
            VirtualSlotActivity::class.java
        }
        return Intent(context, slotClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            putExtra(EXTRA_CLONE_ID, record.id)
            putExtra(EXTRA_CLONE_LABEL, record.label)
            putExtra(EXTRA_SOURCE_PACKAGE, record.sourcePackage)
            putExtra(EXTRA_SANDBOX_PATH, record.dataPath)
            putExtra(EXTRA_SLOT_INDEX, record.slotIndex)
            putExtra(EXTRA_ANTI_CHEAT, record.isAntiCheatSensitive)
        }
    }

    private fun createCloneRecordInternal(
        label: String,
        sourcePackage: String,
        slotIndex: Int
    ): CloneRecord {
        val safePkg = sourcePackage.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val sandboxDir = File(rootDir, "$safePkg/slot_$slotIndex")
        provisionSandboxDirs(sandboxDir)
        val record = CloneRecord(
            id = UUID.randomUUID().toString(),
            label = label,
            sourcePackage = sourcePackage,
            slotIndex = slotIndex,
            dataPath = sandboxDir.absolutePath,
            createdAtMs = System.currentTimeMillis(),
            isAntiCheatSensitive = AntiCheatRegistry.isSensitive(sourcePackage, label)
        )
        writeSandboxMetadata(record, sandboxDir)
        return record
    }

    private fun provisionSandboxDirs(baseDir: File) {
        File(baseDir, "data").mkdirs()
        File(baseDir, "files").mkdirs()
        File(baseDir, "cache").mkdirs()
        File(baseDir, "shared_prefs").mkdirs()
    }

    private fun writeSandboxMetadata(record: CloneRecord, baseDir: File) {
        val meta = JSONObject()
            .put("id", record.id)
            .put("label", record.label)
            .put("sourcePackage", record.sourcePackage)
            .put("slotIndex", record.slotIndex)
            .put("createdAtMs", record.createdAtMs)
        File(baseDir, "manifest.json").writeText(meta.toString(2))
    }

    private fun calculateDirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun saveClones(list: List<CloneRecord>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("sourcePackage", item.sourcePackage)
                    .put("slotIndex", item.slotIndex)
                    .put("dataPath", item.dataPath)
                    .put("createdAtMs", item.createdAtMs)
                    .put("lastLaunchedMs", item.lastLaunchedMs)
                    .put("isAntiCheatSensitive", item.isAntiCheatSensitive)
            )
        }
        prefs.edit().putString(KEY_CLONES_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "clone_space_prefs"
        private const val KEY_CLONES_JSON = "clones_json"

        const val EXTRA_CLONE_ID = "extra_clone_id"
        const val EXTRA_CLONE_LABEL = "extra_clone_label"
        const val EXTRA_SOURCE_PACKAGE = "extra_source_package"
        const val EXTRA_SANDBOX_PATH = "extra_sandbox_path"
        const val EXTRA_SLOT_INDEX = "extra_slot_index"
        const val EXTRA_ANTI_CHEAT = "extra_anti_cheat"
    }
}
