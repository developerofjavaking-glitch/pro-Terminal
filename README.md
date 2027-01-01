<p align="center">
  <img src="docs/banner.svg" alt="Terminal Pro Banner" width="100%" />
</p>

<p align="center">
  <img src="docs/logo.svg" alt="Terminal Pro Classic Logo" width="84" />
</p>

<p align="center">
  <strong>A classic, fast, Termux-inspired Android terminal emulator with a real-time official Termux bootstrapper installer, automatic prefix/shebang patcher, multi-session POSIX shell engine, ANSI TrueColor rendering, and 6 customizable CRT themes.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/App-Terminal%20Pro-39D353?style=for-the-badge&logo=gnubash&logoColor=white" alt="App Name" />
  <img src="https://img.shields.io/badge/Package-ttkno.terminalrop.bdcreator.talha-0D1117?style=for-the-badge&labelColor=161B22" alt="Package Name" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Min SDK" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose" />
  <img src="https://img.shields.io/github/actions/workflow/status/developerofjavaking-glitch/pro-Terminal/build.yml?style=for-the-badge&label=APK%20Build&logo=githubactions&logoColor=white" alt="GitHub Actions Build" />
</p>

---

## Live Preview

<p align="center">
  <img src="docs/demo.gif" alt="Terminal Pro Animated Demo" width="760" />
</p>

> *Switch sessions, run real shell commands, auto-install the official Termux bootstrapper directly from GitHub Releases, verify SHA-256 checksums, and hot-swap 6 classic terminal color schemes.*

---

## Core Capabilities

<p align="center">
  <img src="docs/features-grid.svg" alt="Terminal Pro Feature Grid" width="100%" />
</p>

---

## Real-Time Termux Bootstrapper Flow

<p align="center">
  <img src="docs/bootstrap-flow.gif" alt="Real-Time Termux Bootstrapper Animation" width="760" />
</p>

### How Terminal Pro makes Termux packages work properly under `ttkno.terminalrop.bdcreator.talha`
Official Termux bootstrap archives hardcode `/data/data/com.termux/files/usr` and `/data/data/com.termux/files/home` inside script shebangs (like `bin/pkg`), config files, and absolute symlinks—causing `bad interpreter: No such file or directory` on any custom package name. Terminal Pro solves this automatically during installation **and** on startup for existing installs:

