// Lama by Its2Pawan - clean-room Minecraft Java launcher UI
package com.itspawan.lama

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.itspawan.lama.core.*
import com.itspawan.lama.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(Store(this)) }
    }
}

enum class Screen(val label: String) {
    Play("Play"), Instances("Instances"), Mods("Mods"), Files("Files"),
    Download("Download"), Replays("Replays"),
    Controls("Controls"), Manage("Manage"), Accounts("Accounts"),
    Settings("Settings"), About("About")
}

@Composable
fun App(store: Store) {
    var theme by remember { mutableStateOf(store.loadTheme()) }
    var screen by remember { mutableStateOf(Screen.Play) }
    var onboarded by remember { mutableStateOf(store.onboarded) }
    val instances = remember { mutableStateListOf<Instance>().apply { addAll(store.loadInstances()) } }
    val accounts = remember { mutableStateListOf<Account>().apply { addAll(store.loadAccounts()) } }
    var selected by remember { mutableIntStateOf(0) }
    var account by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    // Automatic Java unpack: progress shown, never a manual Extract step.
    var prepLabel by remember { mutableStateOf("") }
    var prepProgress by remember { mutableFloatStateOf(-1f) }
    var preparing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // First launch: unpack every bundled Java (8/17/21) automatically.
    LaunchedEffect(Unit) {
        val pending = withContext(Dispatchers.IO) { RuntimeManager.pendingMajors(store.ctx) }
        if (pending.isEmpty()) return@LaunchedEffect
        preparing = true
        pending.forEachIndexed { i, major ->
            prepLabel = "Preparing Java $major automatically (one time, ${i + 1}/${pending.size})..."
            prepProgress = 0f
            withContext(Dispatchers.IO) {
                RuntimeManager.ensureReady(store.ctx, major) { frac, label ->
                    scope.launch(Dispatchers.Main) {
                        prepProgress = (i + frac) / pending.size; prepLabel = label
                    }
                }
            }
        }
        preparing = false; prepProgress = -1f
        prepLabel = ""
        status = "Java ready. Press PLAY."
    }
    var bgUri by remember { mutableStateOf(store.bgImage) }
    // Full launch progress (Pojav-style): steps, %, live log, cancel.
    var launchVisible by remember { mutableStateOf(false) }
    var launchMinimized by remember { mutableStateOf(false) }
    var launchRunning by remember { mutableStateOf(false) }
    var launchTitle by remember { mutableStateOf("") }
    var launchSubtitle by remember { mutableStateOf("") }
    var launchProgress by remember { mutableFloatStateOf(0f) }
    val launchSteps = remember { mutableStateListOf<LaunchStep>() }
    val launchLog = remember { mutableStateListOf<String>() }
    var launchJob by remember { mutableStateOf<Job?>(null) }

    fun persist() { store.saveInstances(instances); store.saveAccounts(accounts); store.saveTheme(theme) }

    LamaTheme(theme) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B0614), Color(theme.background), Color.Black)))) {
            if (bgUri != null) {
                AsyncImage(model = Uri.parse(bgUri), contentDescription = null,
                    modifier = Modifier.fillMaxSize().blur((theme.blur * 24).dp),
                    contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = theme.dim)))
            }
            if (!onboarded) {
                Onboarding { onboarded = true; store.onboarded = true }
            } else {
                // Portrait launcher shell (Boss order): bottom nav on
                // phones, side rail only on wide/tablet windows.
                BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
                    val portrait = maxWidth < 600.dp
                    val compact = maxHeight < 430.dp
                    val railWidth = when {
                        maxWidth < 640.dp -> 86.dp
                        compact -> 94.dp
                        else -> 106.dp
                    }
                    val pad = if (compact) 12.dp else 16.dp
                    val sidePad = when { maxWidth > 1100.dp -> 36.dp; maxWidth > 800.dp -> 24.dp; else -> pad }
                    Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        if (!portrait) NavRail(screen, railWidth, compact) { screen = it }
                        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = sidePad, vertical = pad), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 1150.dp).fillMaxSize()) {
                            AnimatedContent(screen, transitionSpec = {
                                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 14 }) togetherWith
                                    fadeOut(tween(140))
                            }, label = "screen") { s ->
                                when (s) {
                                    Screen.Play -> PlayScreen(store, instances, selected, { selected = it; persist() },
                                        accounts, account, { account = it; persist() }, { persist() },
                                        status, compact, preparing, prepLabel, prepProgress, onNavigate = { screen = it }) {
                                        val inst = instances.getOrNull(selected)
                                        if (inst == null) { status = "Create an instance first." }
                                        else if (!launchRunning) {
                                            // PLAY opens the full launch progress screen
                                            // and runs the real pipeline stage by stage.
                                            val major = if (inst.java == "Auto") JavaPicker.javaFor(inst.version)
                                                else inst.java.toIntOrNull() ?: 21
                                            launchSteps.clear(); launchSteps.addAll(defaultLaunchSteps())
                                            launchLog.clear(); launchProgress = 0f
                                            launchTitle = "Launching ${inst.name}"
                                            launchSubtitle = "Minecraft ${inst.version} · ${inst.loader} · Java $major · ${inst.ramMb} MB · ${inst.renderer}"
                                            launchVisible = true; launchMinimized = false; launchRunning = true
                                            fun log(line: String) {
                                                // Shared bus: same lines stay visible on the game screen.
                                                com.itspawan.lama.core.GameLog.add(line)
                                                scope.launch(Dispatchers.Main) { launchLog.add(line) }
                                            }
                                            fun step(i: Int, state: LaunchStepState, detail: String, frac: Float) {
                                                scope.launch(Dispatchers.Main) {
                                                    if (i in launchSteps.indices)
                                                        launchSteps[i] = launchSteps[i].copy(detail = detail, state = state)
                                                    launchProgress = frac.coerceIn(0f, 1f)
                                                }
                                            }
                                            launchJob = scope.launch {
                                                try {
                                                    log("[${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}] Launch started: ${inst.name} (${inst.version})")
                                                    // 1) Java prepare (real unpack progress)
                                                    step(0, LaunchStepState.Running, "Preparing Java $major...", 0.02f)
                                                    val ready = withContext(Dispatchers.IO) {
                                                        RuntimeManager.ensureReady(store.ctx, major) { f, label ->
                                                            step(0, LaunchStepState.Running, label, 0.02f + 0.18f * f)
                                                            log(label)
                                                        }
                                                    }
                                                    ensureActive()
                                                    if (!ready) {
                                                        step(0, LaunchStepState.Failed, "Java $major not bundled in this APK", 0.05f)
                                                        log(store.runtimeStatus(major))
                                                        status = store.runtimeStatus(major)
                                                        return@launch
                                                    }
                                                    step(0, LaunchStepState.Done, "Java $major ready", 0.20f)
                                                    log("Java $major ready: ${RuntimeManager.runtimeDir(store.ctx, major).absolutePath}")

                                                    // 2-4) Version / libraries / assets (real install or verify)
                                                    if (!withContext(Dispatchers.IO) { VersionManager.isInstalled(store.ctx, inst.version) }) {
                                                        step(1, LaunchStepState.Running, "Downloading ${inst.version}...", 0.22f)
                                                        log("Version ${inst.version} not installed - downloading from Mojang")
                                                        val result = withContext(Dispatchers.IO) {
                                                            VersionManager.install(store.ctx, inst.version) { p ->
                                                                val idx = when {
                                                                    p.fraction < 0.43f -> 1
                                                                    p.fraction < 0.88f -> 2
                                                                    else -> 3
                                                                }
                                                                step(idx, LaunchStepState.Running, p.label, 0.20f + 0.55f * p.fraction)
                                                                log(p.label)
                                                            }
                                                        }
                                                        ensureActive()
                                                        log(result)
                                                        if (!VersionManager.isInstalled(store.ctx, inst.version)) {
                                                            step(1, LaunchStepState.Failed, result, 0.30f)
                                                            status = result
                                                            return@launch
                                                        }
                                                    }
                                                    val jarMb = withContext(Dispatchers.IO) { VersionManager.clientJarMb(store.ctx, inst.version) }
                                                    step(1, LaunchStepState.Done, "${inst.version} client jar verified ($jarMb MB)", 0.45f)
                                                    log("Version verified: ${inst.version}.jar ($jarMb MB) + ${inst.version}.json")

                                                    val (libOk, libTotal) = withContext(Dispatchers.IO) {
                                                        VersionManager.libraryStats(store.ctx, inst.version)
                                                    }
                                                    ensureActive()
                                                    if (libTotal > 0 && libOk < libTotal) {
                                                        step(2, LaunchStepState.Warn, "$libOk/$libTotal libraries present", 0.62f)
                                                        log("Libraries: $libOk/$libTotal present - missing ones download on next install")
                                                    } else {
                                                        step(2, LaunchStepState.Done, "$libOk/$libTotal libraries present", 0.62f)
                                                        log("Libraries verified: $libOk/$libTotal")
                                                    }

                                                    val (assetId, assetOk) = withContext(Dispatchers.IO) {
                                                        VersionManager.assetIndexStatus(store.ctx, inst.version)
                                                    }
                                                    if (assetOk) {
                                                        step(3, LaunchStepState.Done, "Asset index $assetId ready", 0.75f)
                                                        log("Assets: index $assetId present")
                                                    } else {
                                                        step(3, LaunchStepState.Warn, "Asset index missing - re-download version", 0.75f)
                                                        log("Assets: index ${assetId.ifEmpty { "?" }} missing on disk")
                                                    }

                                                    // 5) Natives / renderer - real bundled components
                                                    ensureActive()
                                                    step(4, LaunchStepState.Running, "Extracting LWJGL natives...", 0.80f)
                                                    val nativesOk = withContext(Dispatchers.IO) {
                                                        com.itspawan.lama.core.GameLauncher.ensureNatives(store.ctx) { log(it) }
                                                    }
                                                    val rendererOk = com.itspawan.lama.core.GameLauncher.rendererReady(store.ctx)
                                                    log("Renderer: ${inst.renderer} \u00b7 GL4ES: ${if (rendererOk) "bundled" else "missing"} \u00b7 LWJGL: ${if (nativesOk) "bundled" else "missing"}")
                                                    if (!rendererOk || !nativesOk) {
                                                        step(4, LaunchStepState.Failed,
                                                            "Native components missing in this APK - install latest Lama build", 0.88f)
                                                        status = "Renderer/LWJGL missing - install the latest Lama APK."
                                                        return@launch
                                                    }
                                                    step(4, LaunchStepState.Done, "GL4ES renderer + LWJGL natives ready", 0.88f)

                                                    // 6) JVM start - real process
                                                    step(5, LaunchStepState.Running, "Starting JVM...", 0.94f)
                                                    val username = accounts.getOrNull(account)?.username ?: "Its2Pawan"
                                                    val proc = withContext(Dispatchers.IO) {
                                                        com.itspawan.lama.core.GameLauncher.launch(
                                                            store.ctx, inst, major, username) { log(it) }
                                                    }
                                                    if (proc == null) {
                                                        step(5, LaunchStepState.Failed, "JVM failed to start - see log", 1f)
                                                        status = "JVM failed to start - see launch log."
                                                    } else {
                                                        step(5, LaunchStepState.Done, "JVM started - game opening", 1f)
                                                        status = "Minecraft ${inst.version} starting with Java $major (Lama by Its2Pawan)."
                                                        store.ctx.startActivity(android.content.Intent(
                                                            store.ctx, GameActivity::class.java)
                                                            .putExtra("instance_id", inst.id)
                                                            .putExtra("title", "${inst.name} - Minecraft ${inst.version}")
                                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                                    }
                                                } catch (e: CancellationException) {
                                                    log("Launch cancelled by user.")
                                                    status = "Launch cancelled."
                                                    launchSteps.indices.forEach { i ->
                                                        if (launchSteps[i].state == LaunchStepState.Running)
                                                            launchSteps[i] = launchSteps[i].copy(
                                                                detail = "Cancelled", state = LaunchStepState.Failed)
                                                    }
                                                } catch (e: Exception) {
                                                    log("Launch error: ${e.message}")
                                                    status = "Launch error: ${e.message}"
                                                } finally {
                                                    launchRunning = false
                                                    preparing = false; prepProgress = -1f; prepLabel = ""
                                                    store.log = store.log + "\n" + launchLog.joinToString("\n")
                                                }
                                            }
                                        }
                                    }
                                    Screen.Instances -> InstancesScreen(store, instances, selected, { selected = it; persist() }, { persist() })
                                    Screen.Mods -> ModsScreen(instances.getOrNull(selected)) { persist() }
                                    Screen.Files -> FilesScreen(instances.getOrNull(selected))
                                    Screen.Download -> DownloadScreen(instances.getOrNull(selected))
                                    Screen.Replays -> ReplaysScreen(store)
                                    Screen.Controls -> ControlsScreen(store, instances) { persist() }
                                    Screen.Manage -> ManageScreen(store, instances, selected) { persist() }
                                    Screen.Accounts -> AccountsScreen(store, accounts, account, { account = it }, { persist() })
                                    Screen.Settings -> SettingsScreen(store, theme, { theme = it; persist() }, bgUri, { bgUri = it; store.bgImage = it }, instances, selected, { persist() }) { screen = it }
                                    Screen.About -> AboutScreen()
                                }
                            }
                            }
                        }
                    }
                    if (portrait) BottomNav(screen) { screen = it }
                    }
                }
            }
            // Full launch progress overlay (animated in/out)
            AnimatedVisibility(visible = launchVisible && !launchMinimized,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 8 },
                exit = fadeOut(tween(180))) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    LaunchOverlay(
                        title = launchTitle, subtitle = launchSubtitle,
                        steps = launchSteps.toList(), progress = launchProgress,
                        log = launchLog.toList(), running = launchRunning,
                        compact = maxHeight < 430.dp,
                        onCancel = { launchJob?.cancel() },
                        onClose = { launchVisible = false },
                        onMinimize = { launchMinimized = true }
                    )
                }
            }
            if (launchVisible && launchMinimized) {
                LaunchPill(launchTitle, launchProgress, launchRunning) { launchMinimized = false }
            }
        }
    }
}

