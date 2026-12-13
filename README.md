# EasyPad

**Turn your Android phone or tablet into a low-latency Bluetooth gamepad—no PC drivers, no companion app, no cables.**

EasyPad turns your touchscreen into a standard Bluetooth gamepad that pairs directly with Windows, Linux, macOS, Android, and Android TV.

<p align="center"> <img src="docs/screenshots/gamepad.jpg" alt="EasyPad Xbox controller layout" width="820" /> </p>

**[Download the latest APK from Releases](https://github.com/PilarPaladin/easypad/releases/latest)** · Requires **Android 9 (API 28)** or newer

---

## Quick Start

1. **Install** the latest `EasyPad` APK from [Releases](https://github.com/PilarPaladin/easypad/releases/latest) and grant the Bluetooth permission when asked.
2. **Hold** the **Status pill** at the top center (\~600 ms) to open the Connection panel.
3. Tap **Discoverable** so your phone becomes visible.
4. On your PC, tablet, or TV, open Bluetooth settings and pair with your phone.
5. Once connected, the panel closes and the controller is live.

Need platform-specific steps? Open **How to Connect** from either the Connection panel or the main **Menu**. To reconnect next time, hold the Status pill and tap your device under **Paired Hosts**.

---

## Compatibility

EasyPad works as a standard **Bluetooth Classic HID** gamepad (no companion server required).

| Host | What to expect |
| --- | --- |
| **Android / Android TV** | Plug-and-play. Works right away with games, emulators, and UI navigation. |
| **Windows** | Shows up as a standard DirectInput / generic HID gamepad. Works great with **Steam Input**, emulators, and raw-HID games. Bind controls once in Steam (*Settings → Controller*) or your emulator. To test inputs on Windows, press `Win + R` → type `joy.cpl` → **Properties** *(avoid online browser gamepad testers—they often misread generic HID controllers)*. XInput-only games require Steam Input or a wrapper. |
| **Linux** | Standard `hid-input` gamepad (`evtest`, `jstest`, Steam, emulators). |
| **macOS** | Recognized as a generic Bluetooth HID gamepad. |

**Good to know before pairing:**

* **No Nintendo Switch / console support:** Stock Android blocks apps from spoofing hardware vendor/product IDs, so consoles that verify official controller IDs will reject the connection.
* **Previously paired phone?** Hosts cache a device's Bluetooth profile when first paired. If your phone was already paired to your PC for file transfer or audio—or if Windows loops on pairing after sleep—remove ("Forget") the device on both sides and pair again while EasyPad is open and discoverable.
* **No rumble feedback:** EasyPad provides local touch haptics on your phone, not host-sent force feedback.
* **Unsupported ROMs:** A few Android ROMs remove the Bluetooth HID Device profile. EasyPad detects this and shows **Unsupported** instead of failing silently.

---

## Features

### Controls & Feel

* **Sticky multi-touch tracking:** Fingers stay locked to their control even if your thumb drifts outside the visual boundary.
* **Fixed or floating thumbsticks:** Choose anchored sticks or dynamic sticks that spawn wherever your thumb lands, with configurable response curves and inner/outer deadzones.
* **Flexible D-pad & triggers:** Switch between an 8-way cross or 4-button D-pad, and between instant Hair-Trigger or progressive Analog Slide triggers with live readouts.
* **Zero dead spots on face buttons:** Roll your thumb smoothly across A/B/X/Y without lifting.
* **Full gamepad button set:** A/B/X/Y, L1/R1, L2/R2, L3/R3, Back/View, Start/Menu, Home/Guide, and Share.
* **Built for actual play:** Edge-to-edge landscape mode with keep-awake, Android back-gesture edge exclusion on the sides, OLED Ghost Mode (opacity down to 15%), optional Accidental Exit Lock, and hold-to-open top pills (\~600 ms) so you never trigger a menu mid-match.

### Motion, Tuning & Haptics

* **Gyro Aiming:** Rate-based, zero-drift FPS aiming mapped to your chosen stick with adjustable sensitivity and axis inversion.
* **Tilt Steering:** Steering-wheel tilt control using Android's Game Rotation sensor.
* **Shake / Flick Action:** Trigger a mapped button pulse by flicking your phone.
* **Volume Keys & Haptics:** Map hardware Volume buttons to gamepad actions, and customize adaptive local haptics (Off / Crisp Click / Heavy Thud + analog rim ticks).

### Profiles & Visual Layout Editor

* **Built-in presets:** Ready-to-play **Default (Neutral)**, **Xbox**, **PS5**, and **Nintendo** layouts.
* **Visual Layout Editor:** Duplicate any preset or start blank—drag to move, pinch or use 8 resize handles, snap to a square grid, nudge by cell, group/ungroup clusters, add **Combo/Macro buttons**, **Hold-to-Turbo** buttons, or a **Touchpad / Swipe Gesture Zone**, and customize themes, colors, and glyphs.
* **Profiles & Starter Templates:** Save complete setups (layout + motion + tuning + haptics) as Profiles, clone from Starter Templates, and back up or share via validated JSON import/export.

### Reliable Connection

* **Foreground service:** Keeps your controller connected during brief app switches.
* **Zero stuck buttons:** Automatically flushes a neutral (all-released) state whenever you open a menu, lock your screen, switch apps, disconnect, or swipe the app away from Recents.

<p align="center"> <img src="docs/screenshots/features.jpg" alt="EasyPad Features screen" width="49%" /> <img src="docs/screenshots/profiles.jpg" alt="EasyPad Profiles screen" width="49%" /> </p>

---

## Using EasyPad

### Top-Edge Pills

| Pill | Action |
| --- | --- |
| **Status** (dot + label) | Hold (\~600 ms) to open the **Connection** panel (Discoverable, Paired Hosts, How to Connect). |
| **☰ Menu** | Hold (\~600 ms) to open the **Menu**. |

Opening any panel immediately releases all held inputs on the host. Tap the pill again or tap the dimmed background to close.

### Main Menu

| Section | What's inside |
| --- | --- |
| **Profiles** | Switch saved profiles, save your current setup, load Starter Templates, or import/export JSON backups. |
| **Layout** | Switch built-in presets, create/duplicate layouts, open the Layout Editor, or import layouts. |
| **Features** | Tune **Motion** (Gyro, Tilt, Shake), **Buttons & Keys**, **Sticks & Triggers**, and **Display & Haptics**. |
| **How to Connect** | Step-by-step pairing and setup guide for Android & PC hosts. |
| **About** | App version, HID protocol summary, and live latency telemetry. |
| **Quit** | Releases all inputs, disconnects, tears down the Bluetooth HID service, and exits cleanly. |

---

## Privacy

EasyPad has **no accounts, no analytics, no ads, and no internet permission**. All profiles, custom layouts, and settings stay strictly on your device.

---

## For Developers

* **Package:** `io.github.pilarpaladin.easypad`
* **Min SDK:** 28 (Android 9) · **Target/Compile SDK:** 36
* **Stack:** Kotlin, Jetpack Compose (Material 3), single-module app, R8-minified release builds

<details> <summary><strong>Architecture, HID Descriptor & Low-Latency Pipeline</strong></summary>

### Architecture

EasyPad separates **what the pad is doing** from **how it is delivered**:

```text
 Touch / Sensors ──▶ TouchRouter ──▶ GamepadState ──▶ GamepadTransport ──▶ Bluetooth HID host
     (input/)          (input/)        (model/)         (transport/)
```

* `GamepadState` is a transport-agnostic logical snapshot (sticks, triggers, hat, 16 buttons).
* `GamepadTransport` is a minimal interface implemented by `BluetoothHidService`.

### HID Report Format

EasyPad exposes a single **unnumbered 9-byte input report** (`reportId = 0`), deliberately omitting a Report ID item because some Android hosts misalign numbered gamepad reports by one byte.

| Byte(s) | Control | Usage | Range | Rest |
| --- | --- | --- | --- | --- |
| 0–1 | Left stick X, Y | Generic Desktop `X`, `Y` | 0–255 | 128 |
| 2–3 | Right stick X, Y | Generic Desktop `Z`, `Rz` | 0–255 | 128 |
| 4–5 | Left / right trigger | Simulation `Brake`, `Accelerator` | 0–255 | 0 |
| 6 (low nibble) | D-pad hat | Hat Switch (Null State) | 0–7 | 8 (centered) |
| 6 (high nibble) | Padding | Constant | n/a | 0 |
| 7–8 | 16 buttons | Button 1–16 | 0/1 | 0 |

* SDP HID subclass is `0x08` (gamepad), avoiding Android's unshifted `SUBCLASS2_GAMEPAD` constant.
* `onGetReport` is implemented (required by Windows during enumeration).
* Button bits follow Linux `hid-input` / Android gamepad ordering; Share maps to Button 16 (bit 15).
* Trigger values ≥ 32/255 also assert digital L2/R2 bits so button-only hosts still respond.

### Low-Latency Pipeline

* `requestUnbufferedDispatch` on Android 11+ so touch events aren't delayed until the next frame.
* Transport-before-UI ordering: logical state is queued for Bluetooth send **before** Compose redraws.
* Dedicated `THREAD_PRIORITY_URGENT_DISPLAY` send thread driven by a lock/condition signal (0% CPU when idle).
* **125 Hz** pacing for continuous analog movement, with a **\~1 ms** bypass for digital button, D-pad, and trigger-threshold edges.
* Byte-level deduplication and \~3 ms uninterruptible backoff on `sendReport() == false` without dropping pending state.
* Allocation-free touch routing and drawing on the hot path, plus a fixed-size telemetry ring buffer (median / p95 / worst logged every 10 s while connected).

</details>

<details> <summary><strong>Building From Source, Testing & Release Signing</strong></summary>

### Prerequisites & Toolchain

* **JDK 17+** and **Android SDK Platform 36** (configure `sdk.dir` in `local.properties`)
* Gradle 8.11.1 · AGP 8.10.1 · Kotlin 2.1.0 · Compose BOM 2025.10.00 · `kotlinx.serialization` 1.7.3 · DataStore 1.1.1

### Commands

```bash
# Run JVM unit tests and build debug APK
./gradlew testDebugUnitTest assembleDebug

# Full release verification (unit tests + release lint + R8-minified APK)
./gradlew testDebugUnitTest lintRelease assembleRelease
```

*(Use `gradlew.bat` on Windows.)*

### Project Structure

```text
app/src/main/java/io/github/pilarpaladin/easypad/
├── model/       Pure Kotlin state, layouts, presets, profiles, themes, settings
├── input/       Touch routing, cluster/D-pad resolution, dynamic sticks, triggers, motion sensors
├── transport/   GamepadTransport, HID descriptor/encoder, send thread, telemetry, BluetoothHidService
├── haptics/     Local vibration engine
├── storage/     JSON layout/profile persistence and DataStore preferences
└── ui/          MainActivity, Compose overlays/menus, gamepad surface, How to Connect
    └── editor/  Visual layout editor, geometry, theme & HSV color picker
```

### Release Signing

Release builds enable R8 code and resource shrinking with keep rules for serialized models and enums. To sign locally, create a git-ignored `keystore.properties` in the project root (or set `EASYPAD_KEYSTORE_FILE`, `EASYPAD_KEYSTORE_PASSWORD`, `EASYPAD_KEY_ALIAS`, `EASYPAD_KEY_PASSWORD`):

```properties
storeFile=easypad-release.jks
storePassword=your-store-password
keyAlias=easypad
keyPassword=your-key-password
```

Never commit keystores, `keystore.properties`, or `local.properties`.

</details>

<details> <summary><strong>Permissions Breakdown</strong></summary>

| Permission | Purpose |
| --- | --- |
| `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` | Register the HID profile, make the device discoverable, and connect to hosts (Android 12+). |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Legacy Bluetooth access on Android 9–11. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Keep the HID connection alive during brief app switches. |
| `POST_NOTIFICATIONS` | Display the ongoing active-controller notification (Android 13+). |
| `VIBRATE` | Local on-device touch haptics. |

</details>

---

## Contributing

Issues and pull requests are welcome. Please keep changes focused, include JVM unit tests for logic changes, run `./gradlew testDebugUnitTest lintDebug assembleDebug` before opening a PR, and preserve the unnumbered 9-byte HID contract (`reportId = 0`, SDP subclass `0x08`, `onGetReport`) and allocation-free hot path.