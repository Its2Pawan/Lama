// Lama by Its2Pawan - clean-room Minecraft Java launcher UI
package com.itspawan.lama

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.itspawan.lama.core.*
import com.itspawan.lama.ui.*
import kotlinx.coroutines.*
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(Store(this)) }
    }
}

enum class Screen(val label: String) { Play("Play"), Instances("Instances"), Mods("Mods"), Replays("Replays"), Controls("Controls"), Accounts("Accounts"), Settings("Settings"), About("About") }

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
                Row(Modifier.fillMaxSize().systemBarsPadding()) {
                    NavRail(screen) { screen = it }
                    Box(Modifier.weight(1f).fillMaxHeight().padding(20.dp)) {
                        AnimatedContent(screen, transitionSpec = {
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith fadeOut(tween(160))
                        }, label = "screen") { s ->
                            when (s) {
                                Screen.Play -> PlayScreen(instances.getOrNull(selected), accounts.getOrNull(account), status) {
                                    val inst = instances.getOrNull(selected)
                                    status = if (inst == null) "Create an instance first." else store.launchCheck(inst)
                                    store.log = store.log + "\n[${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}] $status"
                                }
                                Screen.Instances -> InstancesScreen(store, instances, selected, { selected = it; persist() }, { persist() })
                                Screen.Mods -> ModsScreen(instances.getOrNull(selected)) { persist() }
                                Screen.Replays -> ReplaysScreen(store)
                                Screen.Controls -> ControlsScreen(store)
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

@Composable
fun NavRail(current: Screen, onPick: (Screen) -> Unit) {
    val icons = mapOf(Screen.Play to Icons.Default.PlayArrow, Screen.Instances to Icons.Default.GridView,
        Screen.Mods to Icons.Default.Extension, Screen.Replays to Icons.Default.Movie,
        Screen.Controls to Icons.Default.Gamepad, Screen.Accounts to Icons.Default.Person,
        Screen.Settings to Icons.Default.Settings, Screen.About to Icons.Default.Info)
    Column(Modifier.width(92.dp).fillMaxHeight().background(Color(0xFF050505)).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.lama_logo), "Lama logo",
            Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black))
        Spacer(Modifier.height(16.dp))
        Screen.entries.forEach { s ->
            val active = s == current
            val scale by animateFloatAsState(if (active) 1.08f else 1f, spring(), label = "nav")
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { onPick(s) }.padding(vertical = 8.dp).scale(scale),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icons[s]!!, s.label, tint = if (active) MaterialTheme.colorScheme.primary else Color(0xFF9AA7B1))
                Text(s.label, fontSize = 10.sp, color = if (active) Color.White else Color(0xFF9AA7B1))
            }
        }
        Spacer(Modifier.weight(1f))
        Text("by ${Brand.AUTHOR}", fontSize = 9.sp, color = Color(0xFF66727C))
    }
}

@Composable
fun Onboarding(done: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val pages = listOf(
        "Welcome to ${Brand.LAUNCHER_NAME}" to "Minecraft Java Edition on Android, crafted by ${Brand.AUTHOR}. Landscape, black theme, smooth controls.",
        "Permissions" to "Storage for instances, notifications for downloads and replay renders, overlay for the floating replay button. Each can be skipped.",
        "First instance" to "Pick a version, choose RAM, press PLAY. Java version is auto-selected per Minecraft version."
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(Modifier.width(560.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B))) {
            Column(Modifier.padding(28.dp)) {
                Image(painterResource(R.drawable.lama_logo), "Lama logo", Modifier.size(120.dp))
                Text(Brand.LAUNCHER_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("by ${Brand.AUTHOR}", color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(18.dp))
                AnimatedContent(step, label = "onboard") { i ->
                    Column { Text(pages[i].first, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp)); Text(pages[i].second, color = Color(0xFFB8C4CE)) }
                }
                Spacer(Modifier.height(22.dp))
                Row { OutlinedButton(onClick = done) { Text("Skip") }; Spacer(Modifier.weight(1f))
                    Button(onClick = { if (step < 2) step++ else done() }) { Text(if (step < 2) "Next" else "Start") } }
            }
        }
    }
}

@Composable
fun PlayScreen(inst: Instance?, account: Account?, status: String, onPlay: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.lama_logo), "Lama logo", Modifier.size(72.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(Brand.LAUNCHER_NAME, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Minecraft Java Edition, anywhere.", color = Color(0xFF9AA7B1))
            }
        }
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0B0B)),
            border = BorderStroke(1.dp, Color(0xFF1E1E1E))) {
            Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.Landscape, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(inst?.name ?: "No instance", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Version ${inst?.version ?: "-"}  ·  ${inst?.loader ?: ""}  ·  Java ${inst?.let { if (it.java == "Auto") JavaPicker.javaFor(it.version) else it.java } ?: "-"}  ·  ${inst?.ramMb ?: 0} MB",
                        color = Color(0xFF9AA7B1))
                    Text("Account: ${account?.username ?: "None"} (${account?.type ?: ""})", color = Color(0xFF9AA7B1))
                }
                Button(onClick = onPlay, Modifier.height(64.dp).width(190.dp), shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp))
                    Text("PLAY", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (status.isNotEmpty()) { Spacer(Modifier.height(14.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101418))) {
                Text(status, Modifier.padding(16.dp), color = Color(0xFFCFE8FA)) } }
        Spacer(Modifier.weight(1f))
        Text("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR} - Crafted by ${Brand.AUTHOR}", color = Color(0xFF66727C), fontSize = 12.sp)
    }
}
