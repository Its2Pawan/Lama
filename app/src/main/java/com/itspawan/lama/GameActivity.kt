// Lama by Its2Pawan - game surface + Pojav-style controls overlay + live log.
// Clean-room: layout logic written from scratch for Lama. The overlay uses
// the user's SAVED control profile positions (Controls screen editor),
// scaled from the editor's 1000x500 logical canvas to the real screen.
// The JVM log tail stays on screen until the game window is ready, and
// errors stay visible with a Share log button instead of a black screen.
package com.itspawan.lama

import android.content.Intent
import android.os.Bundle
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.itspawan.lama.core.ControlButton
import com.itspawan.lama.core.ControlProfile
import com.itspawan.lama.core.GameLauncher
import com.itspawan.lama.core.GameLog
import com.itspawan.lama.core.Store
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt

class GameActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        val instanceId = intent.getStringExtra("instance_id") ?: ""
        val inst = store.loadInstances().firstOrNull { it.id == instanceId }
        val profiles = store.loadProfiles()
        // Per-instance profile wins, then the active profile, then first.
        val profile = profiles.firstOrNull { it.id == inst?.controlProfile }
            ?: profiles.firstOrNull { it.id == store.activeProfileId }
            ?: profiles.firstOrNull()
            ?: ControlProfile()
        val title = intent.getStringExtra("title") ?: "Minecraft"
        setContent {
            GameScreen(title, profile,
                onExit = { GameLauncher.stop(); finish() },
                onShareLog = { shareLog() }, onSaveLog = { })
        }
    }

    private fun shareLog() {
        try {
            val f = GameLog.txtFile(this)
            val uri = FileProvider.getUriForFile(this, "com.itspawan.lama.files", f)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Lama by Its2Pawan - launch log")
                putExtra(Intent.EXTRA_TEXT, "Lama launch log (Its2Pawan) - game did not start, please check.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Share Lama log"))
        } catch (e: Exception) {
            GameLog.add("Share log failed: ${e.message}")
        }
    }
}

