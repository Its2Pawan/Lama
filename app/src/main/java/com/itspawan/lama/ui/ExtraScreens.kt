@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

// Lama by Its2Pawan - file manager, download-by-link, game settings.
// Clean-room; Pojav-style settings layout as feature reference only.
package com.itspawan.lama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.itspawan.lama.core.*
import kotlinx.coroutines.*
import java.io.File
import java.net.URLDecoder

fun instanceDir(ctx: android.content.Context, inst: Instance) =
    File(ctx.filesDir, "instances/" + inst.id).apply {
        listOf("mods", "resourcepacks", "shaderpacks", "saves", "config", "screenshots")
            .forEach { File(this, it).mkdirs() }
    }

// ---------------- File manager ----------------
@Composable
fun FilesScreen(inst: Instance?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember(inst?.id) {
        if (inst != null) instanceDir(ctx, inst) else File(ctx.filesDir, "instances") }
    var current by remember(inst?.id) { mutableStateOf(root) }
    var refresh by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<Pair<File, Long>>>(emptyList()) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(current, refresh) {
        entries = withContext(Dispatchers.IO) {
            (current.listFiles()?.toList() ?: emptyList())
                .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                .map { it to dirSizeBytes(it) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Title("Files", "${inst?.name ?: "No instance"} game directory. Mods, resource packs, shader packs and saves live here.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("mods", "resourcepacks", "shaderpacks", "saves", "config", "screenshots").forEach { d ->
                FilterChip(current == File(root, d), { current = File(root, d) }, label = { Text(d) })
            }
            if (current != root) OutlinedButton(onClick = { current = current.parentFile ?: root },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                Icon(Icons.Default.ArrowUpward, null); Text(" Up") }
        }
        Text(current.absolutePath, color = Color(0xFF93A3B0), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) Text("Empty folder. Use the Download screen to add files by link.",
            color = Color(0xFFC2CED8), fontSize = 15.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            items(entries, key = { it.first.absolutePath }) { (f, size) ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (f.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                            null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).clickable(enabled = f.isDirectory) { current = f }) {
                            Text(f.name, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                            Text(formatBytes(size) + if (f.isDirectory) " · folder" else "",
                                color = Color(0xFFC2CED8), fontSize = 13.sp)
                        }
                        IconButton(onClick = { renameTarget = f; renameText = f.name }) {
                            Icon(Icons.Default.Edit, "Rename") }
                        IconButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val ok = f.deleteRecursively()
                                withContext(Dispatchers.Main) {
                                    msg = if (ok) "Deleted ${f.name}" else "Could not delete ${f.name}"
                                    refresh++
                                }
                            }
                        }) { Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF5C7A)) }
                    }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = Color(0xFFCFE8FA), fontSize = 14.sp)
    }
    renameTarget?.let { target ->
        AlertDialog(onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(renameText, { renameText = it }, singleLine = true) },
            confirmButton = { Button(onClick = {
                val dest = File(target.parentFile, renameText.trim())
                msg = if (renameText.isNotBlank() && target.renameTo(dest))
                    "Renamed to ${dest.name}" else "Rename failed"
                renameTarget = null; refresh++
            }) { Text("Rename") } },
            dismissButton = { OutlinedButton(onClick = { renameTarget = null }) { Text("Cancel") } })
    }
}

