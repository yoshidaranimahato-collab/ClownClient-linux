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
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import pro.cslauncher.core.launch.DesktopGameProcess
import pro.cslauncher.core.launch.LaunchPlan
import pro.cslauncher.core.launch.LaunchStateMachine
import java.io.File
import javax.swing.JFileChooser
import javax.swing.UIManager

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Blue = Color(0xFF2589FF)

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "ClownClient — Linux", resizable = true) {
        MaterialTheme { DesktopLauncher() }
    }
}

@Composable
private fun DesktopLauncher() {
    val scope = rememberCoroutineScope()
    var planFile by remember { mutableStateOf<File?>(null) }
    var accessToken by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready — select a prepared launch-plan.json") }
    var running by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf("") }
    var gameProcess by remember { mutableStateOf<DesktopGameProcess?>(null) }

    Column(Modifier.fillMaxSize().background(Navy).padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("CLOWNCLIENT", color = Color.White, style = MaterialTheme.typography.h4)
        Text("LINUX DESKTOP", color = Blue, style = MaterialTheme.typography.subtitle1)
        Divider(color = Blue.copy(alpha = .5f))
        Text("Game launch", color = Color.White, style = MaterialTheme.typography.h6)
        Text(planFile?.absolutePath ?: "No launch plan selected", color = Color.LightGray)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
                val chooser = JFileChooser()
                chooser.dialogTitle = "Select ClownClient launch-plan.json"
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    planFile = chooser.selectedFile
                    status = "Launch plan selected"
                }
            }, colors = ButtonDefaults.buttonColors(backgroundColor = Blue)) {
                Text("Select launch plan", color = Color.White)
            }
            OutlinedButton(onClick = { planFile = null; status = "Launch plan cleared" }) { Text("Clear") }
        }
        Text("Access token (only needed for online launch plans)", color = Color.LightGray)
        OutlinedTextField(value = accessToken, onValueChange = { accessToken = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text("Microsoft access token") })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(enabled = !running && planFile != null, onClick = {
                val selected = planFile ?: return@Button
                scope.launch {
                    try {
                        val plan = Json { ignoreUnknownKeys = true }.decodeFromString<LaunchPlan>(selected.readText())
                        val process = DesktopGameProcess(plan, accessToken, LaunchStateMachine())
                        gameProcess = process
                        running = true
                        status = "Starting Minecraft " + plan.versionId + "…"
                        log = ""
                        process.run(onLine = { line -> log = (log + line + "\n").takeLast(24000) })
                        status = "Game process exited"
                    } catch (e: Exception) {
                        status = "Launch failed: " + e.message
                    } finally {
                        running = false
                        gameProcess = null
                    }
                }
            }, colors = ButtonDefaults.buttonColors(backgroundColor = Blue)) {
                Text("LAUNCH GAME", color = Color.White)
            }
            OutlinedButton(enabled = running, onClick = { gameProcess?.stop(); status = "Stopping game…" }) { Text("Stop") }
        }
        Surface(color = Panel, modifier = Modifier.fillMaxWidth()) {
            Text(status, color = Color.White, modifier = Modifier.padding(14.dp))
        }
        Text("Game output", color = Color.White, style = MaterialTheme.typography.h6)
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF05080E)).padding(12.dp)) {
            Text(log.ifBlank { "Minecraft output will appear here." }, color = Color(0xFFB8C7DA),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        }
        Text("ClownClient Linux desktop preview • Java 17+ required • Prepared launch plan required",
            color = Color.Gray, style = MaterialTheme.typography.caption)
    }
}
