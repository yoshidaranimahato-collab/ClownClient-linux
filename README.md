<div align="center">
  <h1>ClownClient Linux</h1>
  <strong>Minecraft: Java Edition launcher for Linux desktop</strong>
  <br><br>
  <a href="https://github.com/yoshidaranimahato-collab/ClownClient-linux/actions/workflows/linux.yml">Linux build status</a> ·
  <a href="https://discord.gg/w7TVxxHhfX">Discord</a>
</div>

---

ClownClient Linux is a desktop launcher frontend for the shared ClownClient launcher core. It installs vanilla Minecraft Java Edition, provisions a compatible Java runtime, and starts the game using the Linux desktop OpenGL path.

## Current Linux features

- Minecraft release version list loaded from the official version manifest.
- Vanilla client, libraries and assets installation.
- Automatic Linux JRE provisioning from Eclipse Adoptium, with SHA-256 verification.
- Offline player profiles.
- Configurable memory allocation and game window dimensions.
- Install and Play, stop process, and live launcher/game output.
- Linux Debian package (.deb) and AppImage packaging through GitHub Actions.
- Launcher data stored under `~/.local/share/clownclient`.

## Download

Open the [latest successful Linux workflow run](https://github.com/yoshidaranimahato-collab/ClownClient-linux/actions/runs/52313052734), sign in to GitHub, and download the **ClownClient-Linux-Desktop** artifact. Extract the ZIP to get the generated Linux packages. Workflow artifacts expire after the retention period shown by GitHub.

To build the latest source, open the [Actions workflow](https://github.com/yoshidaranimahato-collab/ClownClient-linux/actions/workflows/linux.yml) and run **ClownClient Linux Desktop**.

## Install

For the Debian package:

```bash
sudo apt install ./ClownClient_1.0.0-1_amd64.deb
```

For AppImage:

```bash
chmod +x ./ClownClient-1.0.0-x86_64.AppImage
./ClownClient-1.0.0-x86_64.AppImage
```

The exact generated filenames may vary by build. If your Linux desktop blocks AppImage execution, check your distribution's FUSE/AppImage requirements.

## Important scope and limitations

- This Linux desktop frontend currently supports **vanilla Minecraft and offline accounts**.
- Microsoft account sign-in is not wired into this desktop UI yet. Offline mode does not authenticate to online-mode servers.
- Fabric, Forge, NeoForge, modpack import, resource-pack management and skin management are not yet exposed in the Linux UI.
- The launcher has been compiled and packaged in GitHub Actions. It still needs real-world testing on different Linux distributions, GPUs and desktop environments.
- Minecraft versions and mods have their own Java, native-library and graphics compatibility requirements.

Do not use an offline account to bypass Microsoft authentication or Minecraft ownership checks. Use a legitimate account for online-mode servers.

## Development

The desktop module is `desktop/`; shared launcher logic is in `core/`.

Build locally with JDK 17:

```bash
./gradlew :desktop:compileKotlin :desktop:packageDeb :desktop:packageAppImage
```

CI runs on Ubuntu 24.04 and uploads both package formats as a workflow artifact.

## Credits and trademarks

ClownClient is an independent community project. Minecraft is a trademark of Mojang Studios; ClownClient is not affiliated with or endorsed by Mojang or Microsoft. See [LICENSE](LICENSE) and third-party notices for licensing information.
