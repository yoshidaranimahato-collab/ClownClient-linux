package pro.clownclient.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pro.cslauncher.core.account.AccountRepository
import pro.cslauncher.core.account.InMemorySecretStore
import pro.cslauncher.core.component.ComponentManager
import pro.cslauncher.core.download.DownloadManager
import pro.cslauncher.core.install.Installer
import pro.cslauncher.core.install.LauncherDirs
import pro.cslauncher.core.launch.DesktopGameProcess
import pro.cslauncher.core.launch.LaunchInput
import pro.cslauncher.core.launch.LaunchPlanner
import pro.cslauncher.core.launch.LaunchStateMachine
import pro.cslauncher.core.meta.VersionManifest
import pro.cslauncher.core.meta.VersionManifestRepository
import pro.cslauncher.core.net.UrlConnectionTransport
import pro.cslauncher.core.platform.PlatformInfo
import pro.cslauncher.core.profile.Profile
import pro.cslauncher.core.profile.ProfileStore
import pro.cslauncher.core.renderer.ContextKind
import pro.cslauncher.core.renderer.RendererConfig
import pro.cslauncher.core.runtime.RuntimeManager
import pro.cslauncher.core.runtime.RuntimeSelector
import pro.cslauncher.core.util.CsLog
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Blue = Color(0xFF2589FF)

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "ClownClient — Linux", resizable = true) {
        MaterialTheme { DesktopLauncher() }
    }
}

private data class DesktopServices(
    val dirs: LauncherDirs,
    val http: UrlConnectionTransport,
    val downloads: DownloadManager,
    val manifestRepo: VersionManifestRepository,
    val installer: Installer,
    val runtimes: RuntimeManager,
    val profiles: ProfileStore,
    val accounts: AccountRepository,
    val platform: PlatformInfo,
)

private fun services(): DesktopServices {
    val home = Path.of(System.getProperty("user.home"))
    val dirs = LauncherDirs(home.resolve(".local/share/clownclient"))
    dirs.createBase()
    val http = UrlConnectionTransport(userAgent = "ClownClient-Linux/1.0")
    val downloads = DownloadManager(http)
    val platform = PlatformInfo.host()
    val runtimeHomes = listOf(Path.of(System.getProperty("java.home")))
    return DesktopServices(
        dirs, http, downloads,
        VersionManifestRepository(http, dirs.cache.resolve("version_manifest_v2.json")),
        Installer(dirs, http, downloads, platform),
        RuntimeManager(dirs, platform, runtimeHomes),
        ProfileStore(dirs.config.resolve("profiles.json"), dirs),
        AccountRepository(dirs.config.resolve("accounts.json"), InMemorySecretStore()),
        platform
    )
}

