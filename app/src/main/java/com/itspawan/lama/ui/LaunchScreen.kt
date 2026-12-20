// Lama by Its2Pawan - full launch progress screen (Pojav-style).
// Steps checklist, % progress bar, live log tail, cancel button.
// Clean-room: written from scratch for Lama.
package com.itspawan.lama.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itspawan.lama.R
import com.itspawan.lama.core.Brand
import kotlinx.coroutines.launch

enum class LaunchStepState { Pending, Running, Done, Warn, Failed }

data class LaunchStep(
    val name: String,
    var detail: String = "",
    var state: LaunchStepState = LaunchStepState.Pending
)

/** Default pipeline shown like Pojav's launch progress. */
fun defaultLaunchSteps(): List<LaunchStep> = listOf(
    LaunchStep("Java runtime", "Prepare bundled Java"),
    LaunchStep("Version verify", "Client jar + version json"),
    LaunchStep("Libraries", "Download / verify libraries"),
    LaunchStep("Assets", "Asset index + resources"),
    LaunchStep("Natives / renderer", "GL renderer + LWJGL natives"),
    LaunchStep("JVM start", "Start Minecraft")
)

/**
 * Full-screen launch progress overlay.
 * [progress] is 0f..1f overall. [log] is the live log tail.
 * Cancel is shown while [running]; Close after it finishes.
 */
@Composable
fun LaunchOverlay(
    title: String,
    subtitle: String,
    steps: List<LaunchStep>,
    progress: Float,
    log: List<String>,
    running: Boolean,
    compact: Boolean,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onMinimize: () -> Unit = {}
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f), animationSpec = tween(350), label = "launchProgress"
    )
    val pulse = rememberInfiniteTransition(label = "pulse")
    val logoScale by pulse.animateFloat(
        initialValue = 1f, targetValue = if (running) 1.08f else 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "logoPulse"
    )
    val logScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(log.size) {
        scope.launch { logScroll.animateScrollTo(logScroll.maxValue) }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f))
            .systemBarsPadding().displayCutoutPadding()
            .padding(if (compact) 12.dp else 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            Modifier.widthIn(max = 980.dp).fillMaxWidth()
                .heightIn(max = if (compact) 340.dp else 560.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.padding(if (compact) 14.dp else 22.dp)) {
                // Header: pulsing logo + title + % + cancel/close
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(R.drawable.lama_logo), "Lama logo",
                        Modifier.size(if (compact) 44.dp else 60.dp)
                            .clip(RoundedCornerShape(12.dp)).scale(logoScale),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = if (compact) 19.sp else 24.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = Color.White)
                        Text(subtitle, color = Color(0xFFC2CED8), fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${(animatedProgress * 100).toInt()}%",
                        fontSize = if (compact) 20.sp else 28.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(onClick = onMinimize,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp)) { Text("Minimize") }
                    Spacer(Modifier.width(8.dp))
                    if (running) {
                        OutlinedButton(onClick = onCancel,
                            modifier = Modifier.defaultMinSize(minWidth = 104.dp, minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Close, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("Cancel")
                        }
                    } else {
                        Button(onClick = onClose,
                            modifier = Modifier.defaultMinSize(minWidth = 104.dp, minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)) { Text("Close") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color(0xFF222222)
                )
                Spacer(Modifier.height(if (compact) 8.dp else 14.dp))

                Row(Modifier.weight(1f, fill = false)) {
                    // Steps checklist
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState())
                    ) {
                        steps.forEachIndexed { i, step ->
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(tween(250, delayMillis = i * 60)) +
                                    slideInVertically(tween(250, delayMillis = i * 60)) { it / 3 }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = if (compact) 3.dp else 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    when (step.state) {
                                        LaunchStepState.Running -> CircularProgressIndicator(
                                            Modifier.size(22.dp), strokeWidth = 2.5.dp,
                                            color = MaterialTheme.colorScheme.primary)
                                        LaunchStepState.Done -> Icon(
                                            Icons.Default.CheckCircle, "done",
                                            Modifier.size(22.dp), tint = Color(0xFF35D07F))
                                        LaunchStepState.Warn -> Icon(
                                            Icons.Default.Warning, "warning",
                                            Modifier.size(22.dp), tint = Color(0xFFFFC24B))
                                        LaunchStepState.Failed -> Icon(
                                            Icons.Default.Error, "failed",
                                            Modifier.size(22.dp), tint = Color(0xFFFF5A5A))
                                        LaunchStepState.Pending -> Icon(
                                            Icons.Default.RadioButtonUnchecked, "pending",
                                            Modifier.size(22.dp), tint = Color(0xFF5A6A76))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(step.name, fontSize = 15.sp,
                                            fontWeight = if (step.state == LaunchStepState.Running)
                                                FontWeight.Bold else FontWeight.Normal,
                                            color = if (step.state == LaunchStepState.Pending)
                                                Color(0xFF8A9AA6) else Color.White,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (step.detail.isNotEmpty()) Text(
                                            step.detail, fontSize = 12.sp, color = Color(0xFF93A3B0),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    // Live log tail
                    Column(
                        Modifier.weight(1.25f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF05080A))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape)
                                .background(if (running) Color(0xFF35D07F) else Color(0xFF5A6A76)))
                            Spacer(Modifier.width(7.dp))
                            Text("Live log", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFFC2CED8))
                        }
                        Spacer(Modifier.height(6.dp))
                        Column(Modifier.verticalScroll(logScroll).heightIn(max = if (compact) 150.dp else 300.dp)) {
                            if (log.isEmpty()) Text("Waiting...", fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace, color = Color(0xFF5A6A76))
                            log.takeLast(60).forEach { line ->
                                Text(line, fontSize = 11.5.sp, lineHeight = 15.sp,
                                    fontFamily = FontFamily.Monospace, color = Color(0xFFB9D6E8))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}",
                    color = Color(0xFF5A6A76), fontSize = 11.sp)
            }
        }
    }
}

/** Minimized launch progress: small floating pill, tap to restore. */
@Composable
fun LaunchPill(title: String, progress: Float, running: Boolean, onRestore: () -> Unit) {
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(14.dp),
        contentAlignment = Alignment.BottomEnd) {
        Card(Modifier.clickable { onRestore() },
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141414)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A)),
            shape = RoundedCornerShape(999.dp)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("$title ${(progress.coerceIn(0f,1f)*100).toInt()}%",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(6.dp))
                Text("Tap to open", color = Color(0xFF93A3B0), fontSize = 11.sp)
            }
        }
    }
}
