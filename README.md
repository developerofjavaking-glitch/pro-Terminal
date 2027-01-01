<p align="center">
  <img src="docs/banner.svg" alt="Terminal Pro Banner" width="100%" />
</p>

<p align="center">
  <img src="docs/logo.svg" alt="Terminal Pro Classic Logo" width="84" />
</p>

<p align="center">
  <strong>A fast, Termux-inspired Android terminal emulator powered by a native C11 POSIX PTY + C++17 core (<code>libterminalpro.so</code>), real-time official Termux bootstrapper installer, inline interactive shell prompt, dynamic Green&#x21C4;Red launcher icon, <code>termux-setup-storage</code>, and automated APK + RAR GitHub Releases.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/App-Terminal%20Pro-39D353?style=for-the-badge&logo=gnubash&logoColor=white" alt="App Name" />
  <img src="https://img.shields.io/badge/Package-ttkno.terminalrop.bdcreator.talha-0D1117?style=for-the-badge&labelColor=161B22" alt="Package Name" />
  <img src="https://img.shields.io/badge/Native-C11%20%2B%20C%2B%2B17%20NDK-00599C?style=for-the-badge&logo=cplusplus&logoColor=white" alt="C11 and C++17 NDK" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Min SDK" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose" />
  <img src="https://img.shields.io/github/actions/workflow/status/developerofjavaking-glitch/pro-Terminal/build.yml?style=for-the-badge&label=APK%20%2B%20RAR&logo=githubactions&logoColor=white" alt="GitHub Actions Build" />
</p>

---

## Live Preview (Inline Termux Prompt & Native Core)

<p align="center">
  <img src="docs/demo.gif" alt="Terminal Pro Inline Shell and Native C/C++ Demo" width="760" />
</p>

> *Type directly inside the scrolling inline `$` prompt with a blinking movable cursor, inspect `libterminalpro.so` via `termux-info`, link Android shared storage with `termux-setup-storage`, and navigate directories with persistent shell state.*

---

## Core Capabilities

<p align="center">
  <img src="docs/features-grid.svg" alt="Terminal Pro Feature Grid" width="100%" />
</p>

---

## Dynamic Launcher Icon & Termux Shared Storage

<p align="center">
  <img src="docs/icon-and-storage.gif" alt="Dynamic Green and Red Launcher Icon Lifecycle" width="760" />
</p>

- **Dynamic Green &#x21C4; Red Launcher Icon** (like a dynamic Calendar icon):
  - **Idle (Green)**: When no sessions are running, the home-screen icon displays the classic green emblem (`LauncherGreen`).
  - **Active (Red)**: Opening Terminal Pro switches the icon to red (`LauncherRed`).
  - **Minimized (Stays Red)**: Pressing Home or switching apps keeps the icon red while your shell sessions remain alive.
  - **Close All & Exit (Green Restored)**: Closing all sessions and exiting restores the green icon cleanly.
- **Termux Shared Storage (`termux-setup-storage`)**:
  - Run `termux-setup-storage` in the terminal (or tap **Setup Storage** in the drawer/settings) to grant storage access and create Termux-compatible symlinks under `~/storage`:
    `shared`, `downloads`, `dcim`, `pictures`, `music`, `movies`, `documents`, `external-1`.

---

## Native C11 & C++17 Engine (`libterminalpro.so`)

