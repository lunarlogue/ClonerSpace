package app.clonespace.container

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.clonespace.container.container.AntiCheatRegistry
import app.clonespace.container.container.BlackBoxEngine
import app.clonespace.container.container.CloneRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HostAppInfo(
    val label: String,
    val packageName: String,
    val isAntiCheatSensitive: Boolean
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = BlackBoxEngine(this)

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme ->
                    dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    dynamicLightColorScheme(this)
                darkTheme -> darkColorScheme()
                else -> lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CloneSpaceScreen(
                        engine = engine,
                        hostApps = remember { loadHostApps() },
                        onOpenSettings = {
                            try {
                                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                            } catch (_: Throwable) {
                                startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }
                    )
                }
            }
        }
    }

    private fun loadHostApps(): List<HostAppInfo> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                HostAppInfo(
                    label = label,
                    packageName = pkg,
                    isAntiCheatSensitive = AntiCheatRegistry.isSensitive(pkg, label)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}

@Composable
private fun CloneSpaceScreen(
    engine: BlackBoxEngine,
    hostApps: List<HostAppInfo>,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var clones by remember { mutableStateOf(engine.loadClones()) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingManageClone by remember { mutableStateOf<CloneRecord?>(null) }
    var busyPackage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Clones") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    label = { Text("Add Apps") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("About") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> LauncherGridTab(
                    clones = clones,
                    engine = engine,
                    busyPackage = busyPackage,
                    onAddClick = { selectedTab = 1 },
                    onLaunch = { record ->
                        busyPackage = record.sourcePackage
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { engine.launchClone(record) }
                            val refreshed = withContext(Dispatchers.IO) { engine.loadClones() }
                            clones = refreshed
                            busyPackage = null
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onManage = { pendingManageClone = it }
                )
                1 -> AddAppsTab(
                    hostApps = hostApps,
                    searchQuery = searchQuery,
                    busyPackage = busyPackage,
                    onSearchChange = { searchQuery = it },
                    onClone = { app ->
                        busyPackage = app.packageName
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                engine.installOrCloneApp(
                                    label = "${app.label} Clone",
                                    sourcePackage = app.packageName
                                )
                            }
                            val refreshed = withContext(Dispatchers.IO) { engine.loadClones() }
                            clones = refreshed
                            busyPackage = null
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                            if (result.success) selectedTab = 0
                        }
                    }
                )
                2 -> AboutContainerTab(
                    hasWorkProfile = remember { engine.hasWorkProfile() },
                    virtualAppCount = remember(clones) { engine.getInstalledVirtualApps(0).size },
                    onOpenDevSettings = onOpenSettings
                )
            }
        }
    }

    pendingManageClone?.let { clone ->
        val sizeBytes = remember(clone) { engine.getCloneStorageBytes(clone) }
        AlertDialog(
            onDismissRequest = { pendingManageClone = null },
            title = { Text(clone.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(clone.sourcePackage, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "BlackBox user #${clone.userId} · ${if (clone.installedInEngine) "Installed" else "Tap Launch to install"} · ${formatBytes(sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (clone.isAntiCheatSensitive) {
                        Text(
                            "Warning: Apps with strict anti-cheat like Roblox may detect virtual containers and block login or gameplay. Prefer Android Work Profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = clone
                    pendingManageClone = null
                    busyPackage = target.sourcePackage
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { engine.launchClone(target) }
                        clones = withContext(Dispatchers.IO) { engine.loadClones() }
                        busyPackage = null
                        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Launch")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        val target = clone
                        pendingManageClone = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { engine.clearCloneData(target.id) }
                            clones = withContext(Dispatchers.IO) { engine.loadClones() }
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                    TextButton(onClick = {
                        val target = clone
                        pendingManageClone = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { engine.removeClone(target.id) }
                            clones = withContext(Dispatchers.IO) { engine.loadClones() }
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }
        )
    }
}

@Composable
private fun LauncherGridTab(
    clones: List<CloneRecord>,
    engine: BlackBoxEngine,
    busyPackage: String?,
    onAddClick: () -> Unit,
    onLaunch: (CloneRecord) -> Unit,
    onManage: (CloneRecord) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Clone Space", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "BlackBox virtual engine · ${clones.size} clone${if (clones.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clone")
            }
        }

        if (clones.isEmpty()) {
            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No cloned apps yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Tap Clone to install an app into an isolated BlackBox virtual user space.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onAddClick) {
                        Text("Add App to Clone Space")
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(clones, key = { it.id }) { clone ->
                    val storage = remember(clone) { formatBytes(engine.getCloneStorageBytes(clone)) }
                    val isBusy = busyPackage == clone.sourcePackage
                    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        clone.label.take(1).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (clone.isAntiCheatSensitive) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = "Anti-cheat risk",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                clone.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "User #${clone.userId} · ${if (clone.installedInEngine) storage else "Not installed"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onLaunch(clone) },
                                    enabled = !isBusy,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isBusy) "..." else "Open", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onManage(clone) },
                                    enabled = !isBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Edit", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAppsTab(
    hostApps: List<HostAppInfo>,
    searchQuery: String,
    busyPackage: String?,
    onSearchChange: (String) -> Unit,
    onClone: (HostAppInfo) -> Unit
) {
    val filtered = remember(hostApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) hostApps
        else hostApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Add to Clone Space", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search installed apps") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
        }

        items(filtered, key = { it.packageName }) { app ->
            val isBusy = busyPackage == app.packageName
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (app.isAntiCheatSensitive) {
                            Text(
                                "Strict anti-cheat: Work Profile recommended over virtual containers.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { onClone(app) },
                        enabled = busyPackage == null
                    ) {
                        Text(if (isBusy) "Cloning..." else "Clone")
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutContainerTab(
    hasWorkProfile: Boolean,
    virtualAppCount: Int,
    onOpenDevSettings: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("BlackBox Engine & Compatibility", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Anti-Cheat Compatibility Warning",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Virtual containers like BlackBox do not preserve the original APK signature or Android Keystore attestation environment. Strict anti-cheat apps (such as Roblox, Genshin Impact, and COD Mobile) often block or terminate virtualized sessions. Use Android Work Profile if an app rejects the container.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Engine Status · Android 11 (API 30) Target", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Runtime: BlackBoxCore (top.niunaijun.blackbox) · User 0 packages: $virtualAppCount · ABIs: arm64-v8a, armeabi-v7a.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Place Bcore-release.aar inside app/libs/ before compiling with Gradle or GitHub Actions (see README.md for exact repository links).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (hasWorkProfile) "Work Profile detected on this device"
                        else "No secondary Work Profile detected",
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(onClick = onOpenDevSettings) {
                        Text("Open Developer Settings")
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