@Composable
private fun GameScreen(title: String, profile: ControlProfile,
                       onExit: () -> Unit, onShareLog: () -> Unit, onSaveLog: () -> Unit = {}) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val saveLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use {
                it.write(GameLog.fullText(ctx).toByteArray()) }
            GameLog.add("Log saved as .txt")
        } catch (e: Exception) { GameLog.add("Save log failed: ${e.message}") }
    }
    var lines by remember { mutableStateOf(GameLog.snapshot()) }
    var exited by remember { mutableStateOf(GameLog.exited) }
    var logVisible by remember { mutableStateOf(true) }
    var userToggledLog by remember { mutableStateOf(false) }
    var lastKey by remember { mutableStateOf("") }
    // Poll the shared log bus; auto-hide only on a real game-window marker.
    LaunchedEffect(Unit) {
        while (true) {
            lines = GameLog.snapshot()
            exited = GameLog.exited
            if (!userToggledLog && GameLog.gameWindowReady()) logVisible = false
            if (exited) logVisible = true
            delay(400)
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { ctx -> SurfaceView(ctx) }, modifier = Modifier.fillMaxSize())
        ControlsOverlay(profile) { key -> lastKey = key }
        // Top bar: title + last key + Log / Share / Exit (small, not a row of giants)
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Lama by Its2Pawan - $title", color = Color.White, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            if (lastKey.isNotEmpty()) Text(lastKey, color = Color(0xFFB9D6E8), fontSize = 12.sp,
                maxLines = 1, modifier = Modifier.padding(end = 8.dp))
            SmallBarButton(if (logVisible) "Hide log" else "Log") {
                userToggledLog = true; logVisible = !logVisible
            }
            Spacer(Modifier.width(6.dp))
            SmallBarButton("Share log", onShareLog)
            Spacer(Modifier.width(6.dp))
            SmallBarButton("Save log") { saveLogLauncher.launch("lama-launch-log.txt") }
            Spacer(Modifier.width(6.dp))
            SmallBarButton("Exit game", onExit)
        }
        if (logVisible) LogPanel(lines, exited, Modifier.align(Alignment.TopStart)
            .padding(start = 10.dp, top = 44.dp))
        if (exited) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xCC5A1010))
                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Game exited (code ${GameLog.exitCode}) - read DIAGNOSIS in the log, tap Share log",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SmallBarButton(label: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xAA2A2A2A))
        .border(1.dp, Color(0xFF555555), RoundedCornerShape(10.dp))
        .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun LogPanel(lines: List<String>, exited: Boolean, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxWidth(0.64f).fillMaxHeight(0.62f)
        .clip(RoundedCornerShape(12.dp)).background(Color(0xCC05080A))
        .border(1.dp, if (exited) Color(0xFFFF5A5A) else Color(0xFF2A3A44), RoundedCornerShape(12.dp))
        .padding(10.dp)) {
        Text(if (exited) "JVM log - game exited" else "JVM log - game starting...",
            color = if (exited) Color(0xFFFF8A8A) else Color(0xFF9B30FF),
            fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Column(Modifier.verticalScroll(scroll)) {
            if (lines.isEmpty()) Text("Waiting for JVM output...", color = Color(0xFF5A6A76),
                fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            lines.takeLast(80).forEach { line ->
                Text(line, color = when {
                    line.startsWith("DIAGNOSIS") -> Color(0xFFFFC24B)
                    line.contains("Exception") || line.contains("ERROR") ||
                        line.startsWith("WARNING") -> Color(0xFFFF8A8A)
                    else -> Color(0xFFB9D6E8)
                }, fontSize = 10.5.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

// Saved-profile overlay. Editor canvas is 1000x500 logical units; button
// visual size in the editor is size/2 dp on a 300dp-tall canvas, so scale
// sizes by screenHeight/300 to keep the same proportions on the phone.
@Composable
private fun ControlsOverlay(profile: ControlProfile, onKey: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val pressed = remember { mutableStateListOf<String>() }
    var hotbarSlot by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scaleH = maxHeight / 300.dp
        // Mousepad first (behind), then everything else on top.
        val ordered = profile.buttons.sortedBy { if (it.type == "mousepad") 0 else 1 }
        ordered.forEach { b ->
            val xDp = maxWidth * (b.x / 1000f)
            val yDp = maxHeight * (b.y / 500f)
            val wDp = when (b.type) {
                "hotbar", "mousepad" -> (b.size / 2f * scaleH).dp
                else -> (b.size / 2f * scaleH).dp
            }
            val hDp = when (b.type) {
                "hotbar" -> (44f * scaleH).dp
                "mousepad" -> (b.size * 0.55f / 2f * scaleH).dp
                "scroll" -> (b.size / 2f * scaleH).dp
                else -> (b.size / 2f * scaleH).dp
            }
            val isPressed = pressed.contains(b.id)
            val shape = if (b.shape == "square" || b.type == "hotbar" || b.type == "mousepad")
                RoundedCornerShape(10.dp) else CircleShape
            var knobX by remember(b.id) { mutableFloatStateOf(0f) }
            var knobY by remember(b.id) { mutableFloatStateOf(0f) }
            val density = LocalDensity.current
            Box(Modifier.offset(xDp, yDp).size(wDp, hDp).clip(shape)
                .background(Color.White.copy(alpha = when {
                    b.type == "mousepad" -> b.opacity * 0.35f
                    isPressed -> 0.95f
                    else -> b.opacity * 0.55f
                }))
                .border(1.5.dp, if (isPressed) Color(0xFF9B30FF) else Color.White.copy(alpha = 0.5f), shape)
                .pointerInput(b.id) {
                    when (b.type) {
                        "joystick", "dpad", "mousepad", "scroll" -> detectDragGestures(
                            onDragStart = {
                                if (profile.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = { knobX = 0f; knobY = 0f; onKey("${b.label} released") }
                        ) { _, drag ->
                            with(density) {
                                knobX = (knobX + drag.x.toDp().value).coerceIn(-36f, 36f)
                                knobY = (knobY + drag.y.toDp().value).coerceIn(-36f, 36f)
                            }
                            val dx = knobX / 36f; val dy = knobY / 36f
                            val mag = sqrt(dx * dx + dy * dy)
                            onKey(when (b.type) {
                                "joystick" -> if (mag < profile.deadzone) "Move: idle"
                                    else "Move x=${"%.2f".format(dx)} y=${"%.2f".format(dy)}"
                                "mousepad" -> "Look dx=${"%.0f".format(drag.x * profile.sensitivity)} " +
                                    "dy=${"%.0f".format(drag.y * profile.sensitivity * if (profile.invertY) -1 else 1)}"
                                "scroll" -> if (drag.y < 0) "Wheel up" else "Wheel down"
                                else -> if (abs(dx) > abs(dy)) (if (dx > 0) "RIGHT" else "LEFT")
                                    else (if (dy > 0) "DOWN" else "UP")
                            })
                        }
                        "hotbar" -> detectTapGestures { }
                        else -> detectTapGestures(onPress = {
                            if (profile.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (b.toggle) {
                                if (isPressed) pressed.remove(b.id) else pressed.add(b.id)
                                onKey("${b.label} ${if (pressed.contains(b.id)) "ON" else "OFF"}")
                            } else {
                                pressed.add(b.id)
                                onKey("${b.label} -> ${b.macro.ifBlank { b.key }}")
                                tryAwaitRelease()
                                pressed.remove(b.id)
                            }
                        })
                    }
                },
                contentAlignment = Alignment.Center) {
                when (b.type) {
                    "hotbar" -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(4.dp)) {
                        repeat(9) { i ->
                            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                                .background(if (hotbarSlot == i) Color(0xFF9B30FF)
                                    else Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable { hotbarSlot = i; onKey("Hotbar slot ${i + 1}") },
                                contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = Color.White, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    "joystick", "dpad" -> Box(Modifier.offset(knobX.dp, knobY.dp)
                        .size((34f * scaleH).dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center) {
                        Text(b.label, color = Color.White,
                            fontSize = fitLabelSp(b.label, 34f * scaleH).sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    "mousepad" -> Text(b.label, color = Color.White.copy(alpha = 0.7f),
                        fontSize = fitLabelSp(b.label, wDp.value).sp, maxLines = 1,
                        softWrap = false)
                    // Auto-shrink instead of truncating: Swap/Screenshot/Sneak
                    // were showing as Sw../Sc../Sne.. at a fixed 11sp.
                    else -> Text(b.label, color = Color.Black,
                        fontSize = fitLabelSp(b.label, wDp.value).sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
    }
}

// Largest font (7..11sp) at which the whole label fits the button width,
// so long labels shrink instead of ellipsising. 0.60em average glyph
// width for bold caps/mixed labels, plus 4dp padding.
private fun fitLabelSp(label: String, widthDp: Float): Float {
    if (label.isEmpty() || widthDp <= 0f) return 11f
    return ((widthDp - 4f) / (label.length * 0.60f)).coerceIn(7f, 11f)
}
