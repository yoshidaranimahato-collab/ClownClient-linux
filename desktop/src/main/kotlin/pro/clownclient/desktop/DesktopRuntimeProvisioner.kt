package pro.clownclient.desktop

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pro.cslauncher.core.download.DownloadManager
import pro.cslauncher.core.download.DownloadTask
import pro.cslauncher.core.install.LauncherDirs
import pro.cslauncher.core.net.HttpTransport
import pro.cslauncher.core.platform.PlatformInfo
import pro.cslauncher.core.runtime.RuntimeManager
import pro.cslauncher.core.util.CsJson
import pro.cslauncher.core.util.Integrity
import java.nio.file.Files

/** Downloads a matching Eclipse Temurin JRE and verifies its published SHA-256 before activation. */
class DesktopRuntimeProvisioner(
    private val dirs: LauncherDirs,
    private val platform: PlatformInfo,
    private val http: HttpTransport,
    private val downloads: DownloadManager,
    private val runtimes: RuntimeManager,
) {
    suspend fun ensure(major: Int, progress: (String) -> Unit = {}) {
        require(platform.osName == "linux") { "Automatic runtime setup currently supports Linux only." }
        val arch = when (platform.arch) {
            PlatformInfo.Arch.X86_64 -> "x64"
            PlatformInfo.Arch.ARM64 -> "aarch64"
            PlatformInfo.Arch.X86 -> "x86"
            PlatformInfo.Arch.ARM32 -> "arm"
        }
        val exact = runtimes.list().firstOrNull { it.major == major && it.arch == platform.arch && !it.isAndroidBuild }
        if (exact != null) return
        progress("Finding Java $major for Linux $arch…")
        val api = "https://api.adoptium.net/v3/assets/latest/$major/hotspot?architecture=$arch&image_type=jre&os=linux&vendor=eclipse"
        val first = CsJson.parseToJsonElement(http.getText(api)).jsonArray.firstOrNull()?.jsonObject
            ?: error("No Linux Java $major runtime is published for $arch.")
        val pkg = first["binary"]!!.jsonObject["package"]!!.jsonObject
        val url = pkg["link"]!!.jsonPrimitive.content
        val sha = pkg["checksum"]!!.jsonPrimitive.content
        val name = pkg["name"]?.jsonPrimitive?.content ?: "temurin-$major.tar.gz"
        val archive = dirs.cache.resolve(name)
        Files.createDirectories(archive.parent)
        progress("Downloading Java $major…")
        val result = downloads.downloadOne(DownloadTask(url, archive, Integrity(sha256 = sha), "Java $major runtime"))
        check(result.state != pro.cslauncher.core.download.TaskState.FAILED) { result.error ?: "Java download failed." }
        progress("Verifying and installing Java $major…")
        runtimes.install(archive, "temurin-$major-$arch", sha, "downloaded", androidBuild = false)
        Files.deleteIfExists(archive)
        check(runtimes.list().any { it.major == major && it.arch == platform.arch }) {
            "Java $major installation completed but the runtime could not be detected."
        }
    }
}
