package app.clonespace.container.container

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Dedicated isolated process slot (:virtual_slot_0) for hosting a cloned instance.
 *
 * When a native virtualization core (BlackBox / VirtualApp-style Binder + IO hook)
 * is linked in, replace the launch action below with:
 *   VirtualCore.get().launchPackage(sourcePackage, slotIndex)
 */
open class VirtualSlotActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val label = intent.getStringExtra(VirtualContainerEngine.EXTRA_CLONE_LABEL) ?: "Cloned App"
        val sourcePackage = intent.getStringExtra(VirtualContainerEngine.EXTRA_SOURCE_PACKAGE) ?: ""
        val sandboxPath = intent.getStringExtra(VirtualContainerEngine.EXTRA_SANDBOX_PATH) ?: ""
        val slotIndex = intent.getIntExtra(VirtualContainerEngine.EXTRA_SLOT_INDEX, 1)
        val antiCheat = intent.getBooleanExtra(VirtualContainerEngine.EXTRA_ANTI_CHEAT, false)

        val sandboxDir = File(sandboxPath)
        val fileCount = if (sandboxDir.exists()) sandboxDir.walkTopDown().count { it.isFile } else 0
        val processLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            android.app.Application.getProcessName()
        } else {
            "virtual_slot_$slotIndex"
        }

        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "$label (Slot #$slotIndex)",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sourcePackage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Isolated sandbox process", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Process: $processLabel",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Directory: $sandboxPath ($fileCount files)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        if (antiCheat) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "Strict Anti-Cheat Detected",
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        "Virtual containers cannot preserve the original APK signature/keystore environment. Games like Roblox commonly block or crash inside hook-based sandboxes. Use Android Work Profile for a genuine second copy.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        } else {
                            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Native Hook Engine Required", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "The isolated data directory and process slot are provisioned. To execute the full unmodified APK inside this container without leaving Clone Space, link a native virtualization core (see README.md).",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = {
                                if (!launchInWorkProfileOrHost(sourcePackage)) {
                                    Toast.makeText(
                                        this@VirtualSlotActivity,
                                        "App not installed: $sourcePackage",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }) {
                                Text("Open Real App")
                            }
                            OutlinedButton(onClick = { finish() }) {
                                Text("Close Slot")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun launchInWorkProfileOrHost(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val um = getSystemService(USER_SERVICE) as UserManager
        val launcherApps = getSystemService(LAUNCHER_APPS_SERVICE) as LauncherApps
        val workProfile = um.userProfiles.firstOrNull { it != Process.myUserHandle() }
        if (workProfile != null) {
            val activity = launcherApps.getActivityList(pkg, workProfile).firstOrNull()
            if (activity != null) {
                launcherApps.startMainActivity(activity.componentName, workProfile, null, null)
                return true
            }
        }
        val fallback = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(fallback)
        return true
    }
}

class VirtualSlot1Activity : VirtualSlotActivity()
