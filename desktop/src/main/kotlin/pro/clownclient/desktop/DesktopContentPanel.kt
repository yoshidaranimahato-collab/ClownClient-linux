package pro.clownclient.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pro.cslauncher.core.content.*
import pro.cslauncher.core.download.DownloadManager
import pro.cslauncher.core.install.LauncherDirs
import pro.cslauncher.core.net.HttpTransport
import pro.cslauncher.core.profile.Profile
import pro.cslauncher.core.profile.ProfileStore
import java.nio.file.Files
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val ContentBlue = Color(0xFF2589FF)
private val ContentPanel = Color(0xFF111B2D)

@Composable
internal fun DesktopContentPanel(
    dirs: LauncherDirs,
    http: HttpTransport,
    downloads: DownloadManager,
    profileStore: ProfileStore,
    onImportModpack: (java.nio.file.Path) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(profileStore.load().profiles) }
    var selectedId by remember { mutableStateOf(profileStore.load().selectedId ?: profiles.firstOrNull()?.id.orEmpty()) }
    var status by remember { mutableStateOf("Select an instance to manage its content.") }
    var search by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ProjectKind.MOD) }
    var results by remember { mutableStateOf<List<CatalogProject>>(emptyList()) }
    var installedMods by remember { mutableStateOf<List<ModInfo>>(emptyList()) }
    var installedPacks by remember { mutableStateOf<List<PackInfo>>(emptyList()) }
    var expanded by remember { mutableStateOf(false) }
    val profile = profiles.firstOrNull { it.id == selectedId }
    val gameDir = profile?.gameDir(dirs)
    val catalog = remember(http) { ModrinthCatalog(http) }
    val installer = remember(downloads) { CatalogInstaller(downloads) }

    fun refresh() {
        profiles = profileStore.load().profiles
        if (profiles.none { it.id == selectedId }) selectedId = profiles.firstOrNull()?.id.orEmpty()
        val current = profiles.firstOrNull { it.id == selectedId } ?: return
        val dir = current.gameDir(dirs)
        installedMods = runCatching { ModManager(dir).list() }.getOrDefault(emptyList())
        installedPacks = runCatching { ResourcePackManager(dir).list() + ShaderPackManager(dir).list() }.getOrDefault(emptyList())
    }

    LaunchedEffect(selectedId) { refresh() }

    Column(Modifier.fillMaxWidth().background(ContentPanel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("INSTANCES & CONTENT", color = Color.White, style = MaterialTheme.typography.h6)
        if (profiles.isEmpty()) {
            Text("No instance yet. Install and play a Minecraft version first.", color = Color.LightGray)
        } else {
            Box {
                OutlinedButton(onClick = { expanded = true }) {
                    Text(profile?.name ?: "Select instance", color = Color.White)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    profiles.forEach { item ->
                        DropdownMenuItem(onClick = {
                            selectedId = item.id
                            profileStore.select(item.id)
                            expanded = false
                        }) { Text("${item.name} — ${item.effectiveVersionId}") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    runCatching { profileStore.duplicate(profile!!.id, profile.name + " Copy") }
                        .onSuccess { refresh(); status = "Instance duplicated." }
                        .onFailure { status = "Duplicate failed: ${it.message}" }
                }) { Text("DUPLICATE") }
                OutlinedButton(onClick = {
                    val chooser = JFileChooser().apply { dialogTitle = "Export instance profile"; selectedFile = java.io.File("${profile?.name ?: "profile"}.json") }
                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                        runCatching { Files.writeString(chooser.selectedFile.toPath(), profileStore.export(profile!!.id)) }
                            .onSuccess { status = "Profile exported." }
                            .onFailure { status = "Export failed: ${it.message}" }
                    }
                }) { Text("EXPORT") }
                OutlinedButton(onClick = {
                    val chooser = JFileChooser().apply { dialogTitle = "Import instance profile"; fileFilter = FileNameExtensionFilter("JSON profile", "json") }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        runCatching { profileStore.import(Files.readString(chooser.selectedFile.toPath())) }
                            .onSuccess { refresh(); status = "Profile imported." }
                            .onFailure { status = "Import failed: ${it.message}" }
                    }
                }) { Text("IMPORT PROFILE") }
                OutlinedButton(onClick = {
                    runCatching { profileStore.delete(profile!!.id, false) }
                        .onSuccess { refresh(); status = "Instance removed. Its game files were kept." }
                        .onFailure { status = "Delete failed: ${it.message}" }
                }) { Text("REMOVE") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val chooser = JFileChooser().apply { dialogTitle = "Import a mod, resource pack or shader"; isMultiSelectionEnabled = false }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        val file = chooser.selectedFile.toPath()
                        scope.launch {
                            status = "Importing ${file.fileName}…"
                            runCatching { withContext(Dispatchers.IO) {
                                val dir = profile!!.gameDir(dirs)
                                when (file.fileName.toString().substringAfterLast('.', "").lowercase()) {
                                    "mrpack" -> { onImportModpack(file); return@withContext }
                                    "jar" -> ModManager(dir).import(file)
                                    "zip" -> {
                                        val name = file.fileName.toString().lowercase()
                                        if (name.contains("shader")) ShaderPackManager(dir).import(file)
                                        else ResourcePackManager(dir).import(file)
                                    }
                                    else -> error("Supported files: .jar and .zip")
                                }
                            }}.onSuccess { status = "Imported successfully."; refresh() }
                              .onFailure { status = "Import failed: ${it.message}" }
                        }
                    }
                }, colors = ButtonDefaults.buttonColors(backgroundColor = ContentBlue)) { Text("IMPORT FILE", color = Color.White) }
                OutlinedButton(onClick = { refresh(); status = "Instance content refreshed." }) { Text("REFRESH") }
            }
            Text("Installed mods", color = Color.White)
            if (installedMods.isEmpty()) Text("No mods installed.", color = Color.LightGray)
            installedMods.take(30).forEach { mod ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${mod.name} ${mod.version}", color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        runCatching { ModManager(gameDir!!).setEnabled(mod, !mod.enabled) }
                            .onSuccess { refresh(); status = "Updated ${mod.name}." }
                            .onFailure { status = "Could not update mod: ${it.message}" }
                    }) { Text(if (mod.enabled) "DISABLE" else "ENABLE", color = ContentBlue) }
                }
            }
            Text("Resource packs & shaders", color = Color.White)
            if (installedPacks.isEmpty()) Text("No resource packs or shaders installed.", color = Color.LightGray)
            installedPacks.take(30).forEach { pack ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${pack.name}  •  ${if (pack.valid) "Ready" else pack.problem ?: "Invalid"}", color = Color.LightGray, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        runCatching {
                            val dir = gameDir!!
                            if (pack.path.parent.fileName.toString() == "resourcepacks") {
                                val manager = ResourcePackManager(dir)
                                val name = pack.path.fileName.toString()
                                val enabled = manager.enabled()
                                manager.setEnabledOrder(if (name in enabled) enabled - name else enabled + name)
                            } else {
                                val manager = ShaderPackManager(dir)
                                val loader = manager.detectLoader(ModManager(dir).list())
                                val name = pack.path.fileName.toString()
                                manager.setActive(loader, if (manager.active(loader) == name) null else name)
                            }
                        }.onSuccess { status = "Updated ${pack.name}." }
                          .onFailure { status = "Could not update pack: ${it.message}" }
                    }) { Text("TOGGLE", color = ContentBlue) }
                }
            }
            Divider(color = Color.DarkGray)
            Text("Modrinth catalogue", color = Color.White, style = MaterialTheme.typography.subtitle1)
            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search mods, packs or shaders") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(ProjectKind.MOD, ProjectKind.RESOURCE_PACK, ProjectKind.SHADER).forEach { option ->
                    OutlinedButton(onClick = { kind = option; results = emptyList() }) {
                        Text(if (kind == option) "• ${option.name}" else option.name, color = if (kind == option) ContentBlue else Color.White)
                    }
                }
                Button(enabled = search.isNotBlank(), onClick = {
                    scope.launch {
                        status = "Searching Modrinth…"
                        runCatching { withContext(Dispatchers.IO) { catalog.search(search, kind, profile?.versionId, profile?.loader?.type?.name?.lowercase(), 0) } }
                            .onSuccess { results = it; status = "Found ${it.size} projects." }
                            .onFailure { status = "Search failed: ${it.message}" }
                    }
                }) { Text("SEARCH") }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(results) { project ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(project.title, color = Color.White)
                            Text("${project.author ?: "Unknown author"} • ${project.downloads} downloads", color = Color.Gray, style = MaterialTheme.typography.caption)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                status = "Installing ${project.title}…"
                                runCatching { withContext(Dispatchers.IO) {
                                    val file = catalog.files(project.id, profile?.versionId, profile?.loader?.type?.name?.lowercase()).firstOrNull()
                                        ?: error("No compatible file found for this Minecraft version and loader.")
                                    installer.install(catalog, project.title, file, kind, gameDir!!, profile?.versionId, profile?.loader?.type?.name?.lowercase())
                                }}.onSuccess { status = "Installed ${project.title}."; refresh() }
                                  .onFailure { status = "Install failed: ${it.message}" }
                            }
                        }) { Text("INSTALL", color = ContentBlue) }
                    }
                    Divider(color = Color.DarkGray)
                }
            }
        }
        Text(status, color = Color.LightGray, style = MaterialTheme.typography.caption)
    }
}
