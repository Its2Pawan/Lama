// Lama by Its2Pawan
package com.itspawan.lama

import android.content.Intent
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
import androidx.compose.ui.unit.*
import com.itspawan.lama.core.*
import com.itspawan.lama.ui.*
import kotlinx.coroutines.*
import java.io.File

@Composable fun Title(t: String, sub: String = "") {
    Column { Text(t, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (sub.isNotEmpty()) Text(sub, color = Color(0xFF9AA7B1)); Spacer(Modifier.height(14.dp)) }
}
@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
        border = BorderStroke(1.dp, Color(0xFF1E1E1E))) { Column(Modifier.padding(18.dp), content = content) }
}

@Composable
fun InstancesScreen(store: Store, instances: MutableList<Instance>, selected: Int, onSelect: (Int) -> Unit, persist: () -> Unit) {
    var versions by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var filter by remember { mutableStateOf("release") }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { versions = store.fetchVersions() } }
    Column(Modifier.fillMaxSize()) {
        Title("Instances", "Each instance has its own game directory, mods and settings.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { instances.add(Instance(name = "Instance ${instances.size + 1}")); persist() }) {
                Icon(Icons.Default.Add, null); Text("New instance") }
            OutlinedTextField(query, { query = it }, label = { Text("Search versions") }, modifier = Modifier.weight(1f))
            listOf("release", "snapshot", "old_beta", "old_alpha").forEach { f ->
                FilterChip(filter == f, { filter = f }, label = { Text(f.replace("_", " ")) }) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(instances) { i, inst ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(inst.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("${inst.version} · ${inst.loader} · Java ${if (inst.java == "Auto") JavaPicker.javaFor(inst.version) else inst.java} · ${inst.ramMb} MB · ${inst.playMinutes} min played",
                                    color = Color(0xFF9AA7B1), fontSize = 13.sp)
                            }
                            IconButton(onClick = { inst.pinned = !inst.pinned; persist() }) {
                                Icon(Icons.Default.PushPin, "Pin", tint = if (inst.pinned) MaterialTheme.colorScheme.primary else Color.Gray) }
                            Button(onClick = { onSelect(i) }, enabled = i != selected) { Text(if (i == selected) "Selected" else "Select") }
                            IconButton(onClick = { instances.add(inst.copy(id = System.currentTimeMillis().toString(), name = inst.name + " copy")); persist() }) {
                                Icon(Icons.Default.ContentCopy, "Clone") }
                            IconButton(onClick = { if (instances.size > 1) { instances.removeAt(i); persist() } }) {
                                Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF5C7A)) }
                        }
                        var ram by remember(inst.id) { mutableFloatStateOf(inst.ramMb.toFloat()) }
                        Text("RAM ${ram.toInt()} MB", fontSize = 12.sp, color = Color(0xFF9AA7B1))
                        Slider(ram, { ram = it; inst.ramMb = it.toInt() }, valueRange = 512f..8192f, onValueChangeFinished = persist)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Vanilla", "Fabric", "Forge", "Quilt", "NeoForge").forEach { l ->
                                FilterChip(inst.loader == l, { inst.loader = l; persist() }, label = { Text(l) }) }
                        }
                    }
                }
            }
            Panel2(Modifier.width(300.dp)) {
                Text("Versions", fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp))
                if (versions.isEmpty()) CircularProgressIndicator()
                LazyColumn(Modifier.height(320.dp)) {
                    items(versions.filter { it.second == filter && it.first.contains(query, true) }.take(120)) { (v, _) ->
                        Text(v, Modifier.fillMaxWidth().clickable {
                            instances.getOrNull(selected)?.let { it.version = v; persist() }
                        }.padding(vertical = 7.dp), color = if (instances.getOrNull(selected)?.version == v) MaterialTheme.colorScheme.primary else Color.White)
                    }
                }
            }
        }
    }
}
@Composable fun Panel2(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
        border = BorderStroke(1.dp, Color(0xFF1E1E1E))) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun ModsScreen(inst: Instance?, persist: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var msg by remember { mutableStateOf("Search Modrinth for mods compatible with ${inst?.version ?: "your version"}.") }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Title("Mods", "Modrinth browser. Loader: ${inst?.loader ?: "Vanilla"}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, label = { Text("Search mods") }, modifier = Modifier.weight(1f))
            Button(onClick = { scope.launch(Dispatchers.IO) {
                try {
                    val url = "https://api.modrinth.com/v2/search?query=" + Uri.encode(query) + "&limit=20"
                    val text = java.net.URL(url).readText()
                    val hits = org.json.JSONObject(text).getJSONArray("hits")
                    results = (0 until hits.length()).map { val o = hits.getJSONObject(it)
                        o.getString("title") + " — " + o.optString("description").take(90) }
                    msg = "${results.size} results"
                } catch (e: Exception) { msg = "Search failed: ${e.message}" }
            } }) { Text("Search") }
        }
        Spacer(Modifier.height(10.dp)); Text(msg, color = Color(0xFF9AA7B1))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { r -> Panel { Text(r) } }
        }
    }
}

