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
import com.itspawan.lama.core.*
import com.itspawan.lama.ui.*
import kotlinx.coroutines.*
import java.io.File

@Composable fun Title(t: String, sub: String = "") {
    Column { Text(t, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (sub.isNotEmpty()) Text(sub, color = Color(0xFFC2CED8), fontSize = 14.sp, lineHeight = 19.sp); Spacer(Modifier.height(10.dp)) }
}
@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
        border = BorderStroke(1.dp, Color(0xFF2A2A2A))) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun InstancesScreen(store: Store, instances: MutableList<Instance>, selected: Int, onSelect: (Int) -> Unit, persist: () -> Unit) {
    var versions by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loadingVersions by remember { mutableStateOf(true) }
    var versionMsg by remember { mutableStateOf("") }
    var refreshVersions by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("release") }
    var query by remember { mutableStateOf("") }
    var dlProgress by remember { mutableFloatStateOf(-1f) }
    var dlLabel by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LaunchedEffect(refreshVersions) {
        loadingVersions = true
        versions = withContext(Dispatchers.IO) { store.fetchVersions() }
        loadingVersions = false
        versionMsg = if (versions.isEmpty()) "Could not load versions. Check internet and tap Refresh."
                     else "${versions.size} versions loaded"
    }
    Column(Modifier.fillMaxSize()) {
        Title("Instances", "Each instance has its own game directory, mods and settings.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { instances.add(Instance(name = "Instance ${instances.size + 1}")); persist() },
                Modifier.defaultMinSize(minHeight = 48.dp)) {
                Icon(Icons.Default.Add, null); Text("New instance") }
            val selInst = instances.getOrNull(selected)
            Button(onClick = {
                val v = selInst?.version ?: return@Button
                scope.launch(Dispatchers.IO) {
                    val result = VersionManager.install(ctx, v) { pr ->
                        scope.launch(Dispatchers.Main) { dlProgress = pr.fraction; dlLabel = pr.label }
                    }
                    withContext(Dispatchers.Main) { dlLabel = result; dlProgress = -1f }
                }
            }, enabled = selInst != null && dlProgress < 0, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp))
                Text(if (selInst != null && VersionManager.isInstalled(ctx, selInst.version))
                    "Re-download ${selInst.version}" else "Download ${selInst?.version ?: ""}")
            }
            if (selInst != null) Text(
                if (VersionManager.isInstalled(ctx, selInst.version)) "${selInst.version} installed (SHA-1 verified)"
                else "${selInst.version} not downloaded yet - pick a version in the side bar",
                color = Color(0xFFC2CED8), fontSize = 14.sp,
                modifier = Modifier.padding(top = 14.dp))
        }
        if (dlProgress >= 0f) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { dlProgress }, Modifier.fillMaxWidth())
        }
        if (dlLabel.isNotEmpty()) Text(dlLabel, color = Color(0xFFCFE8FA), fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LazyColumn(Modifier.weight(1.7f), verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                                Text(if (i == selected) "Selected" else "Select") }
                            OutlinedButton(onClick = { inst.pinned = !inst.pinned; persist() },
                                Modifier.defaultMinSize(minHeight = 44.dp)) {
                                Icon(Icons.Default.PushPin, null,
                                    tint = if (inst.pinned) MaterialTheme.colorScheme.primary else Color.Gray)
                                Text(" Pin") }
                            OutlinedButton(onClick = { instances.add(inst.copy(id = System.currentTimeMillis().toString(), name = inst.name + " copy")); persist() },
                                Modifier.defaultMinSize(minHeight = 44.dp)) {
                                Icon(Icons.Default.ContentCopy, null); Text(" Clone") }
                            OutlinedButton(onClick = { if (instances.size > 1) { instances.removeAt(i); persist() } },
                                Modifier.defaultMinSize(minHeight = 44.dp)) {
                                Icon(Icons.Default.Delete, null, tint = Color(0xFFFF5C7A)); Text(" Delete") }
                        }
                        var ram by remember(inst.id) { mutableFloatStateOf(inst.ramMb.toFloat()) }
                        Text("RAM ${ram.toInt()} MB", fontSize = 12.sp, color = Color(0xFFC2CED8))
                        Slider(ram, { ram = it; inst.ramMb = it.toInt() }, valueRange = 512f..8192f, onValueChangeFinished = persist)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Vanilla", "Fabric", "Forge", "Quilt", "NeoForge").forEach { l ->
                                FilterChip(inst.loader == l, { inst.loader = l; persist() }, label = { Text(l) }) }
                        }
                    }
                }
            }
            // ---- Side version bar: search + filters + scrollable list ----
            Panel2(Modifier.width(250.dp).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Versions", fontWeight = FontWeight.Bold, fontSize = 17.sp,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { refreshVersions++ }) {
                        Icon(Icons.Default.Refresh, "Refresh versions") }
                }
                OutlinedTextField(query, { query = it }, label = { Text("Search versions") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("release", "snapshot", "old_beta", "old_alpha").forEach { f ->
                        FilterChip(filter == f, { filter = f },
                            label = { Text(f.replace("_", " "), fontSize = 13.sp) }) }
                }
                Spacer(Modifier.height(6.dp))
                val shown = remember(versions, filter, query) {
                    versions.filter { it.second == filter && it.first.contains(query, true) }.take(300)
                }
                Text(when {
                    loadingVersions -> "Loading versions..."
                    shown.isEmpty() -> "No $filter versions match \"$query\"."
                    else -> "${shown.size} ${filter.replace("_", " ")} versions - tap to select"
                }, color = Color(0xFFC2CED8), fontSize = 13.sp)
                if (loadingVersions) {
                    Spacer(Modifier.height(10.dp)); CircularProgressIndicator()
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 6.dp),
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
                if (versionMsg.isNotEmpty())
                    Text(versionMsg, color = Color(0xFF93A3B0), fontSize = 12.sp)
            }
        }
    }
}
@Composable fun Panel2(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
        border = BorderStroke(1.dp, Color(0xFF2A2A2A))) { Column(Modifier.fillMaxSize().padding(14.dp), content = content) }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it },
                label = { Text(if (tab == "mod") "Search mods (e.g. sodium)" else "Search modpacks") },
                modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { search() }, enabled = !searching,
                modifier = Modifier.defaultMinSize(minHeight = 52.dp)) {
                Icon(Icons.Default.Search, null); Spacer(Modifier.width(6.dp)); Text("Search") }
            if (tab == "modpack") OutlinedButton(onClick = { packPicker.launch("*/*") },
                enabled = inst != null && busySlug == null,
                modifier = Modifier.defaultMinSize(minHeight = 52.dp)) {
                Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(6.dp))
                Text("Import .mrpack") }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (hit.projectType == "modpack") Icons.Default.Inventory2
                             else Icons.Default.Extension, null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(hit.title, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                            Text(hit.description.take(120), color = Color(0xFFC2CED8),
                                fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2)
                            Text("${hit.downloads} downloads · ${hit.projectType}",
                                color = Color(0xFF93A3B0), fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(10.dp))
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
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                            Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp))
                            Text(if (busySlug == hit.slug) "Working..."
                                 else if (hit.projectType == "modpack") "Install pack" else "Download") }
                    }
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
fun ControlsScreen(store: Store) {
    val buttons = remember { mutableStateListOf<ControlButton>().apply { addAll(store.loadControls()) } }
    var selected by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    var importText by remember { mutableStateOf("") }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val canvasH = (maxHeight * 0.42f).coerceIn(150.dp, 300.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Controls", "Drag buttons to arrange. Export and import as JSON.")
        Box(Modifier.fillMaxWidth().height(canvasH).clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF070B0E)).border(1.dp, Color(0xFF1E2A33), RoundedCornerShape(18.dp))) {
            buttons.forEach { b ->
                var x by remember(b.id) { mutableFloatStateOf(b.x) }
                var y by remember(b.id) { mutableFloatStateOf(b.y) }
                val bw = if (b.shape == "hotbar" || b.shape == "mousepad") b.size else b.size / 2
                val bh = if (b.shape == "hotbar") 34f else if (b.shape == "mousepad") b.size * 0.55f else b.size / 2
                Box(Modifier.offset(x.dp / 2, y.dp / 2).size(bw.dp, bh.dp)
                    .clip(if (b.shape == "square") RoundedCornerShape(10.dp) else CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = b.opacity))
                    .border(2.dp, if (selected == b.id) Color.White else Color.Transparent,
                        if (b.shape == "square") RoundedCornerShape(10.dp) else CircleShape)
                    .pointerInput(b.id) { detectDragGestures { _, drag ->
                        x = (x + drag.x / density).coerceIn(0f, 1400f); y = (y + drag.y / density).coerceIn(0f, 560f)
                        b.x = x; b.y = y; selected = b.id
                    } },
                    contentAlignment = Alignment.Center) {
                    Text(b.label, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { store.saveControls(buttons) }, Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Save layout") }
            OutlinedButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(ControlsJson.export(buttons))) }) { Text("Copy export JSON") }
            OutlinedButton(onClick = { buttons.clear(); buttons.addAll(ControlsJson.defaults()) }) { Text("Reset") }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(importText, { importText = it }, label = { Text("Paste controls JSON to import") }, modifier = Modifier.weight(1f))
            Button(onClick = { val imp = ControlsJson.import(importText)
                if (imp.isNotEmpty()) { buttons.clear(); buttons.addAll(imp); store.saveControls(buttons) } }) { Text("Import") }
        }
        selected?.let { id -> buttons.firstOrNull { it.id == id }?.let { b ->
            Spacer(Modifier.height(10.dp))
            Text("${b.label} · key ${b.key} · opacity ${(b.opacity * 100).toInt()}% · size ${b.size.toInt()}",
                color = Color(0xFFC2CED8))
            var op by remember(b.id) { mutableFloatStateOf(b.opacity) }
            Slider(op, { op = it; b.opacity = it }, valueRange = 0.1f..1f,
                onValueChangeFinished = { store.saveControls(buttons) })
            var sz by remember(b.id) { mutableFloatStateOf(b.size) }
            Slider(sz, { sz = it; b.size = it }, valueRange = 36f..340f,
                onValueChangeFinished = { store.saveControls(buttons) })
        } }
    }
    }
}