// ---------------- Download by link (curl-style) ----------------
@Composable
fun DownloadScreen(inst: Instance?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("mods") }
    var progress by remember { mutableFloatStateOf(-1f) }
    var label by remember { mutableStateOf("") }
    val folders = listOf("mods", "resourcepacks", "shaderpacks", "saves", "downloads", "runtime")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Download by link",
            "Paste a direct file URL, like curl. Resume and SHA-1 check included. " +
            "Only download mods/files you have the right to use.")
        Panel {
            OutlinedTextField(url, { url = it }, label = { Text("https://.../file.jar") },
                modifier = Modifier.fillMaxWidth(), singleLine = false)
            Spacer(Modifier.height(10.dp))
            Text("Save to", color = Color(0xFFC2CED8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                folders.forEach { f ->
                    FilterChip(folder == f, { folder = f }, label = { Text(f) }) }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(sha, { sha = it }, label = { Text("Expected SHA-1 (optional)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val u = url.trim()
                if (!u.startsWith("http")) { label = "Paste a valid http(s) link first."; return@Button }
                val name = URLDecoder.decode(u.substringBefore('?').substringAfterLast('/'), "UTF-8")
                    .ifEmpty { "download.bin" }
                val destDir = when (folder) {
                    "downloads" -> File(ctx.getExternalFilesDir(null), "downloads")
                    "runtime" -> File(ctx.filesDir, "runtimes/imported")
                    else -> if (inst != null) File(instanceDir(ctx, inst), folder)
                            else File(ctx.filesDir, folder)
                }.apply { mkdirs() }
                val dest = File(destDir, name)
                scope.launch(Dispatchers.IO) {
                    withContext(Dispatchers.Main) { progress = 0f; label = "Downloading $name" }
                    val ok = VersionManager.download(u, dest, sha.trim().ifEmpty { null }) { d, t ->
                        scope.launch(Dispatchers.Main) {
                            progress = if (t > 0) d.toFloat() / t else 0f
                            label = "$name · ${formatBytes(d)}" +
                                if (t > 0) " / ${formatBytes(t)}" else ""
                        }
                    }
                    withContext(Dispatchers.Main) {
                        progress = -1f
                        label = if (ok) "Saved to ${dest.absolutePath} (${formatBytes(dest.length())})"
                                else "Download failed or SHA-1 mismatch. Partial file kept for resume - tap Download again."
                    }
                }
            }, enabled = progress < 0, modifier = Modifier.defaultMinSize(minHeight = 52.dp)) {
                Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp))
                Text("Download") }
            if (progress >= 0f) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
            }
            if (label.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(label, color = Color(0xFFCFE8FA), fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}", color = Color(0xFF93A3B0), fontSize = 13.sp)
    }
}

// ---------------- Game settings (Pojav-style, clean-room) ----------------
@Composable
fun GameSettingsPanel(inst: Instance?, persist: () -> Unit) {
    Panel {
        Text("Game settings", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (inst == null) { Text("No instance selected.", color = Color(0xFFC2CED8)); return@Panel }
        Spacer(Modifier.height(6.dp))
        Text("Renderer (per instance)", color = Color(0xFFC2CED8), fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Auto", "GL4ES", "Zink (Vulkan)", "ANGLE", "VirGL").forEach { r ->
                FilterChip(inst.renderer == r, { inst.renderer = r; persist() }, label = { Text(r) }) }
        }
        Text(when (inst.renderer) {
            "GL4ES" -> "GL4ES: best compatibility for older versions and mods."
            "Zink (Vulkan)" -> "Zink: OpenGL over Vulkan, faster on many modern GPUs."
            "ANGLE" -> "ANGLE: OpenGL ES translation layer, good fallback."
            "VirGL" -> "VirGL: virtual GPU path, slowest, last resort."
            else -> "Auto: picks by device GPU and Minecraft version."
        }, color = Color(0xFFC2CED8), fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text("Java version (per instance)", color = Color(0xFFC2CED8), fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Auto", "8", "17", "21").forEach { j ->
                FilterChip(inst.java == j, { inst.java = j; persist() }, label = { Text(j) }) }
        }
        Text("Auto for ${inst.version} = Java ${JavaPicker.javaFor(inst.version)}.",
            color = Color(0xFFC2CED8), fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        var scale by remember(inst.id) { mutableFloatStateOf(inst.resolutionScale.toFloat()) }
        Text("Resolution scale ${scale.toInt()}% (lower = more FPS)", fontSize = 14.sp)
        Slider(scale, { scale = it }, valueRange = 25f..100f,
            onValueChangeFinished = { inst.resolutionScale = scale.toInt(); persist() }, modifier = Modifier.fillMaxWidth().height(36.dp))
        Text("JVM arguments", color = Color(0xFFC2CED8), fontSize = 14.sp)
        var args by remember(inst.id) { mutableStateOf(inst.jvmArgs) }
        OutlinedTextField(args, { args = it }, modifier = Modifier.fillMaxWidth(), singleLine = false)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 6.dp)) {
            listOf(
                "Balanced" to "-XX:+UseG1GC",
                "Performance" to "-XX:+UseG1GC -XX:MaxGCPauseMillis=50 -XX:+ParallelRefProcEnabled",
                "Low memory" to "-XX:+UseSerialGC -Xss512k"
            ).forEach { (name, preset) ->
                FilterChip(args == preset, { args = preset }, label = { Text(name) }) }
            Button(onClick = { inst.jvmArgs = args; persist() },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)) { Text("Save args") }
        }
    }
}