Terminal Pro includes a native Android NDK layer compiled with **CMake 3.22.1** and **16 KB page alignment** (`-Wl,-z,max-page-size=16384`) for Android 15+/16+ compatibility across all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`):

| File | Language | Purpose |
| --- | --- | --- |
| `app/src/main/cpp/pty_native.h` / `pty_native.c` | **C11** | POSIX pseudo-terminal lifecycle: `posix_openpt`, `grantpt`, `unlockpt`, `ptsname_r`, `fork`/`setsid`, `TIOCSCTTY`, `TIOCSWINSZ`, `kill(-pid, sig)`, `waitpid`, non-blocking PTY read/write |
| `app/src/main/cpp/terminal_core.hpp` / `terminal_core.cpp` | **C++17** | Fast ANSI CSI/OSC escape stripper, legacy Termux prefix detector, native engine version reporting, and JNI exports |
| `app/src/main/cpp/CMakeLists.txt` | **CMake** | Builds `libterminalpro.so` with static C++ runtime (`c++_static`) and Android `log` linking |
| `app/src/main/java/com/example/core/NativeTerminalBridge.kt` | **Kotlin JNI** | Safe loader with `UnsatisfiedLinkError` fallback so builds without a local NDK still run smoothly |

In **GitHub Actions**, NDK (`27.2.12479018`) and CMake (`3.22.1`) are automatically installed and `libterminalpro.so` is compiled and verified inside the APK for every ABI. If an environment does not have the NDK installed locally, Gradle skips the native block cleanly unless `-PenableNativeBuild=true` or `TERMPRO_NATIVE_BUILD=true` is passed.

---

## Real-Time Termux Bootstrapper Flow

<p align="center">
  <img src="docs/bootstrap-flow.gif" alt="Real-Time Termux Bootstrapper Animation" width="760" />
</p>

### How Terminal Pro makes Termux packages work properly under `ttkno.terminalrop.bdcreator.talha`
Official Termux bootstrap archives hardcode `/data/data/com.termux/files/usr` and `/data/data/com.termux/files/home` inside script shebangs (like `bin/pkg`), config files, and absolute symlinks—causing `bad interpreter: No such file or directory` on any custom package name. Terminal Pro solves this automatically during installation **and** on startup for existing installs:

1. **Auto ABI detection**: Maps `Build.SUPPORTED_ABIS` directly to `aarch64`, `arm`, `x86_64`, or `i686`.
2. **Real-time streaming download**: Uses `OkHttp` with live byte progress, smoothed transfer speed, ETA, and SHA-256 digest verification tracked through a 5-stage visual pipeline stepper.
3. **Zip Slip-safe extraction & POSIX symlinks**: Unpacks into a staging directory, recreates `SYMLINKS.txt` links with `Os.symlink()`, and preserves executable bits via `Os.chmod()`.
4. **Automatic prefix & shebang rewriter**: Scans extracted non-ELF text scripts, config files, and symlinks (`Os.lstat`/`Os.readlink`) to rewrite `/data/data/com.termux/files/usr` &#x2192; your app's `PREFIX` and `/data/data/com.termux/files/home` &#x2192; your app's `HOME` while preserving exact file permissions.
5. **Custom `apt.conf` & environment setup**: Generates `etc/apt/apt.conf` and `etc/apt/apt.conf.d/00-terminal-pro.conf`, and exports `PREFIX`, `HOME`, `TMPDIR`, `LD_LIBRARY_PATH`, `APT_CONFIG`, `DPKG_ADMINDIR`, `SSL_CERT_FILE`, `CURL_CA_BUNDLE`, `TERMINFO`, and `BASH_ENV`.
6. **Offline SAF ZIP import & integrity checks**: Import any local `bootstrap-*.zip` via Android's zero-permission document picker, inspect `SYMLINKS.txt`, verify integrity, or cleanly reinstall.
7. **Universal device fallback**: Automatically detects Android W^X SELinux restrictions—running extracted Termux `bash`/`sh` natively where permitted, and falling back cleanly to `/system/bin/sh` with `PREFIX` env vars configured otherwise.

> **Note:** Compiled native ELF binaries are skipped by the text rewriter; shared libraries are resolved via `LD_LIBRARY_PATH="$PREFIX/lib"`, though individual upstream Termux `.deb` ELF binaries with hardcoded paths may still depend on Termux's original prefix.

---

## 6 Classic Terminal Color Schemes

<p align="center">
  <img src="docs/themes-showcase.gif" alt="Terminal Pro 6 Themes Showcase" width="760" />
</p>

| Theme | Style |
| --- | --- |
| **Phosphor Classic** | Termux emerald green `#39D353` on deep obsidian `#0A0E14` |
| **Dracula** | Electric violet, pink & cyan night palette |
| **Monokai Pro** | Warm charcoal with amber syntax highlights |
| **Amber CRT** | Vintage VT100 phosphor amber glow |
| **Nord Arctic** | Calm polar slate & frost blues |
| **Solarized Light** | Crisp daylight parchment contrast |

---

## App Identity