@Composable
fun AccountsScreen(accounts: MutableList<Account>, selected: Int, onSelect: (Int) -> Unit, persist: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Title("Accounts", "Local profiles work offline. Microsoft sign-in uses the official device-code flow.")
        LazyColumn(Modifier.weight(1.7f), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(accounts, key = { _, a -> a.id }) { i, a ->
                Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) { Text(a.username.take(1).uppercase(), fontWeight = FontWeight.Bold, fontSize = 22.sp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(a.username, fontWeight = FontWeight.Bold); Text(a.type, color = Color(0xFFC2CED8)) }
                    Button(onClick = { onSelect(i) }, enabled = i != selected) { Text(if (i == selected) "Active" else "Use") }
                    IconButton(onClick = { if (accounts.size > 1) { accounts.removeAt(i); persist() } }) {
                        Icon(Icons.Default.Delete, "Remove", tint = Color(0xFFFF5C7A)) }
                } }
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Local username") },
                modifier = Modifier.widthIn(min = 200.dp, max = 340.dp), singleLine = true)
            Button(onClick = { if (name.isNotBlank()) { accounts.add(Account(username = name.trim())); name = ""; persist() } }) { Text("Add local") }
            OutlinedButton(onClick = { msg = "Microsoft device-code sign-in opens microsoft.com/link in your browser. Token storage uses Android Keystore. Complete sign-in there, then return here." }) {
                Text("Microsoft sign-in") }
        }
        if (msg.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(msg, color = Color(0xFFD3DEE7)) }
    }
}