1. **Auto ABI detection**: Maps `Build.SUPPORTED_ABIS` directly to `aarch64`, `arm`, `x86_64`, or `i686`.
2. **Real-time streaming download**: Uses `OkHttp` with live byte progress, smoothed transfer speed, ETA, and SHA-256 digest verification.
3. **Zip Slip-safe extraction & POSIX symlinks**: Unpacks into a staging directory, recreates `SYMLINKS.txt` links with `Os.symlink()`, and preserves executable bits via `Os.chmod()`.
4. **Automatic prefix & shebang rewriter**: Scans extracted non-ELF text scripts, config files, and symlinks (`Os.lstat`/`Os.readlink`) to rewrite `/data/data/com.termux/files/usr` → your app's `PREFIX` and `/data/data/com.termux/files/home` → your app's `HOME` while preserving exact file permissions.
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
| **Version** | `1.0` (Classic Edition) |
| **Creator** | `bdcreator · talha` |
| **Min Android** | Android 7.0 Nougat (API 24) |
| **UI Stack** | Kotlin + Jetpack Compose + Material Design 3 |
| **Fonts Bundled** | `JetBrains Mono` (terminal) & `Inter` (UI) |
| **Bootstrap Source** | Official [`termux/termux-packages`](https://github.com/termux/termux-packages/releases) GitHub Releases |

---

## Key Features

### Multi-Session Live Shell Engine
- Open, rename, switch, and close multiple independent terminal sessions from the top tab bar or slide-out drawer.
- Real `ProcessBuilder` execution supporting standard POSIX tools (`ls`, `cat`, `uname`, `grep`, `find`, `df`, `ping`, `getprop`, `mkdir`, `tar`, and more).
- Built-in Termux-aware helpers: `help`, `neofetch`, `sysinfo`, `termux-info`, `termux-setup-bootstrap`, `pkg`, `apt`, `cd`, `pwd`, `export`, `history`, `theme`, `clear`/`cls`, and `exit`.
- Live **Ctrl+C** (`SIGINT`) process interruption, **Tab completion** for built-ins & real filesystem paths, and **Up/Down** command history recall.

### Classic Termux Extra Keys & Ergonomics
- Two-row Termux-style Extra Keys Bar above the soft keyboard: `ESC`, `TAB`, sticky `CTRL`, sticky `ALT`, `/`, `-`, `|`, `~`, `^C`, `CLS`, `$`, `_`, `>`, `&&`, `*`, `..`, `↑`, `↓`.
- **Pinch-to-zoom** font scaling (`10sp`–`22sp`), selectable cursor styles (**Block**, **Underline**, **Bar**), optional haptic feedback, line wrap toggle, and Keep Screen On mode.
- Full **ANSI SGR parser** supporting 16-color, 256-color, and 24-bit TrueColor (`\e[38;2;R;G;Bm`) plus bold, italic, underline, dim, and inverse text.

### Quick Commands & Custom Snippets
- Ready-to-run categorized command library (*System*, *Termux*, *Files*, *Network*).
- Create, persist (via Jetpack DataStore), insert into prompt, run in one tap, or delete custom snippets.

---

## Supported Termux Bootstrapper Architectures

| Termux Arch | Android ABI | Archive Filename | Approx. Size |
| --- | --- | --- | --- |
| `aarch64` | `arm64-v8a` | `bootstrap-aarch64.zip` | ~26 MB |
| `arm` | `armeabi-v7a` | `bootstrap-arm.zip` | ~24 MB |
| `x86_64` | `x86_64` | `bootstrap-x86_64.zip` | ~27 MB |
| `i686` | `x86` | `bootstrap-i686.zip` | ~25 MB |

Default official mirror:
```text
https://github.com/termux/termux-packages/releases/latest/download/
```
You can override this URL anytime under **Settings → Bootstrap Mirror URL**.

---

## Architecture

<p align="center">
  <img src="docs/architecture.svg" alt="Terminal Pro Architecture Diagram" width="100%" />
</p>

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, drawer, BackHandler, SAF ZIP picker
├── model/TerminalModels.kt          # Immutable UI state, sessions, bootstrap phases, snippets
├── data/TerminalPreferences.kt      # DataStore Preferences & custom snippet persistence
├── core/
│   ├── AnsiParser.kt                # 16 / 256 / 24-bit ANSI SGR escape parser
│   ├── DeviceSpecs.kt               # Real ABI, kernel, RAM, storage, battery & SELinux check
│   ├── TermuxBootstrapManager.kt    # Streaming ZIP download, SHA-256, SYMLINKS & prefix patcher
│   └── TerminalEngine.kt            # Multi-session ProcessBuilder shell + built-ins + env setup
└── ui/
    ├── TerminalViewModel.kt         # StateFlow coordinator & auto-bootstrap/patch startup
    ├── theme/                       # Color.kt (6 schemes), Type.kt (bundled TTFs), Theme.kt
    ├── components/                  # TerminalTopBar, ExtraKeysBar, TerminalDrawerContent
    └── screens/                     # Terminal, Bootstrap, Snippets, Settings, About
```

---

## Direct APK via GitHub Actions

<p align="center">
  <img src="docs/github-actions-pipeline.svg" alt="GitHub Actions Direct APK Pipeline" width="100%" />
</p>

The workflow at [`.github/workflows/build.yml`](.github/workflows/build.yml) builds the **direct installable APK**, packages it into a **`.rar` archive**, and **automatically publishes both to GitHub Releases** with a release tag, title, SHA-256 checksums, and release notes on every push to `main`/`master`, manual run, or version tag (`v*`).

- Uses the runner's preinstalled Android SDK (`cmdline-tools/latest/bin/sdkmanager`) instead of the deprecated `android-actions/setup-android@v3` action (fixing the `Failed to find package 'tools'` error).
- Upgraded to `actions/setup-java@v5` (JDK 17 Temurin), `gradle/actions/setup-gradle@v4` caching, concurrency cancellation, and a clear build summary table.
- Automatically creates a release tag like `v1.0.<run_number>` (or uses your pushed `v*` tag / optional manual tag & title inputs), packs the APK into `Terminal-Pro-<tag>.rar`, and publishes both files to **Releases**.

### How to get the APK / RAR
1. Push changes to `main` (or open **Actions → Build Terminal Pro APK → Run workflow**).
2. Once the build finishes, open the **Releases** tab to download the **`.apk`** or **`.rar`** directly (both are also attached under **Workflow Artifacts**).
3. Install the `.apk` directly on Android 7.0+ (or extract the `.rar` with ZArchiver / RAR).

### Optional Signed Release APKs
Add these repository **Secrets** under *Settings → Secrets and variables → Actions*:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (alias: `upload`)

Then trigger a `release` run or push a version tag (e.g., `git tag v1.0.0 && git push --tags`) to sign the release APK and publish both the signed `.apk` and `.rar` automatically!

---

## Build Locally

```bash
# Clone the repository
git clone https://github.com/developerofjavaking-glitch/pro-Terminal.git
cd pro-Terminal

# Build debug APK
./gradlew :app:assembleDebug

# Output path:
# app/build/outputs/apk/debug/app-debug.apk
```

---

## Permissions

Terminal Pro requests **zero dangerous runtime permissions** and follows least-privilege guidelines:

| Permission | Type | Purpose |
| --- | --- | --- |
| `INTERNET` | Install-time | Download official Termux bootstrap archives & user network commands (e.g., `ping`) |
| `ACCESS_NETWORK_STATE` | Install-time | Check connectivity before downloading |
| `VIBRATE` | Install-time | Optional subtle haptic feedback on Extra Keys |

---

## Credits

- **Creator**: `bdcreator · talha`
- **Package**: `ttkno.terminalrop.bdcreator.talha`
- **Bootstrap Archives**: [Termux (`termux/termux-packages`)](https://github.com/termux/termux-packages)
- **Typography**: [JetBrains Mono](https://www.jetbrains.com/lp/mono/) & [Inter](https://rsms.me/inter/)

<p align="center">
  <img src="docs/terminal-wave.svg" alt="Terminal Pro Footer Wave" width="100%" />
</p>