| Field | Value |
| --- | --- |
| **App Name** | Terminal Pro |
| **Package ID (`applicationId`)** | `ttkno.terminalrop.bdcreator.talha` |
| **Version** | `1.0` (Workbench Edition) |
| **Creator** | `bdcreator · talha` |
| **Min Android** | Android 7.0 Nougat (API 24) |
| **Native Stack** | C11 (`pty_native.c`) + C++17 (`terminal_core.cpp`) via CMake 3.22.1 & NDK |
| **UI Stack** | Kotlin + Jetpack Compose + Material Design 3 |
| **Fonts Bundled** | `JetBrains Mono` (terminal) & `Inter` (UI) |
| **Bootstrap Source** | Official [`termux/termux-packages`](https://github.com/termux/termux-packages/releases) GitHub Releases |

---

## Key Features (Workbench Edition)

### Authentic Inline Interactive Shell
- **No chat input box or send button**: Type directly inside the active `$` prompt line inside the scrolling terminal buffer with a blinking movable cursor.
- **Persistent interactive stdin/stdout shell**: `cd`, `export`, `alias`, interactive `read` prompts, `\r` carriage-return progress-bar overwrites, `^C` interrupt, `^D` EOF, and `^L` screen clear.
- **Full Extra Keys Bar**: `ESC`, `TAB`, sticky `CTRL`, sticky `ALT`, `/`, `-`, `|`, `~`, `←`, `→`, `HOME`, `END`, `^C`, `^D`, `^L`, `↑`, `↓`, `$`, `_`, `>`, `&&`, `*`, `..`.
- **Multi-Session Tabs & Controls**: Create, rename, switch, search inside output, share logs, and **Close All & Exit** (restoring the green launcher icon).

### File Explorer, Snippets & Workbench Controls
- **Built-in File Explorer & Inline Editor**: Browse `$HOME`, `$PREFIX`, and `~/storage`, create files/folders, inspect sizes, and edit text/scripts right inside the app.
- **Quick Commands & Custom Snippets**: Search, edit, create, persist (DataStore), insert, or run categorized shortcuts (*System*, *Termux*, *Files*, *Network*).
- **ANSI TrueColor & Display Controls**: Full 16 / 256 / 24-bit TrueColor rendering, pinch-to-zoom (`10sp`–`22sp`), Block/Underline/Bar cursors, line wrap, haptics, Keep Screen On, and Settings reset.

---

## Supported Architectures

| Termux Arch | Android ABI | Native `.so` | Bootstrap Archive |
| --- | --- | --- | --- |
| `aarch64` | `arm64-v8a` | `libterminalpro.so` | `bootstrap-aarch64.zip` |
| `arm` | `armeabi-v7a` | `libterminalpro.so` | `bootstrap-arm.zip` |
| `x86_64` | `x86_64` | `libterminalpro.so` | `bootstrap-x86_64.zip` |
| `i686` | `x86` | `libterminalpro.so` | `bootstrap-i686.zip` |

Default official mirror:
```text
https://github.com/termux/termux-packages/releases/latest/download/
```

---

## Architecture

<p align="center">
  <img src="docs/architecture.svg" alt="Terminal Pro Architecture Diagram" width="100%" />
</p>

```text
app/src/main/
├── cpp/
│   ├── CMakeLists.txt               # CMake 3.22.1 build (16 KB page alignment, c++_static)
│   ├── pty_native.h / pty_native.c  # C11 POSIX PTY spawn, resize, signal, read/write, wait
│   └── terminal_core.hpp / .cpp     # C++17 ANSI stripper, prefix detector & JNI exports
└── java/com/example/
    ├── MainActivity.kt              # Edge-to-edge host, icon lifecycle, storage & exit flow
    ├── model/TerminalModels.kt      # Immutable state, sessions, bootstrap & snippet models
    ├── data/TerminalPreferences.kt  # DataStore Preferences & snippet persistence
    ├── core/
    │   ├── AnsiParser.kt            # 16 / 256 / 24-bit ANSI SGR escape parser
    │   ├── DeviceSpecs.kt           # Real ABI, kernel, RAM, storage, battery & SELinux check
    │   ├── FileBrowserHelper.kt     # Safe directory listing & inline text file read/write
    │   ├── LauncherIconManager.kt   # Dynamic LauncherGreen <-> LauncherRed alias switcher
    │   ├── NativeTerminalBridge.kt  # Safe JNI wrapper for libterminalpro.so + fallback
    │   ├── StorageSetupManager.kt   # termux-setup-storage permissions & ~/storage symlinks
    │   ├── TermuxBootstrapManager.kt # Streaming ZIP download, SHA-256, SYMLINKS & patcher
    │   └── TerminalEngine.kt        # Persistent interactive stdin/stdout shell + built-ins
    └── ui/
        ├── TerminalViewModel.kt     # StateFlow coordinator, cursor edit, search & exit logic
        ├── theme/                   # Color.kt (6 schemes), Type.kt (bundled TTFs), Theme.kt
        ├── components/              # TerminalTopBar, ExtraKeysBar, TerminalDrawerContent
        └── screens/                 # Terminal, FileExplorer, Bootstrap, Snippets, Settings, About
```

---

## Direct APK + RAR via GitHub Actions

<p align="center">
  <img src="docs/github-actions-pipeline.svg" alt="GitHub Actions Direct APK Pipeline" width="100%" />
</p>

The workflow at [`.github/workflows/build.yml`](.github/workflows/build.yml) compiles the **C11 + C++17 native engine (`libterminalpro.so`)**, builds the **direct installable APK**, verifies bundled native ABIs, packs a **`.rar` archive**, and **automatically publishes both to GitHub Releases** with a release tag, title, SHA-256 checksums, and release notes on every push to `main`/`master`, manual dispatch, or version tag (`v*`).

- Uses the runner's preinstalled Android SDK (`cmdline-tools/latest/bin/sdkmanager`) instead of the deprecated `android-actions/setup-android@v3` action.
- Installs **NDK `27.2.12479018`** (if missing) and **CMake `3.22.1`**, passing `-PenableNativeBuild="true"` (configurable via the `enable_native_cpp` manual input).
- Verifies `libterminalpro.so` ABIs inside the built APK with `unzip -l` and prints the exact ABI list in the generated `release_notes.md`.
- Upgraded to `actions/setup-java@v5` (JDK 17 Temurin), `gradle/actions/setup-gradle@v4` caching, concurrency cancellation, `rar a -ep1 -m3` packaging, and automatic GitHub Release publishing.

### How to get the APK / RAR
1. Push changes to `main` (or open **Actions &#x2192; Build Terminal Pro APK &#x2192; Run workflow**).
2. Once the build finishes, open the **Releases** tab to download the **`.apk`** or **`.rar`** directly (both are also attached under **Workflow Artifacts**).
3. Install the `.apk` directly on Android 7.0+ (or extract the `.rar` with ZArchiver / RAR).

### Optional Signed Release APKs
Add these repository **Secrets** under *Settings &#x2192; Secrets and variables &#x2192; Actions*:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (alias: `upload`)

Then trigger a `release` run or push a version tag (e.g., `git tag v1.0.0 && git push --tags`) to sign the release APK and publish both the signed `.apk` and `.rar` automatically.

---

## Build Locally

```bash
# Clone the repository
git clone https://github.com/developerofjavaking-glitch/pro-Terminal.git
cd pro-Terminal

# Build debug APK (auto-builds C11/C++17 native engine when NDK + CMake are installed)
./gradlew :app:assembleDebug

# Force native C/C++ NDK build explicitly
./gradlew :app:assembleDebug -PenableNativeBuild=true

# Output path:
# app/build/outputs/apk/debug/app-debug.apk
```

---

## Permissions

Terminal Pro follows least-privilege guidelines and only asks for storage access when you run `termux-setup-storage`:

| Permission | Type | Purpose |
| --- | --- | --- |
| `INTERNET` | Install-time | Download official Termux bootstrap archives & user network commands (e.g., `ping`) |
| `ACCESS_NETWORK_STATE` | Install-time | Check connectivity before downloading |
| `VIBRATE` | Install-time | Optional subtle haptic feedback on Extra Keys |
| `READ_EXTERNAL_STORAGE` | Runtime (API &#x2264; 32) | Access shared folders when `termux-setup-storage` is run |
| `WRITE_EXTERNAL_STORAGE` | Runtime (API &#x2264; 29) | Write to shared folders on Android 7.0–10 |
| `MANAGE_EXTERNAL_STORAGE` | Special access (API 30+) | Optional full shared storage access for `termux-setup-storage` symlinks in `~/storage` |

---

## Credits

- **Creator**: `bdcreator · talha`
- **Package**: `ttkno.terminalrop.bdcreator.talha`
- **Bootstrap Archives**: [Termux (`termux/termux-packages`)](https://github.com/termux/termux-packages)
- **Typography**: [JetBrains Mono](https://www.jetbrains.com/lp/mono/) & [Inter](https://rsms.me/inter/)

<p align="center">
  <img src="docs/terminal-wave.svg" alt="Terminal Pro Footer Wave" width="100%" />
</p>