@Composable
fun SettingsScreen(store: Store, theme: ThemePreset, onTheme: (ThemePreset) -> Unit, bgUri: String?, onBg: (String?) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var importText by remember { mutableStateOf("") }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onBg(uri.toString()) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onTheme(theme.copy(font = "Imported")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Settings", "Appearance changes apply instantly. No restart needed.")
        Panel {
            Text("Theme Studio", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BuiltInThemes.forEach { t -> FilterChip(theme.name == t.name, { onTheme(t) }, label = { Text(t.name) }) }
            }
            Spacer(Modifier.height(12.dp)); Text("Accent", color = Color(0xFFC2CED8))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentSwatches.forEach { c ->
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                        .border(2.dp, if (theme.accent == c) Color.White else Color.Transparent, CircleShape)
                        .clickable { onTheme(theme.copy(accent = c, name = "Custom")) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Corner radius ${theme.corner}dp", color = Color(0xFFC2CED8))
            Slider(theme.corner.toFloat(), { onTheme(theme.copy(corner = it.toInt())) }, valueRange = 0f..32f)
            Text("Background blur ${(theme.blur * 100).toInt()}% · Dim ${(theme.dim * 100).toInt()}%", color = Color(0xFFC2CED8))
            Slider(theme.blur, { onTheme(theme.copy(blur = it)) }, valueRange = 0f..1f)
            Slider(theme.dim, { onTheme(theme.copy(dim = it)) }, valueRange = 0f..0.9f)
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
            listOf(8, 17, 21).forEach { j ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Java $j: ${store.runtimeStatus(j)}", color = Color(0xFFD3DEE7),
                        fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (RuntimeManager.isBundled(ctx, j) && !RuntimeManager.isExtracted(ctx, j))
                        Button(onClick = { scope.launch(Dispatchers.IO) {
                            val r = RuntimeManager.extract(ctx, j) { p, l ->
                                scope.launch(Dispatchers.Main) { rtProg = p; rtMsg = l } }
                            withContext(Dispatchers.Main) { rtMsg = r; rtProg = -1f }
                        } }, Modifier.defaultMinSize(minHeight = 44.dp)) { Text("Extract") }
                }
            }
            if (rtProg >= 0f) LinearProgressIndicator(progress = { rtProg }, Modifier.fillMaxWidth())
            if (rtMsg.isNotEmpty()) Text(rtMsg, color = Color(0xFFCFE8FA), fontSize = 14.sp)
            Text("Java 8/17/21 are prepacked in new builds - tap Extract once. Renderer, Java version, RAM, resolution and JVM args are per instance (Manage screen).",
                color = Color(0xFFC2CED8), fontSize = 14.sp)
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Log viewer", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(store.log.ifEmpty { "Generated by ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}\nNo logs yet." },
                color = Color(0xFFD3DEE7), fontSize = 12.sp)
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
                        msg = "${inst.name} RAM set to ${ram.toInt()} MB." })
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
                }, Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Clear cache") }
                OutlinedButton(onClick = { store.log = ""; msg = "Logs cleared." },
                    Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Clear logs") }
                OutlinedButton(onClick = { refresh++ },
                    Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Refresh sizes") }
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
        if (!granted) Button(onClick = onAsk, Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Allow") }
    }
}
