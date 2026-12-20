@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

// Lama by Its2Pawan
package com.itspawan.lama

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri as AndroidUri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.itspawan.lama.core.*
import com.itspawan.lama.ui.*
import kotlinx.coroutines.*
import java.io.File

@Composable fun Title(t: String, sub: String = "") {
    Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(34.dp).clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary))
            Spacer(Modifier.width(12.dp))
            Text(t, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Black, maxLines = 2)
        }
        if (sub.isNotEmpty()) Text(sub, color = Color(0xFFB9AEC9), fontSize = 14.sp, lineHeight = 20.sp,
            modifier = Modifier.padding(start = 17.dp, top = 6.dp))
        Spacer(Modifier.height(16.dp))
    }
}
@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
        border = BorderStroke(1.dp, Color(0xFF2B2138))) { Column(Modifier.padding(18.dp), content = content) }
}

@Composable
fun InstancesScreen(store: Store, instances: MutableList<Instance>, selected: Int, onSelect: (Int) -> Unit, persist: () -> Unit) {
    var versions by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loadingVersions by remember { mutableStateOf(true) }
    var versionMsg by remember { mutableStateOf("") }
    var versionError by remember { mutableStateOf<String?>(null) }
    var optionsOpen by remember { mutableStateOf(false) }
    var refreshVersions by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("release") }
    var query by remember { mutableStateOf("") }
    // Search is disabled by default; the user enables it with this toggle.
    var searchEnabled by remember { mutableStateOf(store.versionSearchEnabled) }
    val versionListState = rememberLazyListState()
    var dlProgress by remember { mutableFloatStateOf(-1f) }
    var dlLabel by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LaunchedEffect(refreshVersions) {
        loadingVersions = true
        val fetched = withContext(Dispatchers.IO) { store.fetchVersions() }
        versions = fetched.versions
        loadingVersions = false
        versionError = fetched.error
        versionMsg = when {
            fetched.offlineFallback -> "Offline list - ${versions.size} versions"
            fetched.fromCache -> "Cached list - ${versions.size} versions"
            else -> "${versions.size} versions loaded"
        }
    }
    val selInst = instances.getOrNull(selected)
    fun startDownload() {
        val v = selInst?.version ?: return
        scope.launch(Dispatchers.IO) {
            val result = VersionManager.install(ctx, v) { pr ->
                scope.launch(Dispatchers.Main) { dlProgress = pr.fraction; dlLabel = pr.label }
            }
            withContext(Dispatchers.Main) { dlLabel = result; dlProgress = -1f }
        }
    }
    Column(Modifier.fillMaxSize()) {
        // Compact header on top; Versions panel starts right below it so
        // the whole panel (title + download buttons + list) stays visible.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Instances", fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
                Text("Each instance has its own game directory, mods and settings.",
                    color = Color(0xFFC2CED8), fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = { instances.add(Instance(name = "Instance ${instances.size + 1}")); persist() },
                modifier = Modifier.height(38.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text(" New instance", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(8.dp))
        // Portrait: instances on top, Versions panel full-width below.
        Column(Modifier.weight(1f).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp)) {
                itemsIndexed(instances, key = { _, inst -> inst.id }) { i, inst ->
                    Panel {
                        Text(inst.name, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                        Text("${inst.version} · ${inst.loader} · Java ${if (inst.java == "Auto") JavaPicker.javaFor(inst.version) else inst.java} · ${inst.ramMb} MB · ${inst.playMinutes} min played",
                            color = Color(0xFFC2CED8), fontSize = 14.sp, maxLines = 2)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(vertical = 6.dp)) {
                            Button(onClick = { onSelect(i) }, enabled = i != selected,
                                modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                                Text(if (i == selected) "Selected" else "Select") }
                            OutlinedButton(onClick = { inst.pinned = !inst.pinned; persist() },
                                modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                                Icon(Icons.Default.PushPin, null,
                                    tint = if (inst.pinned) MaterialTheme.colorScheme.primary else Color.Gray)
                                Text(" Pin") }
                            OutlinedButton(onClick = { instances.add(inst.copy(id = System.currentTimeMillis().toString(), name = inst.name + " copy")); persist() },
                                modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                                Icon(Icons.Default.ContentCopy, null); Text(" Clone") }
                            OutlinedButton(onClick = { if (instances.size > 1) { instances.removeAt(i); persist() } },
                                modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                                Icon(Icons.Default.Delete, null, tint = Color(0xFFFF5C7A)); Text(" Delete") }
                        }
                        var ram by remember(inst.id) { mutableFloatStateOf(inst.ramMb.toFloat()) }
                        Text("RAM ${ram.toInt()} MB", fontSize = 12.sp, color = Color(0xFFC2CED8))
                        Slider(ram, { ram = it; inst.ramMb = it.toInt() }, valueRange = 512f..8192f, onValueChangeFinished = persist, modifier = Modifier.fillMaxWidth().height(36.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LOADERS.forEach { l ->
                                FilterChip(inst.loader == l, { inst.loader = l; persist() }, label = { Text(l) }) }
                        }
                    }
                }
            }
            // ---- Side version bar: compact header, collapsible options,
            // list always gets the remaining height (min 120dp). ----
            Panel2(Modifier.fillMaxWidth().height(380.dp), fill = true) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(34.dp)) {
                    Text("Versions", fontWeight = FontWeight.Bold, fontSize = 16.sp,
                        modifier = Modifier.weight(1f), maxLines = 1)
                    IconButton(onClick = { optionsOpen = !optionsOpen }, modifier = Modifier.size(34.dp)) {
                        Icon(if (optionsOpen) Icons.Default.ExpandLess else Icons.Default.Tune,
                            "Version options") }
                    IconButton(onClick = { refreshVersions++ }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Refresh, "Refresh versions") }
                }
                val selInstalled = selInst != null && VersionManager.isInstalled(ctx, selInst.version)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { startDownload() },
                        enabled = selInst != null && !selInstalled && dlProgress < 0,
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Icon(Icons.Default.Download, null, Modifier.size(15.dp))
                        Text(" Download", fontSize = 12.sp, maxLines = 1) }
                    OutlinedButton(onClick = { startDownload() },
                        enabled = selInstalled && dlProgress < 0,
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(15.dp))
                        Text(" Re-download", fontSize = 12.sp, maxLines = 1) }
                }
                if (selInst != null) Text(
                    if (selInstalled) "${selInst.version} installed"
                    else "${selInst.version} not downloaded yet",
                    color = Color(0xFFC2CED8), fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                if (dlProgress >= 0f) LinearProgressIndicator(progress = { dlProgress },
                    Modifier.fillMaxWidth().padding(top = 3.dp))
                if (dlLabel.isNotEmpty()) Text(dlLabel, color = Color(0xFFCFE8FA),
                    fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (versionError != null && !loadingVersions) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF3A1414)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("Manifest failed: $versionError", color = Color(0xFFFFB3B3),
                            fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { refreshVersions++ },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)) { Text("Retry", fontSize = 12.sp) }
                    }
                }
                if (optionsOpen) {
                    Text("Mod loader", color = Color(0xFFC2CED8), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LOADERS.forEach { l ->
                            FilterChip(instances.getOrNull(selected)?.loader == l, {
                                instances.getOrNull(selected)?.let { it.loader = l; persist() }
                            }, label = { Text(l, fontSize = 12.sp, maxLines = 1) },
                                modifier = Modifier.height(30.dp)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(34.dp)) {
                        Text("Search versions", Modifier.weight(1f), fontSize = 12.sp, maxLines = 1)
                        Switch(checked = searchEnabled, onCheckedChange = {
                            searchEnabled = it; store.versionSearchEnabled = it
                            if (!it) query = ""
                        }, modifier = Modifier.height(28.dp))
                    }
                    if (searchEnabled) {
                        OutlinedTextField(query, { query = it }, label = { Text("Search versions") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("release", "snapshot", "old_beta", "old_alpha").forEach { f ->
                        FilterChip(filter == f, { filter = f },
                            label = { Text(f.replace("_", " "), fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.height(28.dp)) }
                }
                Spacer(Modifier.height(6.dp))
                val shown = remember(versions, filter, query, searchEnabled) {
                    versions.filter { it.second == filter &&
                        (!searchEnabled || it.first.contains(query, true)) }.take(300)
                }
                // Direct scroll: jump straight to the selected version.
                val selVersion = instances.getOrNull(selected)?.version
                LaunchedEffect(shown, selVersion) {
                    val idx = shown.indexOfFirst { it.first == selVersion }
                    if (idx >= 0) versionListState.scrollToItem(idx)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
                    if (loadingVersions) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(when {
                        loadingVersions -> " Loading versions..."
                        shown.isEmpty() -> "No $filter versions match. Tap Retry above."
                        else -> "${shown.size} ${filter.replace("_", " ")} - tap to select"
                    }, color = Color(0xFFC2CED8), fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                LazyColumn(state = versionListState,
                    modifier = Modifier.weight(1f).fillMaxWidth().heightIn(min = 120.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(shown, key = { it.first + it.second }) { (v, type) ->
                        val isSel = instances.getOrNull(selected)?.version == v
                        val installed = remember(v, dlLabel) { VersionManager.isInstalled(ctx, v) }
                        Row(Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else Color.Transparent)
                            .clickable {
                                instances.getOrNull(selected)?.let { it.version = v; persist() }
                            }
                            .defaultMinSize(minHeight = 44.dp)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(v, fontSize = 15.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, softWrap = false,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else Color.White)
                                Text(type.replace("_", " ") + if (installed) " · installed" else "",
                                    fontSize = 12.sp, color = Color(0xFF93A3B0))
                            }
                            if (installed) Icon(Icons.Default.CheckCircle, "Installed",
                                tint = Color(0xFF44BD32), modifier = Modifier.size(20.dp))
                            if (isSel) Icon(Icons.Default.Check, "Selected",
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (versionMsg.isNotEmpty() && versionError == null)
                    Text(versionMsg, color = Color(0xFF93A3B0), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}
@Composable fun Panel2(modifier: Modifier, fill: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier, shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
        border = BorderStroke(1.dp, Color(0xFF2B2138))) {
        Column((if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(16.dp), content = content) }
}

@Composable
fun ModsScreen(inst: Instance?, persist: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("mod") } // mod | modpack
    var loader by remember(inst?.id) {
        mutableStateOf(if (inst != null && inst.loader != "Vanilla") inst.loader else "Fabric") }
    var matchVersion by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<ModHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var busySlug by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var msg by remember { mutableStateOf(
        "Search Modrinth for mods and modpacks for ${inst?.version ?: "your version"}. Downloads install straight into this instance.") }

    fun search() {
        searching = true; msg = "Searching Modrinth..."
        scope.launch(Dispatchers.IO) {
            try {
                val hits = Modrinth.search(query.trim(), tab,
                    if (tab == "mod") loader else null,
                    if (matchVersion) inst?.version else null)
                withContext(Dispatchers.Main) {
                    results = hits; searching = false
                    msg = if (hits.isEmpty())
                        "No ${if (tab == "mod") "mods" else "modpacks"} found. Try another search, loader, or turn off version match."
                    else "${hits.size} ${if (tab == "mod") "mods" else "modpacks"} found"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { searching = false; msg = "Search failed: ${e.message}" }
            }
        }
    }
    LaunchedEffect(tab) { search() }

    val packPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && inst != null) {
            busySlug = "import"; progress = 0f; msg = "Importing modpack..."
            scope.launch(Dispatchers.IO) {
                val tmp = File(ctx.cacheDir, "imported.mrpack")
                val copied = runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { input.copyTo(it) } } != null
                }.getOrDefault(false)
                val result = if (!copied) "Could not read the selected .mrpack file."
                    else Modrinth.importMrpack(tmp, instanceDir(ctx, inst)) { p, l ->
                        scope.launch(Dispatchers.Main) { progress = p; msg = l } }
                withContext(Dispatchers.Main) { busySlug = null; progress = -1f; msg = result }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Title("Mods & Modpacks",
            "Instance: ${inst?.name ?: "none"} · Minecraft ${inst?.version ?: "-"} · Loader ${inst?.loader ?: "Vanilla"}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(tab == "mod", { tab = "mod" }, label = { Text("Mods") })
            FilterChip(tab == "modpack", { tab = "modpack" }, label = { Text("Modpacks") })
            if (tab == "mod") listOf("Fabric", "Forge", "Quilt", "NeoForge", "Any").forEach { l ->
                FilterChip(loader == l, { loader = l }, label = { Text(l) }) }
            FilterChip(matchVersion, { matchVersion = !matchVersion },
                label = { Text("Match ${inst?.version ?: "version"}") })
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it },
                label = { Text(if (tab == "mod") "Search mods (e.g. sodium)" else "Search modpacks") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { search() }, enabled = !searching,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp)) {
                Icon(Icons.Default.Search, null); Spacer(Modifier.width(6.dp))
                Text("Search", maxLines = 1, softWrap = false) }
            if (tab == "modpack") OutlinedButton(onClick = { packPicker.launch("*/*") },
                enabled = inst != null && busySlug == null,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp)) {
                Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(6.dp))
                Text("Import .mrpack", maxLines = 1, softWrap = false) }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (progress >= 0f) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
        Text(msg, color = Color(0xFFCFE8FA), fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(8.dp))
        if (results.isEmpty() && !searching)
            Text("Nothing here yet. Search above, or switch Mods / Modpacks.",
                color = Color(0xFFC2CED8), fontSize = 15.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            items(results, key = { it.slug + it.projectType }) { hit ->
                Panel {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(if (hit.projectType == "modpack") Icons.Default.Inventory2
                             else Icons.Default.Extension, null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(hit.title, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(hit.description.take(120), color = Color(0xFFC2CED8),
                                fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2)
                            Text("${hit.downloads} downloads · ${hit.projectType}",
                                color = Color(0xFF93A3B0), fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                            if (inst == null) { msg = "Select an instance first."; return@Button }
                            busySlug = hit.slug; progress = 0f
                            msg = "Downloading ${hit.title}..."
                            scope.launch(Dispatchers.IO) {
                                val result = runCatching {
                                    if (hit.projectType == "modpack")
                                        Modrinth.downloadModpack(hit.slug,
                                            if (matchVersion) inst.version else null,
                                            File(instanceDir(ctx, inst), "modpacks"),
                                            instanceDir(ctx, inst)) { p, l ->
                                            scope.launch(Dispatchers.Main) { progress = p; msg = l } }
                                    else
                                        Modrinth.downloadMod(hit.slug, loader,
                                            if (matchVersion) inst.version else null,
                                            File(instanceDir(ctx, inst), "mods")) { d, t ->
                                            scope.launch(Dispatchers.Main) {
                                                progress = if (t > 0) d.toFloat() / t else 0f
                                                msg = "${hit.title} · ${formatBytes(d)}" +
                                                    if (t > 0) " / ${formatBytes(t)}" else "" } }
                                }.getOrElse { "Download failed: ${it.message}" }
                                withContext(Dispatchers.Main) {
                                    busySlug = null; progress = -1f; msg = result; persist() }
                            }
                        }, enabled = busySlug == null,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp)) {
                            Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp))
                            Text(if (busySlug == hit.slug) "Working..."
                                 else if (hit.projectType == "modpack") "Install pack" else "Download",
                                 maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

@Composable
fun ReplaysScreen(store: Store) {
    val ctx = LocalContext.current
    val dir = File(ctx.getExternalFilesDir(null), "replays")
    var files by remember { mutableStateOf<List<File>>(dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var bufferSec by remember { mutableIntStateOf(60) }
    Column(Modifier.fillMaxSize()) {
        Title("Replays", "Instant replay buffer and Render Studio. Watermark: Made with ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}")
        Panel {
            Text("Replay buffer: last $bufferSec seconds. Save from the in-game overlay or volume-key shortcut. Mic mix: ${if (store.micMix) "on" else "off"} (Manage screen).", color = Color(0xFFD3DEE7), fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { s -> FilterChip(s == bufferSec, { bufferSec = s }, label = { Text("${s}s") }) }
            }
            Text("Export presets: 720p30, 1080p60, 1440p60, vertical 9:16, square 1:1. Hardware H.264/HEVC encode, FFmpeg mux and trim when bundled.",
                color = Color(0xFFC2CED8), fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (files.isEmpty()) Text("No replays yet. Recordings will appear here.", color = Color(0xFFC2CED8))
        LazyVerticalGrid(GridCells.Adaptive(210.dp), Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(files, key = { it.absolutePath }) { f: File ->
                Panel {
                    Icon(Icons.Default.Movie, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(f.name, fontWeight = FontWeight.Bold)
                    Text("${f.length() / 1024} KB", color = Color(0xFFC2CED8), fontSize = 12.sp)
                    Row {
                        IconButton(onClick = {
                            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                            ctx.startActivity(Intent(Intent.ACTION_SEND).apply { type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
                        }) { Icon(Icons.Default.Share, "Share") }
                        IconButton(onClick = { f.delete(); files = dir.listFiles()?.toList() ?: emptyList() }) {
                            Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF5C7A)) }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountsScreen(store: Store, accounts: MutableList<Account>, selected: Int,
                   onSelect: (Int) -> Unit, persist: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf(store.msClientId) }
    var signingIn by remember { mutableStateOf(false) }
    var deviceCodeText by remember { mutableStateOf("") }
    val current = accounts.getOrNull(selected)

    // Image pickers with persistable permission so icon/banner survive restarts.
    fun takePermission(uri: Uri) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && current != null) {
            takePermission(uri); current.iconUri = uri.toString(); persist()
            msg = "Profile icon updated for ${current.username}."
        }
    }
    val bannerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && current != null) {
            takePermission(uri); current.bannerUri = uri.toString(); persist()
            msg = "Profile banner updated for ${current.username}."
        }
    }

    Column(Modifier.fillMaxSize()) {
        Title("Accounts", "Profiles on top, profile info below. " +
            "Local profiles work offline; Microsoft uses the official device-code sign-in.")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Profiles list (full width, portrait)
            Panel2(Modifier.fillMaxWidth()) {
                Text("Profiles", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)) {
                    itemsIndexed(accounts, key = { _, a -> a.id }) { i, a ->
                        Row(Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (i == selected)
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                else Color(0xFF141414))
                            .clickable { onSelect(i) }
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            ProfileIcon(a, 44)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.username, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                                Text(a.type + if (i == selected) " · active" else "",
                                    color = Color(0xFFC2CED8), fontSize = 13.sp)
                            }
                            if (i == selected) Icon(Icons.Default.CheckCircle, "Active",
                                tint = MaterialTheme.colorScheme.primary)
                            IconButton(onClick = {
                                if (accounts.size > 1) { accounts.removeAt(i); persist() }
                            }) { Icon(Icons.Default.Delete, "Remove", tint = Color(0xFFFF5C7A)) }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Local username") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (name.isNotBlank()) {
                            accounts.add(Account(username = name.trim()))
                            onSelect(accounts.lastIndex); name = ""; persist()
                        }
                    }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp)) { Text("Add local", maxLines = 1, softWrap = false) }
                }
            }
            // Selected profile info below, banner + icon on top
            Panel2(Modifier.fillMaxWidth()) {
                if (current == null) {
                    Text("No profile selected.", color = Color(0xFFC2CED8))
                } else {
                    Box(Modifier.fillMaxWidth().height(110.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)) {
                        if (current.bannerUri.isNotEmpty())
                            AsyncImage(model = Uri.parse(current.bannerUri),
                                contentDescription = "Profile banner",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop)
                        else Text("Banner", color = Color(0xFFC2CED8),
                            modifier = Modifier.align(Alignment.Center))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProfileIcon(current, 64)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(current.username, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                            Text(current.type + " profile", color = Color(0xFFC2CED8), fontSize = 14.sp)
                            if (current.uuid.isNotEmpty())
                                Text("UUID " + current.uuid, color = Color(0xFF93A3B0),
                                    fontSize = 12.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { iconPicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                            Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp))
                            Text("Change icon", maxLines = 1, softWrap = false) }
                        OutlinedButton(onClick = { bannerPicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                            Icon(Icons.Default.Panorama, null); Spacer(Modifier.width(6.dp))
                            Text("Change banner", maxLines = 1, softWrap = false) }
                        if (current.iconUri.isNotEmpty() || current.bannerUri.isNotEmpty())
                            OutlinedButton(onClick = {
                                current.iconUri = ""; current.bannerUri = ""; persist()
                            }, modifier = Modifier.defaultMinSize(minHeight = 38.dp)) {
                                Text("Reset images", maxLines = 1, softWrap = false) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Microsoft sign-in", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Uses Microsoft device-code sign-in in your browser. Lama never sees " +
                    "your password. Paste your Azure app (public client) id once; it is " +
                    "saved on this device only.",
                    color = Color(0xFFC2CED8), fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(clientId, { clientId = it },
                    label = { Text("Azure app client id") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        if (clientId.isBlank()) {
                            msg = "Paste your Azure app client id first, then tap Microsoft sign-in."
                            return@Button
                        }
                        store.msClientId = clientId
                        signingIn = true; deviceCodeText = ""
                        msg = "Asking Microsoft for a sign-in code..."
                        scope.launch(Dispatchers.IO) {
                            try {
                                val device = MicrosoftAuth.requestDeviceCode(clientId.trim())
                                withContext(Dispatchers.Main) {
                                    deviceCodeText = device.userCode
                                    msg = "Open ${device.verificationUri} and enter code " +
                                        "${device.userCode}. Waiting for sign-in..."
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW,
                                            Uri.parse(device.verificationUri)))
                                    }
                                }
                                val token = MicrosoftAuth.pollForToken(clientId.trim(), device)
                                val profile = MicrosoftAuth.fetchMinecraftProfile(token)
                                withContext(Dispatchers.Main) {
                                    val existing = accounts.indexOfFirst {
                                        it.type == "Microsoft" && it.uuid == profile.uuid }
                                    if (existing >= 0) {
                                        accounts[existing].username = profile.name
                                        onSelect(existing)
                                    } else {
                                        accounts.add(Account(username = profile.name,
                                            type = "Microsoft", uuid = profile.uuid))
                                        onSelect(accounts.lastIndex)
                                    }
                                    persist(); signingIn = false; deviceCodeText = ""
                                    msg = "Signed in as ${profile.name} (Microsoft)."
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    signingIn = false; deviceCodeText = ""
                                    msg = "Microsoft sign-in failed: ${e.message}"
                                }
                            }
                        }
                    }, enabled = !signingIn,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) {
                        Icon(Icons.Default.Login, null); Spacer(Modifier.width(6.dp))
                        Text(if (signingIn) "Waiting..." else "Microsoft sign-in", maxLines = 1, softWrap = false) }
                    if (deviceCodeText.isNotEmpty())
                        Text("Code: $deviceCodeText", fontWeight = FontWeight.Bold,
                            fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                }
                if (msg.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(msg, color = Color(0xFFD3DEE7), fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun ProfileIcon(account: Account, sizeDp: Int) {
    Box(Modifier.size(sizeDp.dp).clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center) {
        if (account.iconUri.isNotEmpty())
            AsyncImage(model = Uri.parse(account.iconUri),
                contentDescription = "Profile icon",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(account.username.take(1).uppercase(), fontWeight = FontWeight.Bold,
            fontSize = (sizeDp / 2).sp)
    }
}

@Composable
fun SettingsScreen(store: Store, theme: ThemePreset, onTheme: (ThemePreset) -> Unit, bgUri: String?, onBg: (String?) -> Unit,
                   instances: MutableList<Instance> = mutableListOf(), selected: Int = 0,
                   persist: () -> Unit = {}, onNavigate: (Screen) -> Unit = {}) {
    val clipboard = LocalClipboardManager.current
    var importText by remember { mutableStateOf("") }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onBg(uri.toString()) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onTheme(theme.copy(font = "Imported")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Settings", "Video, controls, Java tweaks, misc and experimental.")

        // Pojav-style setting categories, Lama redesign (own code).
        val inst = instances.getOrNull(selected)
        var category by remember { mutableStateOf("Video") }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Video", "Controls", "Java Tweaks", "Misc", "Experimental").forEach { c ->
                FilterChip(category == c, { category = c }, label = { Text(c, maxLines = 1) },
                    modifier = Modifier.height(38.dp)) }
        }
        if (category == "Video") {
            Panel {
                Text("Video / Renderer", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (inst == null) Text("No instance selected.", color = Color(0xFFC2CED8))
                else {
                    var tick by remember { mutableIntStateOf(0) }
                    Text("Renderer for ${inst.name} (${inst.version})", color = Color(0xFFC2CED8), fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Auto", "GL4ES", "Zink (Vulkan)", "ANGLE", "VirGL").forEach { r ->
                            FilterChip(inst.renderer == r, { inst.renderer = r; persist(); tick++ },
                                label = { Text(r) }) }
                    }
                    var scale by remember(inst.id) { mutableFloatStateOf(inst.resolutionScale.toFloat()) }
                    Text("Resolution scale ${scale.toInt()}% (lower = more FPS)", fontSize = 14.sp)
                    Slider(scale, { scale = it }, valueRange = 25f..100f,
                        onValueChangeFinished = { inst.resolutionScale = scale.toInt(); persist() },
                        modifier = Modifier.fillMaxWidth().height(36.dp))
                    if (tick < 0) Text("")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (category == "Controls") {
            Panel {
                Text("Control customization", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                val profiles = remember { store.loadProfiles() }
                val prof = profiles.firstOrNull { it.id == store.activeProfileId } ?: profiles.firstOrNull()
                if (prof != null) {
                    var sens by remember(prof.id) { mutableFloatStateOf(prof.sensitivity) }
                    var haptics by remember(prof.id) { mutableStateOf(prof.haptics) }
                    var invert by remember(prof.id) { mutableStateOf(prof.invertY) }
                    Text("Active preset: ${prof.name} · ${prof.buttons.size} buttons", color = Color(0xFFC2CED8))
                    Text("Look sensitivity ${"%.2f".format(sens)}x", fontSize = 14.sp)
                    Slider(sens, { sens = it }, valueRange = 0.2f..3f,
                        onValueChangeFinished = { prof.sensitivity = sens; store.saveProfiles(profiles, prof.id) },
                        modifier = Modifier.fillMaxWidth().height(36.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Haptics", Modifier.weight(1f))
                        Switch(haptics, { haptics = it; prof.haptics = it; store.saveProfiles(profiles, prof.id) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Invert Y (look)", Modifier.weight(1f))
                        Switch(invert, { invert = it; prof.invertY = it; store.saveProfiles(profiles, prof.id) })
                    }
                }
                Button(onClick = { onNavigate(Screen.Controls) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                    Text("Open Custom Controls editor") }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (category == "Java Tweaks") {
            Panel {
                Text("Java Tweaks", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (inst == null) Text("No instance selected.", color = Color(0xFFC2CED8))
                else {
                    var tick by remember { mutableIntStateOf(0) }
                    Text("Java version for ${inst.name}", color = Color(0xFFC2CED8), fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Auto", "8", "17", "21").forEach { j ->
                            FilterChip(inst.java == j, { inst.java = j; persist(); tick++ },
                                label = { Text(j) }) }
                    }
                    Text("Auto for ${inst.version} = Java ${JavaPicker.javaFor(inst.version)}.",
                        color = Color(0xFFC2CED8), fontSize = 13.sp)
                    var ram by remember(inst.id) { mutableFloatStateOf(inst.ramMb.toFloat()) }
                    Text("RAM ${ram.toInt()} MB", fontSize = 14.sp)
                    Slider(ram, { ram = it }, valueRange = 512f..8192f,
                        onValueChangeFinished = { inst.ramMb = (ram.toInt() / 256) * 256; persist() },
                        modifier = Modifier.fillMaxWidth().height(36.dp))
                    var args by remember(inst.id) { mutableStateOf(inst.jvmArgs) }
                    OutlinedTextField(args, { args = it }, label = { Text("JVM arguments") },
                        modifier = Modifier.fillMaxWidth())
                    Button(onClick = { inst.jvmArgs = args; persist() },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)) { Text("Save JVM args") }
                    if (tick < 0) Text("")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (category == "Experimental") {
            Panel {
                Text("Experimental", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Passed to the game process as environment flags. May break launch - turn off if game exits.",
                    color = Color(0xFFC2CED8), fontSize = 13.sp)
                var expSurface by remember { mutableStateOf(store.expSurface) }
                var expZink by remember { mutableStateOf(store.expZink) }
                var expFps by remember { mutableStateOf(store.expFpsOverlay) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Native surface bridge", fontWeight = FontWeight.Bold)
                        Text("LAMA_EXP_SURFACE for GLFW window surface work.", color = Color(0xFFC2CED8), fontSize = 13.sp)
                    }
                    Switch(expSurface, { expSurface = it; store.expSurface = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Force Zink renderer flag", fontWeight = FontWeight.Bold)
                        Text("LAMA_EXP_ZINK env flag for renderer selection.", color = Color(0xFFC2CED8), fontSize = 13.sp)
                    }
                    Switch(expZink, { expZink = it; store.expZink = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("FPS overlay flag", fontWeight = FontWeight.Bold)
                        Text("Saved preference for in-game overlay.", color = Color(0xFFC2CED8), fontSize = 13.sp)
                    }
                    Switch(expFps, { expFps = it; store.expFpsOverlay = it })
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (category == "Misc") {
        Panel {
            Text("Misc - Theme Studio", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BuiltInThemes.forEach { t -> FilterChip(theme.name == t.name, { onTheme(t) }, label = { Text(t.name) }) }
            }
            Spacer(Modifier.height(12.dp)); Text("Accent", color = Color(0xFFC2CED8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentSwatches.forEach { c ->
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                        .border(2.dp, if (theme.accent == c) Color.White else Color.Transparent, CircleShape)
                        .clickable { onTheme(theme.copy(accent = c, name = "Custom")) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Corner radius ${theme.corner}dp", color = Color(0xFFC2CED8))
            Slider(theme.corner.toFloat(), { onTheme(theme.copy(corner = it.toInt())) }, valueRange = 0f..32f, modifier = Modifier.fillMaxWidth().height(36.dp))
            Text("Background blur ${(theme.blur * 100).toInt()}% · Dim ${(theme.dim * 100).toInt()}%", color = Color(0xFFC2CED8))
            Slider(theme.blur, { onTheme(theme.copy(blur = it)) }, valueRange = 0f..1f, modifier = Modifier.fillMaxWidth().height(36.dp))
            Slider(theme.dim, { onTheme(theme.copy(dim = it)) }, valueRange = 0f..0.9f, modifier = Modifier.fillMaxWidth().height(36.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { bgPicker.launch("image/*") }) { Text("Pick background") }
                OutlinedButton(onClick = { onBg(null) }) { Text("Clear background") }
                OutlinedButton(onClick = { fontPicker.launch("*/*") }) { Text("Import font") }
            }
            Spacer(Modifier.height(10.dp)); Text("Font", color = Color(0xFFC2CED8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LamaFonts.forEach { f ->
                    FilterChip(theme.font == f, { onTheme(theme.copy(font = f)) }, label = { Text(f) }) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(store.themeToJson(theme))) }) { Text("Copy theme JSON") }
                OutlinedButton(onClick = { onTheme(ThemePreset()) }) { Text("Reset to default") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(importText, { importText = it }, label = { Text("Paste theme JSON") }, modifier = Modifier.weight(1f))
                Button(onClick = { runCatching { onTheme(store.themeFromJson(importText)) } }) { Text("Import") }
            }
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Runtime", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            var rtMsg by remember { mutableStateOf("") }
            var rtProg by remember { mutableFloatStateOf(-1f) }
            // No manual Extract button: bundled Java unpacks automatically
            // on first launch and on PLAY (progress on the Play screen).
            var rtTick by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (listOf(8, 17, 21).any { RuntimeManager.isBundled(ctx, it) && !RuntimeManager.isExtracted(ctx, it) }) {
                    kotlinx.coroutines.delay(1500); rtTick++
                }
                rtTick++
            }
            listOf(8, 17, 21).forEach { j ->
                key(rtTick) {
                    Text("Java $j: ${store.runtimeStatus(j)}", color = Color(0xFFD3DEE7), fontSize = 13.sp)
                }
            }
            if (rtProg >= 0f) LinearProgressIndicator(progress = { rtProg }, Modifier.fillMaxWidth())
            if (rtMsg.isNotEmpty()) Text(rtMsg, color = Color(0xFFCFE8FA), fontSize = 14.sp)
            Text("Java 8/17/21 are prepacked and unpack automatically on first launch - no manual step. Renderer, Java version, RAM, resolution and JVM args are per instance (Manage screen).",
                color = Color(0xFFC2CED8), fontSize = 14.sp)
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Log viewer", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(store.log.ifEmpty { "Generated by ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}\nNo logs yet." },
                color = Color(0xFFD3DEE7), fontSize = 12.sp)
        }
        }
        Spacer(Modifier.height(12.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}", color = Color(0xFF93A3B0), fontSize = 12.sp)
    }
}

@Composable
fun AboutScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("About")
        Panel {
            Image(painterResource(R.drawable.lama_logo), "Lama logo", Modifier.size(110.dp))
            Text(Brand.LAUNCHER_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("by ${Brand.AUTHOR}", color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            Text("Version ${Brand.VERSION}. A clean-room Minecraft Java Edition launcher for Android. " +
                "Inspired by the open-source launcher community; no code is reused from any existing launcher.",
                color = Color(0xFFD3DEE7))
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Open Source Licenses", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            listOf(
                "OpenJDK (mobile builds by PojavLauncherTeam/android-openjdk-build-multiarch) - GPLv2 with Classpath Exception",
                "GL4ES renderer (PojavLauncherTeam/gl4es-114-extra) - MIT",
                "LWJGL3 - BSD-3-Clause",
                "FFmpeg - LGPL (source offer in LICENSES.md)",
                "LWJGL - BSD-3-Clause",
                "Mesa 3D - MIT",
                "Jetpack Compose / AndroidX - Apache-2.0",
                "Kotlin - Apache-2.0",
                "Coil - Apache-2.0",
                "Lama Pixel font - OFL 1.1 (derived from Press Start 2P)",
                "Lama Display/Body/Mono fonts - OFL 1.1 (derived from Noto fonts)"
            ).forEach { Text(it, color = Color(0xFFD3DEE7), modifier = Modifier.padding(vertical = 4.dp)) }
            Text("Minecraft is a trademark of Mojang AB. This launcher is not affiliated with Mojang or Microsoft. " +
                "You need a legitimate Minecraft Java Edition account to play online.",
                color = Color(0xFFC2CED8), fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("Crafted by ${Brand.AUTHOR}", color = Color(0xFF93A3B0))
    }
}

// ---------------- Manage: memory, storage, permissions ----------------
// Lama by Its2Pawan. Every number here is read live from the device;
// nothing is sample data.
@Composable
fun ManageScreen(store: Store, instances: MutableList<Instance>, selected: Int, persist: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var sizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var msg by remember { mutableStateOf("") }
    var micMix by remember { mutableStateOf(store.micMix) }

    val am = remember { ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager }
    val memInfo = remember(refresh) { ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) } }
    val totalRamMb = (memInfo.totalMem / (1024 * 1024)).toInt()
    val availRamMb = (memInfo.availMem / (1024 * 1024)).toInt()
    // Safe game RAM cap: at most 60% of device RAM, rounded to 256MB steps.
    val safeMaxMb = remember(totalRamMb) {
        ((totalRamMb * 0.6f).toInt() / 256 * 256).coerceIn(1024, 8192)
    }
    val inst = instances.getOrNull(selected)

    fun granted(perm: String) =
        ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
    var micGranted by remember { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var notifGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS))
    }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var batteryFree by remember {
        mutableStateOf((ctx.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(ctx.packageName))
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { micGranted = it; refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { notifGranted = it; refresh++ }

    LaunchedEffect(refresh, instances.size) {
        sizes = withContext(Dispatchers.IO) {
            val m = mutableMapOf<String, Long>()
            m["cache"] = dirSizeBytes(ctx.cacheDir)
            m["files"] = dirSizeBytes(ctx.filesDir)
            m["replays"] = dirSizeBytes(File(ctx.getExternalFilesDir(null), "replays"))
            instances.forEach { m["inst:" + it.id] =
                dirSizeBytes(File(ctx.filesDir, "instances/" + it.id)) }
            m
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Manage", "Memory, storage and permissions for ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}.")

        Panel {
            Text("Memory", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text("Device RAM ${formatBytes(memInfo.totalMem)} · free now ${formatBytes(memInfo.availMem)}",
                color = Color(0xFFD3DEE7), fontSize = 15.sp)
            Text("Safe game RAM maximum on this device: $safeMaxMb MB (60% of device RAM).",
                color = Color(0xFFC2CED8), fontSize = 14.sp)
            if (inst != null) {
                var ram by remember(inst.id, safeMaxMb) {
                    mutableFloatStateOf(inst.ramMb.coerceAtMost(safeMaxMb).toFloat())
                }
                Spacer(Modifier.height(8.dp))
                Text("${inst.name} RAM: ${ram.toInt()} MB", fontSize = 15.sp)
                Slider(ram, { ram = it }, valueRange = 512f..safeMaxMb.toFloat(),
                    steps = ((safeMaxMb - 512) / 256 - 1).coerceAtLeast(0),
                    onValueChangeFinished = { inst.ramMb = ram.toInt(); persist()
                        msg = "${inst.name} RAM set to ${ram.toInt()} MB." }, modifier = Modifier.fillMaxWidth().height(36.dp))
            } else Text("No instance selected.", color = Color(0xFFC2CED8))
        }
        Spacer(Modifier.height(12.dp))

        GameSettingsPanel(inst, persist)
        Spacer(Modifier.height(12.dp))

        Panel {
            Text("Storage", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text("App files ${formatBytes(sizes["files"] ?: 0)} · cache ${formatBytes(sizes["cache"] ?: 0)} · replays ${formatBytes(sizes["replays"] ?: 0)}",
                color = Color(0xFFD3DEE7), fontSize = 15.sp)
            instances.forEach { i ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(i.name, Modifier.weight(1f), fontSize = 15.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(formatBytes(sizes["inst:" + i.id] ?: 0), color = Color(0xFFC2CED8), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    scope.launch(Dispatchers.IO) {
                        ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        withContext(Dispatchers.Main) { msg = "Cache cleared."; refresh++ }
                    }
                }, Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Clear cache") }
                OutlinedButton(onClick = { store.log = ""; msg = "Logs cleared." },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Clear logs") }
                OutlinedButton(onClick = { refresh++ },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Refresh sizes") }
            }
        }
        Spacer(Modifier.height(12.dp))

        Panel {
            Text("Permissions", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            PermissionRow("Microphone", micGranted,
                "Only for replay mic mix (your voice over clips). Never used otherwise.") {
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Replay mic mix", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(if (micGranted) "Mix microphone audio into replay recordings."
                         else "Grant microphone permission first, then turn this on.",
                        color = Color(0xFFC2CED8), fontSize = 14.sp)
                }
                Switch(checked = micMix && micGranted, enabled = micGranted,
                    onCheckedChange = { micMix = it; store.micMix = it
                        msg = if (it) "Mic mix on for replays." else "Mic mix off." })
            }
            PermissionRow("Notifications", notifGranted,
                "Download progress, replay render progress and recording status.") {
                if (Build.VERSION.SDK_INT >= 33)
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            PermissionRow("Overlay (floating replay button)", overlayGranted,
                "Shows the floating Save Replay button over the game. Optional.") {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        AndroidUri.parse("package:" + ctx.packageName)))
                }
                overlayGranted = Settings.canDrawOverlays(ctx)
            }
            PermissionRow("Battery optimization exemption", batteryFree,
                "Keeps downloads and replay renders running in the background. Optional.") {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        AndroidUri.parse("package:" + ctx.packageName)))
                }
                batteryFree = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .isIgnoringBatteryOptimizations(ctx.packageName)
            }
            Text("After returning from system settings, tap Refresh sizes above to re-check status.",
                color = Color(0xFFC2CED8), fontSize = 13.sp)
        }
        if (msg.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(msg, color = Color(0xFFCFE8FA), fontSize = 15.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}", color = Color(0xFF93A3B0), fontSize = 13.sp)
    }
}

@Composable
private fun PermissionRow(name: String, granted: Boolean, why: String, onAsk: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (granted) Icons.Default.CheckCircle else Icons.Default.Info, name,
            tint = if (granted) Color(0xFF44BD32) else Color(0xFFFFB020))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name + if (granted) " — allowed" else " — not allowed",
                fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(why, color = Color(0xFFC2CED8), fontSize = 14.sp, lineHeight = 19.sp)
        }
        if (!granted) Button(onClick = onAsk, Modifier.defaultMinSize(minHeight = 40.dp)) { Text("Allow") }
    }
}
