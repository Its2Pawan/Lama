@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

// Lama by Its2Pawan - full controls manager (clean-room, Pojav-type reference only)
package com.itspawan.lama

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.itspawan.lama.core.*
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ControlsScreen(store: Store, instances: MutableList<Instance>, persist: () -> Unit) {
    val profiles = remember { mutableStateListOf<ControlProfile>().apply { addAll(store.loadProfiles()) } }
    var active by remember { mutableIntStateOf(
        profiles.indexOfFirst { it.id == store.activeProfileId }.coerceAtLeast(0)) }
    var tick by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var snap by remember { mutableStateOf(true) }
    var testMode by remember { mutableStateOf(false) }
    var testLog by remember { mutableStateOf("Test mode: tap / drag controls to preview them.") }
    var importText by remember { mutableStateOf("") }
    var pickerFor by remember { mutableStateOf<String?>(null) } // button id or "gp:<pad>"
    val undoStack = remember { mutableStateListOf<String>() }
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    var fileMsg by remember { mutableStateOf("") }
    val profile = profiles.getOrNull(active) ?: profiles.first()
    @Suppress("UNUSED_EXPRESSION") tick // recompose trigger after in-place edits

    fun save() { store.saveProfiles(profiles, profile.id); store.activeProfileId = profile.id; tick++ }
    fun snapshot() { undoStack.add(ControlsJson.exportProfile(profile)); if (undoStack.size > 30) undoStack.removeAt(0) }
    fun changed() = save()
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(ControlsJson.exportProfile(profile).toByteArray()) }
            fileMsg = "Exported " + profile.name + " controls JSON"
        } catch (e: Exception) { fileMsg = "Export failed: " + e.message }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
            val p = ControlsJson.importProfile(text)
            if (p != null) { profiles.add(p); active = profiles.lastIndex; save(); fileMsg = "Imported " + p.name + " (" + p.buttons.size + " controls)" }
            else fileMsg = "Import failed: not a Lama or Pojav controls JSON"
        } catch (e: Exception) { fileMsg = "Import failed: " + e.message }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title("Controls", "Profiles, drag editor, keybinds, gamepad and live preview - Pojav-style, built for Lama.")

        // ---- Profiles ----
        Text("Control profiles", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            profiles.forEachIndexed { i, p ->
                FilterChip(selected = i == active, onClick = { active = i; selected = null; save() },
                    label = { Text(p.name, maxLines = 1) })
            }
        }
        Spacer(Modifier.height(8.dp))
        var rename by remember(profile.id) { mutableStateOf(profile.name) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(rename, { rename = it }, label = { Text("Profile name") },
                modifier = Modifier.widthIn(min = 180.dp, max = 280.dp), singleLine = true)
            Button(onClick = { if (rename.isNotBlank()) { profile.name = rename.trim(); save() } }) { Text("Rename") }
            OutlinedButton(onClick = {
                profiles.add(ControlProfile(name = "Profile ${profiles.size + 1}")); active = profiles.lastIndex; save()
            }) { Icon(Icons.Default.Add, null); Text("New") }
            OutlinedButton(onClick = {
                val copy = ControlsJson.importProfile(ControlsJson.exportProfile(profile))!!
                copy.name = profile.name + " copy"; profiles.add(copy); active = profiles.lastIndex; save()
            }) { Text("Clone") }
            OutlinedButton(onClick = {
                if (profiles.size > 1) { profiles.removeAt(active); active = 0; selected = null; save() }
            }, enabled = profiles.size > 1) { Text("Delete") }
            OutlinedButton(onClick = {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(ControlsJson.exportProfile(profile)))
            }) { Text("Copy export JSON") }
            OutlinedButton(onClick = { exportFile.launch(profile.name.replace(" ", "_") + "-controls.json") }) {
                Icon(Icons.Default.FileDownload, null); Text("Export file") }
            OutlinedButton(onClick = { importFile.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Icon(Icons.Default.FileUpload, null); Text("Import file") }
            OutlinedButton(onClick = {
                try {
                    val f = File(ctx.cacheDir, profile.name.replace(" ", "_") + "-controls.json")
                    f.writeText(ControlsJson.exportProfile(profile))
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    ctx.startActivity(Intent.createChooser(send, "Share controls - Lama by Its2Pawan"))
                } catch (e: Exception) { fileMsg = "Share failed: " + e.message }
            }) { Icon(Icons.Default.Share, null); Text("Share") }
        }
        if (fileMsg.isNotEmpty()) Text(fileMsg, color = Color(0xFFCFE8FA), fontSize = 13.sp)
        Text("Import supports Lama JSON and Pojav/Amethyst control JSON (mControlDataList).", color = Color(0xFF93A3B0), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(importText, { importText = it },
                label = { Text("Paste profile / controls JSON to import") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = {
                ControlsJson.importProfile(importText)?.let { p ->
                    profiles.add(p); active = profiles.lastIndex; importText = ""; save() }
            }) { Text("Import") }
        }

        Spacer(Modifier.height(14.dp))
        // ---- Editor toolbar ----
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()) {
            FilterChip(selected = snap, onClick = { snap = !snap }, label = { Text("Snap grid") })
            FilterChip(selected = testMode, onClick = { testMode = !testMode }, label = { Text("Preview / test") })
            OutlinedButton(onClick = {
                val last = undoStack.removeLastOrNull()
                if (last != null) ControlsJson.importProfile(last)?.let { old ->
                    profile.buttons = old.buttons; profile.sensitivity = old.sensitivity
                    profile.deadzone = old.deadzone; profile.cameraSmoothing = old.cameraSmoothing
                    profile.invertY = old.invertY; profile.haptics = old.haptics
                    profile.gamepad = old.gamepad; selected = null; save() }
            }, enabled = undoStack.isNotEmpty()) { Icon(Icons.Default.Undo, null); Text("Undo") }
            OutlinedButton(onClick = { snapshot(); profile.buttons = ControlsJson.defaults().toMutableList(); selected = null; save() }) {
                Text("Reset layout") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Add control", color = Color(0xFFC2CED8), fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("button" to "SPACE", "toggle" to "SHIFT", "joystick" to "WASD", "dpad" to "ARROWS",
                "mousepad" to "MOUSE", "hotbar" to "1-9", "scroll" to "WHEEL").forEach { (type, key) ->
                OutlinedButton(onClick = {
                    snapshot()
                    val id = type + System.currentTimeMillis()
                    profile.buttons.add(ControlButton(id, type.replaceFirstChar { it.uppercase() }, key,
                        420f, 200f, when (type) { "joystick", "dpad" -> 130f; "mousepad" -> 240f; "hotbar" -> 320f; else -> 68f },
                        0.85f, when (type) { "joystick" -> "joystick"; "mousepad" -> "mousepad"; "hotbar" -> "hotbar"; "dpad", "scroll" -> "square"; else -> "round" },
                        type, toggle = type == "toggle"))
                    selected = id; save()
                }) { Icon(Icons.Default.Add, null); Text(type) }
            }
        }
        Spacer(Modifier.height(10.dp))

        ControlCanvas(profile, testMode, snap, selected,
            onSelect = { selected = it },
            onDragStart = { snapshot() },
            onChanged = { changed() },
            onTest = { testLog = it })
        if (testMode) {
            Spacer(Modifier.height(8.dp))
            Panel { Text(testLog, color = Color(0xFFCFE8FA), fontSize = 14.sp) }
        }

        // ---- Selected button editor ----
        selected?.let { id -> profile.buttons.firstOrNull { it.id == id }?.let { b ->
            Spacer(Modifier.height(12.dp))
            Panel {
                Text("Edit: ${b.label} (${b.type})", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                var label by remember(b.id) { mutableStateOf(b.label) }
                var macro by remember(b.id) { mutableStateOf(b.macro) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(label, { label = it; b.label = it }, label = { Text("Label") },
                        modifier = Modifier.widthIn(min = 150.dp, max = 240.dp), singleLine = true)
                    Button(onClick = { pickerFor = b.id }) { Text("Key: ${b.key}") }
                    OutlinedTextField(macro, { macro = it; b.macro = it.uppercase() },
                        label = { Text("Macro keys (SHIFT,W)") },
                        modifier = Modifier.widthIn(min = 170.dp, max = 260.dp), singleLine = true)
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("button", "toggle", "joystick", "dpad", "mousepad", "hotbar", "scroll").forEach { t ->
                        FilterChip(selected = b.type == t, onClick = {
                            snapshot(); b.type = t; b.toggle = t == "toggle"
                            b.shape = when (t) { "joystick" -> "joystick"; "mousepad" -> "mousepad"
                                "hotbar" -> "hotbar"; "dpad", "scroll" -> "square"; else -> b.shape }
                            save() }, label = { Text(t) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("round", "square").forEach { sh ->
                        FilterChip(selected = b.shape == sh, onClick = { b.shape = sh; save() }, label = { Text(sh) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Toggle", color = Color(0xFFC2CED8))
                        Switch(b.toggle, { snapshot(); b.toggle = it; if (it) b.type = "toggle"; save() })
                    }
                }
                Text("Opacity ${(b.opacity * 100).toInt()}%", color = Color(0xFFC2CED8), fontSize = 13.sp)
                var op by remember(b.id) { mutableFloatStateOf(b.opacity) }
                Slider(op, { op = it; b.opacity = it }, valueRange = 0.1f..1f, onValueChangeFinished = { save() }, modifier = Modifier.fillMaxWidth().height(36.dp))
                Text("Size ${b.size.toInt()}", color = Color(0xFFC2CED8), fontSize = 13.sp)
                var sz by remember(b.id) { mutableFloatStateOf(b.size) }
                Slider(sz, { sz = it; b.size = it }, valueRange = 36f..360f, onValueChangeFinished = { save() }, modifier = Modifier.fillMaxWidth().height(36.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { save() }) { Text("Save") }
                    OutlinedButton(onClick = {
                        snapshot()
                        val copy = b.copy(id = b.id + System.currentTimeMillis(), label = b.label + " 2",
                            x = (b.x + 40f).coerceAtMost(1300f), y = (b.y + 40f).coerceAtMost(500f))
                        profile.buttons.add(copy); selected = copy.id; save()
                    }) { Text("Duplicate") }
                    OutlinedButton(onClick = {
                        snapshot(); profile.buttons.remove(b); selected = null; save()
                    }) { Icon(Icons.Default.Delete, null); Text("Remove") }
                }
            }
        } }

        // ---- Feel settings ----
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Touch feel", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Sensitivity ${"%.2f".format(profile.sensitivity)}x", color = Color(0xFFC2CED8), fontSize = 13.sp)
            var sens by remember(profile.id) { mutableFloatStateOf(profile.sensitivity) }
            Slider(sens, { sens = it; profile.sensitivity = it }, valueRange = 0.2f..3f, onValueChangeFinished = { save() }, modifier = Modifier.fillMaxWidth().height(36.dp))
            Text("Joystick deadzone ${(profile.deadzone * 100).toInt()}%", color = Color(0xFFC2CED8), fontSize = 13.sp)
            var dz by remember(profile.id) { mutableFloatStateOf(profile.deadzone) }
            Slider(dz, { dz = it; profile.deadzone = it }, valueRange = 0f..0.5f, onValueChangeFinished = { save() }, modifier = Modifier.fillMaxWidth().height(36.dp))
            Text("Camera smoothing ${(profile.cameraSmoothing * 100).toInt()}%", color = Color(0xFFC2CED8), fontSize = 13.sp)
            var sm by remember(profile.id) { mutableFloatStateOf(profile.cameraSmoothing) }
            Slider(sm, { sm = it; profile.cameraSmoothing = it }, valueRange = 0f..1f, onValueChangeFinished = { save() }, modifier = Modifier.fillMaxWidth().height(36.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Invert Y", color = Color(0xFFC2CED8))
                    Switch(profile.invertY, { profile.invertY = it; save() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Haptics", color = Color(0xFFC2CED8))
                    Switch(profile.haptics, { profile.haptics = it; save() })
                }
            }
        }

        // ---- Gamepad ----
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Gamepad mapping", fontWeight = FontWeight.Bold)
            Text("Bluetooth / USB controller buttons mapped to game keys for this profile.",
                color = Color(0xFFC2CED8), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            profile.gamepad.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { (pad, key) ->
                        OutlinedButton(onClick = { pickerFor = "gp:$pad" }, modifier = Modifier.weight(1f)) {
                            Text("$pad  ->  $key", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        // ---- Per-instance assignment ----
        Spacer(Modifier.height(14.dp))
        Panel {
            Text("Per-instance profile", fontWeight = FontWeight.Bold)
            Text("Each instance can use its own controls profile in game.",
                color = Color(0xFFC2CED8), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            instances.forEach { inst ->
                Text(inst.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = inst.controlProfile.isEmpty(),
                        onClick = { inst.controlProfile = ""; persist(); tick++ }, label = { Text("Active profile") })
                    profiles.forEach { p ->
                        FilterChip(selected = inst.controlProfile == p.id,
                            onClick = { inst.controlProfile = p.id; persist(); tick++ }, label = { Text(p.name, maxLines = 1) })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR} - controls profile: ${profile.name}",
            color = Color(0xFF93A3B0), fontSize = 13.sp)
    }

    // ---- Keybind picker ----
    pickerFor?.let { target ->
        AlertDialog(onDismissRequest = { pickerFor = null },
            title = { Text("Pick a key") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(ControlsJson.KEYS.chunked(4)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { k ->
                                OutlinedButton(onClick = {
                                    snapshot()
                                    if (target.startsWith("gp:")) profile.gamepad[target.removePrefix("gp:")] = k
                                    else profile.buttons.firstOrNull { it.id == target }?.key = k
                                    pickerFor = null; save()
                                }, modifier = Modifier.weight(1f)) {
                                    Text(k, maxLines = 1, fontSize = 12.sp) }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickerFor = null }) { Text("Close") } })
    }
}

@Composable
private fun ControlCanvas(profile: ControlProfile, testMode: Boolean, snap: Boolean,
                          selected: String?, onSelect: (String) -> Unit,
                          onDragStart: () -> Unit, onChanged: () -> Unit, onTest: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val pressed = remember { mutableStateListOf<String>() }
    var hotbarSlot by remember { mutableIntStateOf(0) }
    // Canvas coordinates are 1000x500 (landscape game). Scale to the
    // portrait width so nothing is cut off on the right.
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(18.dp))
        .background(Color(0xFF070B0E)).border(1.dp, Color(0xFF1E2A33), RoundedCornerShape(18.dp))) {
        val scale = maxWidth.value / 1000f
        if (snap && !testMode) Canvas(Modifier.fillMaxSize()) {
            val step = (20f * scale).dp.toPx()
            var gx = step; while (gx < size.width) {
                drawLine(Color(0xFF14202A), Offset(gx, 0f), Offset(gx, size.height), 1f); gx += step }
            var gy = step; while (gy < size.height) {
                drawLine(Color(0xFF14202A), Offset(0f, gy), Offset(size.width, gy), 1f); gy += step }
        }
        if (testMode) Text("PREVIEW - controls live, nothing is sent to a game",
            Modifier.align(Alignment.TopCenter).padding(6.dp), color = Color(0xFF93A3B0), fontSize = 12.sp)
        profile.buttons.forEach { b ->
            var x by remember(b.id, profile.id) { mutableFloatStateOf(b.x) }
            var y by remember(b.id, profile.id) { mutableFloatStateOf(b.y) }
            var knobX by remember(b.id) { mutableFloatStateOf(0f) }
            var knobY by remember(b.id) { mutableFloatStateOf(0f) }
            val bw = (when (b.type) { "hotbar", "mousepad" -> b.size * 2; else -> b.size }) * scale
            val bh = (when (b.type) { "hotbar" -> 72f; "mousepad" -> b.size * 1.1f; "scroll" -> b.size * 2; else -> b.size }) * scale
            val isPressed = pressed.contains(b.id)
            val shape = if (b.shape == "square" || b.type == "hotbar" || b.type == "mousepad")
                RoundedCornerShape(10.dp) else CircleShape
            Box(Modifier.offset((x * scale).dp, (y * scale).dp).size(bw.dp, bh.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(
                    alpha = if (isPressed) 1f else b.opacity))
                .border(2.dp, when { selected == b.id && !testMode -> Color.White
                    isPressed -> Color.White; else -> Color.Transparent }, shape)
                .pointerInput(b.id, testMode, snap) {
                    if (!testMode) detectDragGestures(
                        onDragStart = { onDragStart(); onSelect(b.id) },
                        onDragEnd = { onChanged() }) { _, drag ->
                        var nx = (x + drag.x / density / scale).coerceIn(0f, 1000f)
                        var ny = (y + drag.y / density / scale).coerceIn(0f, 500f)
                        if (snap) { nx = (nx / 20f).roundToInt() * 20f; ny = (ny / 20f).roundToInt() * 20f }
                        x = nx; y = ny; b.x = nx; b.y = ny
                    } else if (b.type == "joystick" || b.type == "mousepad" || b.type == "dpad" || b.type == "scroll") {
                        detectDragGestures(
                            onDragStart = { if (profile.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onDragEnd = { knobX = 0f; knobY = 0f; onTest("${b.label}: released") }) { _, drag ->
                            knobX = (knobX + drag.x / density).coerceIn(-40f, 40f)
                            knobY = (knobY + drag.y / density).coerceIn(-40f, 40f)
                            val dx = knobX / 40f; val dy = knobY / 40f
                            val mag = kotlin.math.sqrt(dx * dx + dy * dy)
                            onTest(when (b.type) {
                                "joystick" -> if (mag < profile.deadzone) "${b.label}: inside deadzone"
                                    else "${b.label}: move x=${"%.2f".format(dx)} y=${"%.2f".format(dy)} (sensitivity ${profile.sensitivity}x)"
                                "mousepad" -> "${b.label}: look dx=${"%.1f".format(drag.x * profile.sensitivity)} dy=${"%.1f".format(drag.y * profile.sensitivity * if (profile.invertY) -1 else 1)}"
                                "scroll" -> "${b.label}: wheel ${if (drag.y < 0) "up" else "down"}"
                                else -> "${b.label}: ${if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) if (dx > 0) "RIGHT" else "LEFT" else if (dy > 0) "DOWN" else "UP"}"
                            })
                        }
                    } else detectTapGestures(onPress = {
                        if (profile.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (b.type == "hotbar") { /* handled by slot row below */ }
                        if (b.toggle) {
                            if (isPressed) pressed.remove(b.id) else pressed.add(b.id)
                            onTest("${b.label} (${b.key}) toggled ${if (pressed.contains(b.id)) "ON" else "OFF"}" +
                                if (b.macro.isNotBlank()) " - macro ${b.macro}" else "")
                        } else {
                            pressed.add(b.id)
                            onTest("${b.label} pressed -> ${b.macro.ifBlank { b.key }}")
                            tryAwaitRelease(); pressed.remove(b.id)
                        }
                    })
                },
                contentAlignment = Alignment.Center) {
                when (b.type) {
                    "hotbar" -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(9) { i ->
                            Box(Modifier.size((bw / 9.5f).coerceIn(14f, 28f).dp).clip(RoundedCornerShape(6.dp))
                                .background(if (testMode && hotbarSlot == i) Color.White else Color.Black.copy(alpha = 0.35f))
                                .clickable(enabled = testMode) {
                                    hotbarSlot = i; onTest("Hotbar slot ${i + 1} selected (key ${i + 1})") },
                                contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = if (testMode && hotbarSlot == i) Color.Black else Color.White,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    "joystick", "dpad" -> Box(Modifier.offset(knobX.dp / 2, knobY.dp / 2).size(34.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center) {
                        Text(b.label, color = Color.White, fontSize = fitLabelSp(b.label, 34f).sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    // Auto-shrink long labels (Swap/Screenshot/Sneak) to fit
                    // the button instead of truncating to Sw../Sc../Sne..
                    else -> Text(b.label, color = Color.Black,
                        fontSize = fitLabelSp(b.label, bw).sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
    }
}

// Largest font (7..11sp) at which the whole label fits the button width.
private fun fitLabelSp(label: String, widthDp: Float): Float {
    if (label.isEmpty() || widthDp <= 0f) return 11f
    return ((widthDp - 4f) / (label.length * 0.60f)).coerceIn(7f, 11f)
}
