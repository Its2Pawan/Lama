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
        Box(Modifier.fillMaxSize().background(Color(theme.background))) {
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
                    val pad = if (compact) 12.dp else 20.dp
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
                                        status, compact, preparing, prepLabel, prepProgress) {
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
                                    Screen.Settings -> SettingsScreen(store, theme, { theme = it; persist() }, bgUri, { bgUri = it; store.bgImage = it })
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
    Row(Modifier.fillMaxWidth().background(Color(0xFF050505))
        .horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Screen.entries.forEach { s ->
            val active = s == current
            Column(Modifier.width(60.dp).defaultMinSize(minHeight = 52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { onPick(s) }
                .semantics { contentDescription = s.label }
                .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(NavIcons[s]!!, s.label, Modifier.size(22.dp),
                    tint = if (active) MaterialTheme.colorScheme.primary else Color(0xFFC2CED8))
                Text(s.label, fontSize = 10.sp, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) Color.White else Color(0xFFC2CED8))
            }
        }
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
               onPlay: () -> Unit) {
    val inst = instances.getOrNull(selected)
    val account = accounts.getOrNull(accountIdx)
    // Scrollable column: nothing clips on ~360dp-high landscape phones.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = if (compact) 56.dp else 76.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.lama_logo), "Lama logo",
                Modifier.size(if (compact) 52.dp else 68.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(Brand.LAUNCHER_NAME,
                    fontSize = if (compact) 28.sp else 34.sp,
                    lineHeight = if (compact) 34.sp else 40.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis)
                Text("Minecraft Java Edition, anywhere.", color = Color(0xFFC2CED8), fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2)
            }
        }
        Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A))) {
            Column(Modifier.padding(18.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Landscape, null, Modifier.size(34.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(inst?.name ?: "No instance", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Version ${inst?.version ?: "-"}  ·  ${inst?.loader ?: ""}  ·  Java " +
                        "${inst?.let { if (it.java == "Auto") JavaPicker.javaFor(it.version) else it.java } ?: "-"}  ·  ${inst?.ramMb ?: 0} MB",
                        color = Color(0xFFC2CED8), fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2)
                    Text("Account: ${account?.username ?: "None"} (${account?.type ?: ""})",
                        color = Color(0xFFC2CED8), fontSize = 14.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, softWrap = false)
                }
              }
              Spacer(Modifier.height(16.dp))
              Button(onClick = onPlay, enabled = !preparing,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp))
                    Text(if (preparing) "PREPARING..." else "PLAY", fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Interface (instance) + profile (account) + controls preset selection,
        // right on Play so nothing needs a trip to another screen before PLAY.
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A))) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Interface & preset", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text("Interface (instance)", color = Color(0xFFC2CED8), fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    instances.forEachIndexed { i, it2 ->
                        FilterChip(selected = i == selected, onClick = { onSelectInstance(i) },
                            label = { Text("${it2.name} · ${it2.version}", fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(36.dp)) }
                }
                Text("Profile (account)", color = Color(0xFFC2CED8), fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEachIndexed { i, acc ->
                        FilterChip(selected = i == accountIdx, onClick = { onSelectAccount(i) },
                            label = { Text("${acc.username} (${acc.type})", fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(36.dp)) }
                }
                Text("Controls preset", color = Color(0xFFC2CED8), fontSize = 13.sp)
                val profiles = remember(inst?.id) { store.loadProfiles() }
                var presetTick by remember { mutableIntStateOf(0) }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    profiles.forEach { prof ->
                        val isPreset = inst?.controlProfile == prof.id ||
                            (inst?.controlProfile.isNullOrEmpty() && store.activeProfileId == prof.id)
                        FilterChip(selected = isPreset, onClick = {
                            inst?.controlProfile = prof.id
                            store.activeProfileId = prof.id
                            persist(); presetTick++
                        }, label = { Text(prof.name, fontSize = 13.sp, maxLines = 1) },
                            modifier = Modifier.height(36.dp)) }
                    // presetTick read so the row recomposes after a tap
                    if (presetTick < 0) Text("")
                }
            }
        }
        if (preparing) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101418))) {
                Column(Modifier.padding(16.dp)) {
                    Text(prepLabel.ifEmpty { "Preparing Java automatically..." },
                        color = Color(0xFFCFE8FA), fontSize = 15.sp, lineHeight = 21.sp)
                    Spacer(Modifier.height(10.dp))
                    if (prepProgress >= 0f) LinearProgressIndicator(progress = { prepProgress }, Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("One-time automatic unpack. No manual step needed.",
                        color = Color(0xFF93A3B0), fontSize = 13.sp)
                }
            }
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101418))) {
                Text(status, Modifier.padding(16.dp), color = Color(0xFFCFE8FA), fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR} - Crafted by ${Brand.AUTHOR}",
            color = Color(0xFF93A3B0), fontSize = 13.sp)
    }
}