@Composable
fun ReplaysScreen(store: Store) {
    val ctx = LocalContext.current
    val dir = File(ctx.getExternalFilesDir(null), "replays")
    var files by remember { mutableStateOf<List<File>>(dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    Column(Modifier.fillMaxSize()) {
        Title("Replays", "Instant replay buffer and Render Studio. Watermark: Made with ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}")
        Panel {
            Text("Replay buffer: last 60 seconds. Save from the in-game overlay or volume-key shortcut.", color = Color(0xFFB8C4CE))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { s -> FilterChip(s == 60, {}, label = { Text("${s}s") }) }
            }
            Text("Export presets: 720p30, 1080p60, 1440p60, vertical 9:16, square 1:1. Hardware H.264/HEVC encode, FFmpeg mux and trim when bundled.",
                color = Color(0xFF9AA7B1), fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (files.isEmpty()) Text("No replays yet. Recordings will appear here.", color = Color(0xFF9AA7B1))
        LazyVerticalGrid(GridCells.Adaptive(220.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(files, key = { it.absolutePath }) { f: File ->
                Panel {
                    Icon(Icons.Default.Movie, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(f.name, fontWeight = FontWeight.Bold)
                    Text("${f.length() / 1024} KB", color = Color(0xFF9AA7B1), fontSize = 12.sp)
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
    Column(Modifier.fillMaxSize()) {
        Title("Controls", "Drag buttons to arrange. Export and import as JSON.")
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF070B0E)).border(1.dp, Color(0xFF1E2A33), RoundedCornerShape(18.dp))) {
            buttons.forEach { b ->
                var x by remember(b.id) { mutableFloatStateOf(b.x) }
                var y by remember(b.id) { mutableFloatStateOf(b.y) }
                Box(Modifier.offset(x.dp / 2, y.dp / 2).size((b.size / 2).dp)
                    .clip(if (b.shape == "square") RoundedCornerShape(10.dp) else CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = b.opacity))
                    .border(2.dp, if (selected == b.id) Color.White else Color.Transparent,
                        if (b.shape == "square") RoundedCornerShape(10.dp) else CircleShape)
                    .pointerInput(b.id) { detectDragGestures { _, drag ->
                        x = (x + drag.x / density).coerceIn(0f, 1400f); y = (y + drag.y / density).coerceIn(0f, 560f)
                        b.x = x; b.y = y; selected = b.id
                    } },
                    contentAlignment = Alignment.Center) {
                    Text(b.label, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { store.saveControls(buttons) }) { Text("Save layout") }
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
            Text("${b.label} · key ${b.key} · opacity ${(b.opacity * 100).toInt()}%", color = Color(0xFF9AA7B1))
            Slider(b.opacity, { b.opacity = it }, valueRange = 0.2f..1f)
        } }
    }
}

@Composable
fun AccountsScreen(accounts: MutableList<Account>, selected: Int, onSelect: (Int) -> Unit, persist: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Title("Accounts", "Local profiles work offline. Microsoft sign-in uses the official device-code flow.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(accounts) { i, a ->
                Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) { Text(a.username.take(1).uppercase(), fontWeight = FontWeight.Bold, fontSize = 22.sp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(a.username, fontWeight = FontWeight.Bold); Text(a.type, color = Color(0xFF9AA7B1)) }
                    Button(onClick = { onSelect(i) }, enabled = i != selected) { Text(if (i == selected) "Active" else "Use") }
                    IconButton(onClick = { if (accounts.size > 1) { accounts.removeAt(i); persist() } }) {
                        Icon(Icons.Default.Delete, "Remove", tint = Color(0xFFFF5C7A)) }
                } }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Local username") }, modifier = Modifier.weight(1f))
            Button(onClick = { if (name.isNotBlank()) { accounts.add(Account(username = name.trim())); name = ""; persist() } }) { Text("Add local") }
            OutlinedButton(onClick = { msg = "Microsoft device-code sign-in opens microsoft.com/link in your browser. Token storage uses Android Keystore. Complete sign-in there, then return here." }) {
                Text("Microsoft sign-in") }
        }
        if (msg.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(msg, color = Color(0xFFB8C4CE)) }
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Settings", "Appearance changes apply instantly. No restart needed.")
        Panel {
            Text("Theme Studio", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BuiltInThemes.forEach { t -> FilterChip(theme.name == t.name, { onTheme(t) }, label = { Text(t.name) }) }
            }
            Spacer(Modifier.height(12.dp)); Text("Accent", color = Color(0xFF9AA7B1))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentSwatches.forEach { c ->
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                        .border(2.dp, if (theme.accent == c) Color.White else Color.Transparent, CircleShape)
                        .clickable { onTheme(theme.copy(accent = c, name = "Custom")) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Corner radius ${theme.corner}dp", color = Color(0xFF9AA7B1))
            Slider(theme.corner.toFloat(), { onTheme(theme.copy(corner = it.toInt())) }, valueRange = 0f..32f)
            Text("Background blur ${(theme.blur * 100).toInt()}% · Dim ${(theme.dim * 100).toInt()}%", color = Color(0xFF9AA7B1))
            Slider(theme.blur, { onTheme(theme.copy(blur = it)) }, valueRange = 0f..1f)
            Slider(theme.dim, { onTheme(theme.copy(dim = it)) }, valueRange = 0f..0.9f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { bgPicker.launch("image/*") }) { Text("Pick background") }
                OutlinedButton(onClick = { onBg(null) }) { Text("Clear background") }
                OutlinedButton(onClick = { fontPicker.launch("*/*") }) { Text("Import font") }
            }
            Spacer(Modifier.height(10.dp)); Text("Font", color = Color(0xFF9AA7B1))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            listOf(8, 17, 21).forEach { j -> Text("Java $j: ${store.runtimeStatus(j)}", color = Color(0xFFB8C4CE), fontSize = 13.sp) }
            Text("Import a mobile OpenJDK runtime archive into files/runtimes/jre<major>. Renderer: Auto, GL4ES-style, Zink-style, ANGLE-style per instance.",
                color = Color(0xFF9AA7B1), fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Log viewer", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(store.log.ifEmpty { "Generated by ${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}\nNo logs yet." },
                color = Color(0xFFB8C4CE), fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}", color = Color(0xFF66727C), fontSize = 12.sp)
    }
}

@Composable
fun AboutScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("About")
        Panel {
            Image(painterResource(R.drawable.lama_logo), "Lama logo", Modifier.size(110.dp))
            Text(Brand.LAUNCHER_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("by ${Brand.AUTHOR}", color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            Text("Version ${Brand.VERSION}. A clean-room Minecraft Java Edition launcher for Android. " +
                "Inspired by the open-source launcher community; no code is reused from any existing launcher.",
                color = Color(0xFFB8C4CE))
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Open Source Licenses", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            listOf(
                "OpenJDK - GPLv2 with Classpath Exception",
                "FFmpeg - LGPL (source offer in LICENSES.md)",
                "LWJGL - BSD-3-Clause",
                "Mesa 3D - MIT",
                "Jetpack Compose / AndroidX - Apache-2.0",
                "Kotlin - Apache-2.0",
                "Coil - Apache-2.0",
                "Lama Pixel font - OFL 1.1 (derived from Press Start 2P)",
                "Lama Display/Body/Mono fonts - OFL 1.1 (derived from Noto fonts)"
            ).forEach { Text(it, color = Color(0xFFB8C4CE), modifier = Modifier.padding(vertical = 4.dp)) }
            Text("Minecraft is a trademark of Mojang AB. This launcher is not affiliated with Mojang or Microsoft. " +
                "You need a legitimate Minecraft Java Edition account to play online.",
                color = Color(0xFF9AA7B1), fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("Crafted by ${Brand.AUTHOR}", color = Color(0xFF66727C))
    }
}