@Composable
private fun DesktopLauncher() {
    val scope = rememberCoroutineScope()
    val api = remember { services() }
    var manifest by remember { mutableStateOf<VersionManifest?>(null) }
    var selectedVersion by remember { mutableStateOf("") }
    var offlineName by remember { mutableStateOf("Player") }
    var memoryText by remember { mutableStateOf("2048") }
    var widthText by remember { mutableStateOf("1280") }
    var heightText by remember { mutableStateOf("720") }
    var status by remember { mutableStateOf("Loading Minecraft version list…") }
    var busy by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf("") }
    var gameProcess by remember { mutableStateOf<DesktopGameProcess?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { api.manifestRepo.load() } }
            .onSuccess {
                manifest = it
                selectedVersion = it.latestRelease ?: it.versions.firstOrNull()?.id.orEmpty()
                status = "Ready"
            }
            .onFailure { status = "Could not load version list: ${it.message}" }
    }

    fun append(line: String) {
        log = (log + line + "\n").takeLast(40000)
    }

    Column(Modifier.fillMaxSize().background(Navy).padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("CLOWNCLIENT", color = Color.White, style = MaterialTheme.typography.h4)
        Text("LINUX DESKTOP", color = Blue, style = MaterialTheme.typography.subtitle1)
        Divider(color = Blue.copy(alpha = .5f))
        Text("Play Minecraft Java Edition", color = Color.White, style = MaterialTheme.typography.h6)
        Text("Version", color = Color.LightGray)
        Box {
            OutlinedButton(onClick = { menuOpen = true }, enabled = !busy && manifest != null) {
                Text(selectedVersion.ifBlank { "Loading versions…" }, color = Color.White)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                manifest?.versions?.filter { it.type == pro.cslauncher.core.meta.VersionType.RELEASE }?.take(80)?.forEach { v ->
                    DropdownMenuItem(onClick = { selectedVersion = v.id; menuOpen = false }) { Text(v.id) }
                }
            }
        }
        Text("Player name (offline account)", color = Color.LightGray)
        OutlinedTextField(value = offlineName, onValueChange = { offlineName = it }, enabled = !busy && !running,
            singleLine = true, placeholder = { Text("3–16 letters, numbers or underscore") })
        Text("Memory (MB)", color = Color.LightGray)
        OutlinedTextField(value = memoryText, onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) memoryText = it },
            enabled = !busy && !running, singleLine = true, placeholder = { Text("2048") })
        Text("Game window (width × height)", color = Color.LightGray)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = widthText, onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) widthText = it },
                enabled = !busy && !running, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text("1280") })
            OutlinedTextField(value = heightText, onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) heightText = it },
                enabled = !busy && !running, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text("720") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(enabled = !busy && !running && selectedVersion.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    log = ""
                    try {
                        status = "Preparing launcher folders…"
                        withContext(Dispatchers.IO) { api.dirs.createBase() }
                        status = "Installing Minecraft $selectedVersion (libraries, assets and client)…"
                        val report = withContext(Dispatchers.IO) { api.installer.install(selectedVersion, manifest) }
                        append("Install complete: $report")
                        status = "Checking Java runtime…"
                        val resolved = withContext(Dispatchers.IO) { api.installer.resolve(selectedVersion, manifest) }
                        val required = RuntimeSelector.requiredMajorFor(resolved.meta.javaMajor)
                        DesktopRuntimeProvisioner(api.dirs, api.platform, api.http, api.downloads, api.runtimes).ensure(required) { msg ->
                            status = msg
                        }
                        val runtimeChoice = api.runtimes.list().let {
                            RuntimeSelector.select(required, resolved.meta.usesLwjgl3, it, api.platform)
                        }
                        val runtime = runtimeChoice.runtime ?: error(
                            "${runtimeChoice.reason}. Install a matching Java runtime and retry."
                        )
                        if (!pro.cslauncher.core.account.OfflineIdentity.validName(offlineName))
                            error("Offline player name must be 3–16 letters, numbers or underscore.")
                        val account = api.accounts.addOffline(offlineName)
                        val session = api.accounts.session(account, "0")
                        val memoryMb = memoryText.toIntOrNull()?.takeIf { it in 512..65536 }
                            ?: error("Memory must be between 512 and 65536 MB.")
                        val windowWidth = widthText.toIntOrNull()?.takeIf { it in 640..7680 }
                            ?: error("Window width must be between 640 and 7680 pixels.")
                        val windowHeight = heightText.toIntOrNull()?.takeIf { it in 480..4320 }
                            ?: error("Window height must be between 480 and 4320 pixels.")
                        val profile = Profile(name = "ClownClient", versionId = selectedVersion, memoryMb = memoryMb)
                        api.profiles.upsert(profile)
                        val gameDir = profile.gameDir(api.dirs)
                        Files.createDirectories(gameDir)
                        val sessionDir = api.dirs.sessions.resolve(
                            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-" + profile.id.take(8)
                        )
                        Files.createDirectories(sessionDir.resolve("tmp"))
                        val renderer = RendererConfig("system-gl", ContextKind.DESKTOP_GL, null, null, null, emptyMap(), emptyMap())
                        val plan = LaunchPlanner(api.dirs, api.platform).plan(
                            LaunchInput(profile, resolved, runtime, session, renderer, memoryMb, windowWidth, windowHeight, sessionDir)
                        )
                        val process = DesktopGameProcess(plan, session.accessToken, LaunchStateMachine())
                        gameProcess = process
                        running = true
                        status = "Launching Minecraft $selectedVersion with Java ${runtime.major}…"
                        val result = withContext(Dispatchers.IO) { process.run(onLine = { line -> append(line) }) }
                        status = "Minecraft exited (code ${result.exitCode ?: "unknown"}). Log: ${result.logFile}"
                        append("Session finished in ${result.durationMs / 1000}s")
                    } catch (e: Exception) {
                        status = "Error: ${e.message ?: e.javaClass.simpleName}"
                        append(status)
                    } finally {
                        running = false
                        busy = false
                        gameProcess = null
                    }
                }
            }, colors = ButtonDefaults.buttonColors(backgroundColor = Blue)) {
                Text(if (busy) "PLEASE WAIT…" else "INSTALL & PLAY", color = Color.White)
            }
            OutlinedButton(enabled = running, onClick = {
                gameProcess?.stop()
                status = "Stopping Minecraft…"
            }) { Text("Stop") }
        }
        Surface(color = Panel, modifier = Modifier.fillMaxWidth()) {
            Text(status, color = Color.White, modifier = Modifier.padding(14.dp))
        }
        Text("Game output", color = Color.White, style = MaterialTheme.typography.h6)
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF05080E)).padding(12.dp)) {
            Text(log.ifBlank { "Launcher and Minecraft output will appear here." }, color = Color(0xFFB8C7DA),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        }
        Text("Game files: ~/.local/share/clownclient • Requires a compatible Java runtime and desktop OpenGL",
            color = Color.Gray, style = MaterialTheme.typography.caption)
    }
}
