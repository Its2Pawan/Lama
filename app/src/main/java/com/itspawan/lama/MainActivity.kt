// Lama by Its2Pawan - clean-room Minecraft Java launcher UI
package com.itspawan.lama

import android.net.Uri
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
import kotlinx.coroutines.Dispatchers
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
                // Responsive shell: measures the real window (phone landscape
                // height is only ~360dp) and shrinks rail/padding to fit.
                BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
                    val compact = maxHeight < 430.dp
                    val railWidth = when {
                        maxWidth < 640.dp -> 86.dp
                        compact -> 94.dp
                        else -> 106.dp
                    }
                    val pad = if (compact) 12.dp else 20.dp
                    val sidePad = when { maxWidth > 1100.dp -> 36.dp; maxWidth > 800.dp -> 24.dp; else -> pad }
                    Row(Modifier.fillMaxSize()) {
                        NavRail(screen, railWidth, compact) { screen = it }
                        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = sidePad, vertical = pad), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 1150.dp).fillMaxSize()) {
                            AnimatedContent(screen, transitionSpec = {
                                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 14 }) togetherWith
                                    fadeOut(tween(140))
                            }, label = "screen") { s ->
                                when (s) {
                                    Screen.Play -> PlayScreen(instances.getOrNull(selected), accounts.getOrNull(account), status, compact,
                                        preparing, prepLabel, prepProgress) {
                                        val inst = instances.getOrNull(selected)
                                        if (inst == null) { status = "Create an instance first." }
                                        else if (!preparing) {
                                            // PLAY auto-unpacks the needed Java first, with progress.
                                            preparing = true
                                            scope.launch {
                                                val major = if (inst.java == "Auto") JavaPicker.javaFor(inst.version)
                                                    else inst.java.toIntOrNull() ?: 21
                                                val ready = withContext(Dispatchers.IO) {
                                                    RuntimeManager.ensureReady(store.ctx, major) { frac, label ->
                                                        scope.launch(Dispatchers.Main) { prepProgress = frac; prepLabel = label }
                                                    }
                                                }
                                                preparing = false; prepProgress = -1f; prepLabel = ""
                                                status = if (ready) store.launchCheck(inst) else store.runtimeStatus(major)
                                                store.log = store.log + "\n[${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}] $status"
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
                                    Screen.Accounts -> AccountsScreen(accounts, account, { account = it }, { persist() })
                                    Screen.Settings -> SettingsScreen(store, theme, { theme = it; persist() }, bgUri, { bgUri = it; store.bgImage = it })
                                    Screen.About -> AboutScreen()
                                }
                            }
                            }
                        }
                    }
                }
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
fun Onboarding(done: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val pages = listOf(
        "Welcome to ${Brand.LAUNCHER_NAME}" to "Minecraft Java Edition on Android, crafted by ${Brand.AUTHOR}. Landscape, black theme, smooth controls.",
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
fun PlayScreen(inst: Instance?, account: Account?, status: String, compact: Boolean,
               preparing: Boolean = false, prepLabel: String = "", prepProgress: Float = -1f,
               onPlay: () -> Unit) {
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
                Text("Minecraft Java Edition, anywhere.", color = Color(0xFFC2CED8), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A))) {
            Row(Modifier.padding(if (compact) 16.dp else 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(if (compact) 52.dp else 72.dp).clip(RoundedCornerShape(18.dp))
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
                        color = Color(0xFFC2CED8), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Account: ${account?.username ?: "None"} (${account?.type ?: ""})",
                        color = Color(0xFFC2CED8), fontSize = 14.sp)
                }
                Spacer(Modifier.width(12.dp))
                Button(onClick = onPlay, enabled = !preparing,
                    modifier = Modifier.defaultMinSize(minWidth = if (compact) 128.dp else 156.dp, minHeight = 56.dp),
                    shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp))
                    Text(if (preparing) "PREPARING" else "PLAY", fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