private val NavIcons: Map<Screen, ImageVector> = mapOf(
    Screen.Play to Icons.Default.PlayArrow, Screen.Instances to Icons.Default.GridView,
    Screen.Mods to Icons.Default.Extension, Screen.Files to Icons.Default.Folder,
    Screen.Download to Icons.Default.Download, Screen.Replays to Icons.Default.Movie,
    Screen.Controls to Icons.Default.Gamepad, Screen.Manage to Icons.Default.Storage,
    Screen.Accounts to Icons.Default.Person, Screen.Settings to Icons.Default.Settings,
    Screen.About to Icons.Default.Info
)

@Composable
fun NavRail(current: Screen, railWidth: Dp, compact: Boolean, onPick: (Screen) -> Unit) {
    // Scrollable so every item stays reachable on short landscape screens;
    // each item keeps a 48dp minimum touch target and readable 12sp label.
    Column(
        Modifier.width(railWidth).fillMaxHeight().background(Color(0xFF050505))
            .verticalScroll(rememberScrollState())
            .padding(top = if (compact) 10.dp else 16.dp, bottom = if (compact) 8.dp else 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(R.drawable.lama_logo), "Lama logo",
            Modifier.size(if (compact) 40.dp else 56.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black))
        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
        Screen.entries.forEach { s ->
            val active = s == current
            val scale by animateFloatAsState(if (active) 1.02f else 1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "nav")
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onPick(s) }
                    .semantics { contentDescription = s.label }
                    .padding(vertical = if (compact) 5.dp else 8.dp).scale(scale),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(NavIcons[s]!!, s.label, Modifier.size(if (compact) 21.dp else 24.dp),
                    tint = if (active) MaterialTheme.colorScheme.primary else Color(0xFFC2CED8))
                Text(s.label, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) Color.White else Color(0xFFC2CED8))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("by ${Brand.AUTHOR}", fontSize = 11.sp, color = Color(0xFF93A3B0), maxLines = 1)
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun BottomNav(current: Screen, onPick: (Screen) -> Unit) {
    // Premium 5-item bottom nav (ui-ux-pro-max: bottom nav <= 5).
    // Everything else lives behind More.
    var showMore by remember { mutableStateOf(false) }
    val main = listOf(Screen.Play, Screen.Instances, Screen.Mods, Screen.Controls)
    val moreScreens = Screen.entries.filter { it !in main }
    val moreActive = current in moreScreens
    Column(Modifier.fillMaxWidth().background(Color(0xFF08060C))
        .border(1.dp, Color(0xFF211A2E))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            main.forEach { s ->
                val active = s == current
                Column(Modifier.weight(1f).defaultMinSize(minHeight = 56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onPick(s) }
                    .semantics { contentDescription = s.label }
                    .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(NavIcons[s]!!, s.label, Modifier.size(23.dp),
                        tint = if (active) MaterialTheme.colorScheme.primary else Color(0xFFB9AEC9))
                    Spacer(Modifier.height(3.dp))
                    Text(s.label, fontSize = 11.sp, maxLines = 1, softWrap = false,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) Color.White else Color(0xFFB9AEC9))
                }
            }
            Column(Modifier.weight(1f).defaultMinSize(minHeight = 56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (moreActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { showMore = true }
                .semantics { contentDescription = "More" }
                .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.MoreHoriz, "More", Modifier.size(23.dp),
                    tint = if (moreActive) MaterialTheme.colorScheme.primary else Color(0xFFB9AEC9))
                Spacer(Modifier.height(3.dp))
                Text("More", fontSize = 11.sp, maxLines = 1, softWrap = false,
                    fontWeight = if (moreActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (moreActive) Color.White else Color(0xFFB9AEC9))
            }
        }
    }
    if (showMore) {
        AlertDialog(onDismissRequest = { showMore = false },
            containerColor = Color(0xFF0D0B13), shape = RoundedCornerShape(28.dp),
            title = { Text("More", fontWeight = FontWeight.Black, fontSize = 22.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    moreScreens.forEach { s ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (s == current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { showMore = false; onPick(s) }
                            .defaultMinSize(minHeight = 52.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(NavIcons[s]!!, s.label, Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(14.dp))
                            Text(s.label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMore = false }) { Text("Close") }
            })
    }
}

@Composable
fun Onboarding(done: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    // First install: ask every permission upfront (storage, notifications,
    // mic) in one system dialog; overlay + battery are settings screens.
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { }
    fun askPermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT <= 32) perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        permLauncher.launch(perms.toTypedArray())
        if (!Settings.canDrawOverlays(ctx)) try {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + ctx.packageName))) } catch (e: Exception) {}
        try {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + ctx.packageName))) } catch (e: Exception) {}
    }
    val pages = listOf(
        "Welcome to ${Brand.LAUNCHER_NAME}" to "Minecraft Java Edition on Android, crafted by ${Brand.AUTHOR}. Portrait launcher, landscape game, black theme, smooth controls.",
        "Permissions" to "Storage for instances, notifications for downloads and replay renders, overlay for the floating replay button, microphone only if you enable replay mic mix. Each can be skipped and changed later in Manage.",
        "First instance" to "Pick a version, choose RAM, press PLAY. Java version is auto-selected per Minecraft version."
    )
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding().padding(16.dp),
        contentAlignment = Alignment.Center) {
        val compact = maxHeight < 430.dp
        Card(Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A))) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(if (compact) 18.dp else 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.lama_logo), "Lama logo",
                        Modifier.size(if (compact) 56.dp else 96.dp))
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(Brand.LAUNCHER_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("by ${Brand.AUTHOR}", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                AnimatedContent(step, label = "onboard") { i ->
                    Column {
                        Text(pages[i].first, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(pages[i].second, color = Color(0xFFD3DEE7), fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (step == 1) {
                    Button(onClick = { askPermissions() },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)) {
                        Text("Allow all permissions")
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row {
                    OutlinedButton(onClick = done, Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Skip") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { if (step < 2) step++ else done() },
                        modifier = Modifier.defaultMinSize(minWidth = 120.dp, minHeight = 48.dp)) {
                        Text(if (step < 2) "Next" else "Start")
                    }
                }
            }
        }
    }
}

@Composable
fun PlayScreen(store: Store, instances: List<Instance>, selected: Int,
               onSelectInstance: (Int) -> Unit,
               accounts: List<Account>, accountIdx: Int,
               onSelectAccount: (Int) -> Unit, persist: () -> Unit,
               status: String, compact: Boolean,
               preparing: Boolean = false, prepLabel: String = "", prepProgress: Float = -1f,
               onNavigate: (Screen) -> Unit = {},
               onPlay: () -> Unit) {
    // Premium portrait home (ui-ux-pro-max + frontend-design rules):
    // hero banner, one clear PLAY action, 2-column menu grid, clean spacing,
    // 48dp+ touch targets, no squeezed cards. Own clean-room code.
    val inst = instances.getOrNull(selected)
    val account = accounts.getOrNull(accountIdx)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var homeMsg by remember { mutableStateOf("") }
    val jarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            homeMsg = "Executing jar..."
            val result = withContext(Dispatchers.IO) {
                try {
                    val dir = File(ctx.filesDir, "execute").apply { mkdirs() }
                    val jar = File(dir, "execute-${System.currentTimeMillis()}.jar")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        jar.outputStream().use { input.copyTo(it) } }
                    val major = if (inst?.java == "Auto" || inst == null)
                        JavaPicker.javaFor(inst?.version ?: "1.12.1")
                        else inst.java.toIntOrNull() ?: 21
                    val proc = GameLauncher.executeJar(ctx, jar, major) { }
                    if (proc != null) "Jar running with Java $major - see Share log for output."
                    else "Jar has no Main-Class - cannot execute."
                } catch (e: Exception) { "Execute jar failed: ${e.message}" }
            }
            homeMsg = result
        }
    }
    val saveLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use {
                it.write(GameLog.fullText(ctx).toByteArray()) }
            homeMsg = "Log saved as .txt"
        } catch (e: Exception) { homeMsg = "Save log failed: ${e.message}" }
    }
    fun shareLog() {
        try {
            val f = GameLog.txtFile(ctx)
            val uri = FileProvider.getUriForFile(ctx, "com.itspawan.lama.files", f)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Lama by Its2Pawan - launch log")
                putExtra(Intent.EXTRA_TEXT, "Lama launch log (Its2Pawan) - game did not start, please check.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "Share Lama log"))
        } catch (e: Exception) { homeMsg = "Share log failed: ${e.message}" }
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Hero banner: logo, brand, account
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2A0A4A), Color(0xFF12081F), Color(0xFF050505))))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                .clickable { onNavigate(Screen.Accounts) }
                .padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.lama_logo), "Lama logo",
                        Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Brand.LAUNCHER_NAME.uppercase(), fontSize = 34.sp, lineHeight = 36.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 2.sp, maxLines = 1)
                        Text("Minecraft Java Edition", color = Color(0xFFD8CFF0), fontSize = 14.sp, maxLines = 1)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, null, Modifier.size(16.dp), tint = accent)
                            Spacer(Modifier.width(6.dp))
                            Text(account?.username ?: "No account", fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("  ·  ${account?.type ?: ""}", color = Color(0xFFB9AEC9),
                                fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
            if (accounts.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEachIndexed { i, acc ->
                        FilterChip(selected = i == accountIdx, onClick = { onSelectAccount(i) },
                            label = { Text(acc.username, fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(38.dp)) }
                }
            }
            // Menu grid: 2 columns, generous tiles
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MenuTile(Modifier.weight(1f), Icons.Default.Gamepad, "Controls", "Buttons & presets") { onNavigate(Screen.Controls) }
                    MenuTile(Modifier.weight(1f), Icons.Default.Extension, "Mods", "Mods & modpacks") { onNavigate(Screen.Mods) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MenuTile(Modifier.weight(1f), Icons.Default.FolderOpen, "Files", "Game directory") { onNavigate(Screen.Files) }
                    MenuTile(Modifier.weight(1f), Icons.Default.Settings, "Settings", "Video & Java") { onNavigate(Screen.Settings) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MenuTile(Modifier.weight(1f), Icons.Default.GridView, "Instances", "Versions & loader") { onNavigate(Screen.Instances) }
                    MenuTile(Modifier.weight(1f), Icons.Default.PlayCircle, "Execute jar", "Installer / tool") { jarPicker.launch("*/*") }
                }
            }
            // Secondary actions list
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
                border = BorderStroke(1.dp, Color(0xFF2B2138))) {
                Column {
                    HomeMenuRow(Icons.Default.Share, "Share log", "Send full launch log (.txt)") { shareLog() }
                    HorizontalDivider(color = Color(0xFF211A2E), modifier = Modifier.padding(horizontal = 18.dp))
                    HomeMenuRow(Icons.Default.Save, "Save log", "Save full log as .txt file") { saveLogLauncher.launch("lama-launch-log.txt") }
                    HorizontalDivider(color = Color(0xFF211A2E), modifier = Modifier.padding(horizontal = 18.dp))
                    HomeMenuRow(Icons.Default.Download, "Download by link", "Mods, packs, files by URL") { onNavigate(Screen.Download) }
                }
            }
            if (preparing) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF120B1D)),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))) {
                    Column(Modifier.padding(18.dp)) {
                        Text(prepLabel.ifEmpty { "Preparing Java automatically..." },
                            color = Color(0xFFE6DFF7), fontSize = 15.sp, lineHeight = 20.sp)
                        Spacer(Modifier.height(12.dp))
                        if (prepProgress >= 0f) LinearProgressIndicator(progress = { prepProgress }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            val shown = homeMsg.ifEmpty { status }
            if (shown.isNotEmpty()) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
                    border = BorderStroke(1.dp, Color(0xFF2B2138))) {
                    Text(shown, Modifier.padding(18.dp), color = Color(0xFFD8CFF0),
                        fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.height(14.dp))
        // Bottom dock: instance selector + big PLAY (always visible)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
            border = BorderStroke(1.dp, Color(0xFF2B2138))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    instances.forEachIndexed { i, it2 ->
                        FilterChip(selected = i == selected, onClick = { onSelectInstance(i) },
                            label = { Text("${it2.name} · ${it2.version} · ${it2.loader}",
                                fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(40.dp)) }
                }
                val profiles = remember(inst?.id) { store.loadProfiles() }
                var presetTick by remember { mutableIntStateOf(0) }
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Controls", color = Color(0xFFB9AEC9), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    profiles.forEach { prof ->
                        val isPreset = inst?.controlProfile == prof.id ||
                            (inst?.controlProfile.isNullOrEmpty() && store.activeProfileId == prof.id)
                        FilterChip(selected = isPreset, onClick = {
                            inst?.controlProfile = prof.id; store.activeProfileId = prof.id
                            persist(); presetTick++
                        }, label = { Text(prof.name, fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(36.dp)) }
                    if (presetTick < 0) Text("")
                }
                Box(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (preparing) Brush.horizontalGradient(listOf(Color(0xFF3A3A3A), Color(0xFF2A2A2A)))
                        else Brush.horizontalGradient(listOf(accent, Color(0xFF6D28D9))))
                    .clickable(enabled = !preparing) { onPlay() }
                    .semantics { contentDescription = "Play" },
                    contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, null, Modifier.size(30.dp), tint = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Text(if (preparing) "PREPARING" else "PLAY", fontSize = 24.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 3.sp,
                            color = Color.White, maxLines = 1, softWrap = false)
                    }
                }
                Text("Minecraft ${inst?.version ?: "-"}  ·  Java " +
                    "${inst?.let { if (it.java == "Auto") JavaPicker.javaFor(it.version) else it.java } ?: "-"}  ·  " +
                    "${inst?.ramMb ?: 0} MB  ·  ${inst?.renderer ?: ""}  ·  by ${Brand.AUTHOR}",
                    color = Color(0xFF8E82A3), fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MenuTile(modifier: Modifier, icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(modifier.height(104.dp).clickable { onClick() }
        .semantics { contentDescription = title },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0B13)),
        border = BorderStroke(1.dp, Color(0xFF2B2138))) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                Icon(icon, title, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = Color(0xFFB9AEC9), fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeMenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }
        .defaultMinSize(minHeight = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center) {
            Icon(icon, title, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color(0xFFB9AEC9), fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF8E82A3))
    }
}
