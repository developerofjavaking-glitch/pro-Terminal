<p align="center">
  <img src="docs/banner.svg" alt="Terminal Pro Banner" width="100%" />
</p>

<p align="center">
  <img src="docs/logo.svg" alt="Terminal Pro Classic Logo" width="84" />
</p>

<p align="center">
  <strong>A classic, fast, Termux-inspired Android terminal emulator with an official Termux bootstrapper installer, multi-session POSIX shell engine, ANSI color rendering, and customizable CRT themes.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/App-Terminal%20Pro-39D353?style=for-the-badge&logo=gnubash&logoColor=white" alt="App Name" />
  <img src="https://img.shields.io/badge/Package-ttkno.terminalrop.bdcreator.talha-0D1117?style=for-the-badge&labelColor=161B22" alt="Package Name" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Min SDK" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose" />
  <img src="https://img.shields.io/github/actions/workflow/status/OWNER/REPO/build.yml?style=for-the-badge&label=APK%20Build&logo=githubactions&logoColor=white" alt="GitHub Actions Build" />
</p>

---

## Live Preview

<p align="center">
  <img src="docs/demo.gif" alt="Terminal Pro Animated Demo" width="760" />
</p>

> *Switch sessions, run real shell commands, install the official Termux bootstrapper directly from GitHub Releases, verify SHA-256 checksums, and hot-swap 6 classic terminal color schemes.*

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

### 1. Official Termux Bootstrapper Installer
- **Auto ABI detection**: Maps your device's `Build.SUPPORTED_ABIS` directly to the right official Termux archive (`aarch64`, `arm`, `x86_64`, or `i686`).
- **Live streaming download**: Uses `OkHttp` with redirect following, real-time MB progress, transfer speed, and live **SHA-256** digest computation.
- **Zip Slip-safe extraction**: Unpacks into a staging directory before atomically activating `files/usr` (`PREFIX`).
- **`SYMLINKS.txt` reconstruction**: Parses Termux's official `target←link` manifest and recreates POSIX symbolic links with `Os.symlink()`.
- **Permissions & profiles**: Marks `bin/`, `libexec/`, and `lib/apt/methods/` executable via `Os.chmod(0700)` and initializes `HOME/.bashrc` and `HOME/.termux/termux.properties`.
- **Offline ZIP import**: Import any locally downloaded `bootstrap-*.zip` using the zero-permission Android Storage Access Framework (SAF) picker.
- **Verification tools**: One-tap **Integrity Check**, **`SYMLINKS.txt` inspector**, verbose live installer log, and clean uninstall/reinstall controls.
- **Universal compatibility**: Automatically detects Android 10+ W^X SELinux restrictions — runs extracted Termux `bash`/`sh` natively where allowed, and seamlessly keeps `/system/bin/sh` active with `PREFIX`, `HOME`, `TMPDIR`, and `PATH` configured so Terminal Pro runs on **any** device without crashing.

### 2. Multi-Session Live Shell Engine
- Open, rename, switch, and close multiple independent terminal sessions from the top tab bar or slide-out drawer.
- Real `ProcessBuilder` execution supporting standard POSIX tools (`ls`, `cat`, `uname`, `grep`, `find`, `df`, `ping`, `getprop`, `mkdir`, `tar`, and more).
- Built-in Termux-aware helpers: `help`, `neofetch`, `sysinfo`, `termux-info`, `termux-setup-bootstrap`, `pkg`, `apt`, `cd`, `pwd`, `export`, `history`, `theme`, `clear`/`cls`, and `exit`.
- Live **Ctrl+C** (`SIGINT`) process interruption, **Tab completion** for built-ins & real filesystem paths, and **Up/Down** command history recall.

### 3. Classic Termux Extra Keys & Ergonomics
- Two-row Termux-style Extra Keys Bar above the soft keyboard: `ESC`, `TAB`, sticky `CTRL`, sticky `ALT`, `/`, `-`, `|`, `~`, `^C`, `CLS`, `$`, `_`, `>`, `&&`, `*`, `..`, `↑`, `↓`.
- **Pinch-to-zoom** font scaling (`10sp`–`22sp`), selectable cursor styles (**Block**, **Underline**, **Bar**), optional haptic feedback, line wrap toggle, and Keep Screen On mode.
- Full **ANSI SGR parser** supporting 16-color, 256-color, and 24-bit TrueColor (`\e[38;2;R;G;Bm`) plus bold, italic, underline, dim, and inverse text.

### 4. Quick Commands & Custom Snippets
- Ready-to-run categorized command library (*System*, *Termux*, *Files*, *Network*).
- Create, persist (via Jetpack DataStore), insert into prompt, run in one tap, or delete custom snippets.

### 5. 6 Authentic Terminal Color Schemes
| Theme | Style |
| --- | --- |
| **Phosphor Classic** | Termux emerald green `#39D353` on deep obsidian `#0A0E14` |
| **Dracula** | Electric violet, pink & cyan night palette |
| **Monokai Pro** | Warm charcoal with amber syntax highlights |
| **Amber CRT** | Vintage VT100 phosphor amber glow |
| **Nord Arctic** | Calm polar slate & frost blues |
| **Solarized Light** | Crisp daylight parchment contrast |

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
You can also override this URL anytime under **Settings → Bootstrap Mirror URL**.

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
│   ├── TermuxBootstrapManager.kt    # Official Termux ZIP download, SHA-256, SYMLINKS & SAF
│   └── TerminalEngine.kt            # Multi-session ProcessBuilder shell + built-ins + completion
└── ui/
    ├── TerminalViewModel.kt         # StateFlow coordinator
    ├── theme/                       # Color.kt (6 schemes), Type.kt (bundled TTFs), Theme.kt
    ├── components/                  # TerminalTopBar, ExtraKeysBar, TerminalDrawerContent
    └── screens/                     # Terminal, Bootstrap, Snippets, Settings, About
```

---

## Direct APK via GitHub Actions

This repository includes a ready-to-use workflow at [`.github/workflows/build.yml`](.github/workflows/build.yml) that compiles a **direct installable APK** automatically on every push, pull request, manual trigger, or version tag.

### How to get the APK
1. Push this repo to GitHub.
2. Open the **Actions** tab → select **Build Terminal Pro APK**.
3. Wait for the build to complete (or click **Run workflow** to choose `debug` or `release`).
4. Scroll to **Artifacts** and download **`Terminal-Pro-APK`**.
5. Unzip and install `Terminal-Pro-debug.apk` on your Android device.

### Optional Signed Release APKs
Add these repository **Secrets** under *Settings → Secrets and variables → Actions*:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (alias: `upload`)

Then push a version tag (e.g., `git tag v1.0.0 && git push --tags`) and GitHub Actions will automatically sign the release APK and publish a **GitHub Release** with the APK attached!

---

## Build Locally

```bash
# Clone the repository
git clone https://github.com/OWNER/REPO.git
cd REPO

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
  <sub>Made with Kotlin, Jetpack Compose, and classic phosphor green nostalgia.</sub>
</p>
