# EasyPad

**Turn your Android phone or tablet into a low-latency Bluetooth gamepad. No host drivers, no companion app.**

EasyPad registers as a standard Bluetooth Classic HID gamepad using Android's `BluetoothHidDevice` API (Android 9+ / API 28+). Pair it with a PC, laptop, Android phone/tablet, Android TV, or any other host that accepts a Bluetooth HID gamepad, and your touchscreen becomes the controller.

- **Package:** `io.github.pilarpaladin.easypad`
- **Min SDK:** 28 (Android 9) · **Target/Compile SDK:** 36
- **Stack:** Kotlin, Jetpack Compose (Material 3), single-module app, R8-minified release builds

---

## Table of Contents

- [Features](#features)
- [How It Works](#how-it-works)
- [Host Compatibility & Limitations](#host-compatibility--limitations)
- [Getting Started](#getting-started)
- [Using EasyPad](#using-easypad)
- [Layout Editor](#layout-editor)
- [Building From Source](#building-from-source)
- [Project Structure](#project-structure)
- [Testing](#testing)
- [Release Builds & Signing](#release-builds--signing)
- [Privacy & Permissions](#privacy--permissions)
- [Roadmap](#roadmap)
- [Contributing](#contributing)

---

## Features

### Controller
- Multi-touch controller surface with independent, sticky finger tracking (a finger that drifts off a control stays bound to it until lifted)
- **Fixed thumbsticks** and **dynamic (floating) thumbsticks** that spawn under your thumb, with a stationary anchor, a ~12% anti-drift deadzone and smooth rescaling
- **8-way cross D-pad** and an optional **4-button D-pad** (opposing directions cancel cleanly)
- **Digital triggers** and **progressive analog triggers** with edge-adaptive sliding and a live 3-digit value readout
- Grouped button clusters with **zero dead spots**: thumb-roll across the face buttons without lifting
- Full button set: A/B/X/Y (positional), L1/R1, L2/R2, L3/R3, Back, Start, Home/Guide, and Share
- **Gyro aiming** (optional): rate-based, zero-drift, rotation-aware, added onto the stick of your choice with adjustable sensitivity and invert
- **Local haptics**: on-device vibration on presses, D-pad changes, and menu confirmation, with strength presets (Light / Medium / Strong)

### Layouts
- Three built-in, read-only presets: **Xbox**, **PlayStation**, and **Nintendo**, each with its own geometry, labels, and vector logo/glyphs
- Create blank layouts or duplicate any layout into an editable copy
- Full on-device visual editor (see [Layout Editor](#layout-editor))
- Themes, custom colors, glyph styles, and whole-pad opacity
- JSON import/export for backup and sharing

### Connection & Reliability
- One-tap status pill with clear states: Initializing, Permission Required, Bluetooth Off, Unsupported, Not Advertising, Ready to Pair, Connecting, Connected, Error
- Actionable blockers: a single button resolves a missing permission or a disabled Bluetooth radio
- Automatic re-initialization when Bluetooth turns back on
- Bonded-host list for one-tap reconnect, plus a "make discoverable" shortcut
- Runs as a `connectedDevice` foreground service so the connection survives brief app switches
- **Safe teardown:** a neutral (all-released) report is sent on overlay open, focus loss, disconnect, quit, and swipe-from-Recents, so inputs never get stuck on the host
- Built-in latency telemetry visible in **Menu → About**

### Ergonomics
- Edge-to-edge immersive landscape display with keep-awake
- Back-gesture exclusion strips on the left and right edges so stick sweeps don't trigger Android's back gesture
- Top-edge Connection and Menu pills require a **~600 ms hold** during play to avoid accidental taps; a dimmed scrim swallows touches while a panel is open

---

## How It Works

EasyPad separates **what the pad is doing** from **how it is delivered**:

```
 Touch / Gyro ──▶ TouchRouter ──▶ GamepadState ──▶ GamepadTransport ──▶ Bluetooth HID host
   (input/)         (input/)        (model/)         (transport/)
```

- `GamepadState` is a transport-agnostic logical snapshot (sticks, triggers, hat, 16 buttons).
- `GamepadTransport` is a small interface; `BluetoothHidService` is the Bluetooth Classic implementation.

### HID report

EasyPad exposes a single **unnumbered 9-byte input report** (`reportId = 0`), deliberately without a Report ID item. Some Android hosts misalign numbered gamepad reports by one byte; an unnumbered descriptor avoids this.

| Byte(s) | Control | Usage | Range | Rest |
|---|---|---|---|---|
| 0–1 | Left stick X, Y | Generic Desktop `X`, `Y` | 0–255 | 128 |
| 2–3 | Right stick X, Y | Generic Desktop `Z`, `Rz` | 0–255 | 128 |
| 4–5 | Left / right trigger | Simulation `Brake`, `Accelerator` | 0–255 | 0 |
| 6 (low nibble) | D-pad hat | Hat Switch (Null State) | 0–7 | 8 (centered) |
| 6 (high nibble) | Padding | Constant | n/a | 0 |
| 7–8 | 16 buttons | Button 1–16 | 0/1 | 0 |

- SDP HID subclass is `0x08` (gamepad), not Android's unshifted `SUBCLASS2_GAMEPAD` constant.
- `onGetReport` is implemented (Windows requests an input report during enumeration).
- Button bits follow the Linux `hid-input` / Android gamepad ordering. Share uses the reserved Button 16 (bit 15).
- When a trigger reaches a threshold (≥ 32/255), its digital L2/R2 button bit is also asserted, so button-only hosts still respond.

### Low-latency pipeline

- `requestUnbufferedDispatch` on Android 11+ so touch events are not held until the next frame
- Transport-before-UI ordering: logical state is handed to the send queue **before** the screen is redrawn
- A dedicated `THREAD_PRIORITY_URGENT_DISPLAY` send thread, woken by a lock/condition signal (no polling timer, 0% CPU when idle)
- **125 Hz** pacing for continuous analog movement; a **~1 ms** bypass for button, D-pad, and trigger-threshold edges
- Byte-level de-duplication, plus a ~3 ms backoff (without losing the pending state) when `sendReport()` reports congestion
- Allocation-free touch routing and drawing on the hot path
- A fixed-size ring buffer records touch age, queue wait (digital vs analog), send duration, and dropped-report counts, with nearest-rank median / p95 / worst summaries logged every 10 s while connected

---

## Host Compatibility & Limitations

EasyPad uses **Bluetooth Classic HID**, not BLE HID-over-GATT (stock Android does not let apps register the BLE HID service).

| Host | Notes |
|---|---|
| Windows | Appears as a generic HID / DirectInput gamepad. Works with Steam Input, emulators, and raw-HID games. XInput-only titles need a translation layer. |
| Linux | Standard `hid-input` gamepad (`evtest`, `jstest`, Steam). |
| Android / Android TV | Recognized as a gamepad; D-pad and face buttons navigate the UI. |
| macOS | Generic HID gamepad. |

**Known limitations**

- Android does not let apps control the Bluetooth PnP/DeviceID record or Class of Device, so hosts that validate vendor/product IDs after pairing (for example, some game consoles) will reject the connection.
- Some OEM ROMs ship without the Bluetooth HID Device profile. EasyPad detects this and reports **Unsupported** instead of failing silently.
- Hosts cache a device's HID descriptor at pairing time. If you previously paired the phone as a non-HID device, remove the old pairing on the host and pair again while EasyPad is advertising.
- Gyro aiming requires a hardware gyroscope; haptics requires a vibrator. Both degrade gracefully when absent.
- There is no rumble/force-feedback return path from the host.

---

## Getting Started

### Requirements

- An Android phone or tablet running **Android 9 (API 28) or newer** with Bluetooth Classic and the HID Device profile
- A Bluetooth-capable host to pair with

### Install

1. Build the app (see [Building From Source](#building-from-source)) or install a signed release APK.
2. Install it on your device (`adb install -r app-debug.apk`).
3. Open EasyPad and grant the Bluetooth (and notification) permissions when prompted.

### Pair and Play

1. Open EasyPad. The status pill (top center) should read **Ready to Pair**.
2. **Press and hold** the status pill for about 600 ms to open the Connection panel.
3. Tap **Discoverable** so the phone is visible for a few minutes.
4. On the host, open Bluetooth settings and pair with the new device (named after your phone).
5. Once connected, the panel folds away and the pad is live.

To reconnect later, hold the status pill and tap a host under **Paired Hosts**.

---

## Using EasyPad

### Top-edge pills

| Pill | Purpose |
|---|---|
| **Status** (colored dot + label) | Connection state; hold to open the Connection panel |
| **☰ Menu** | Hold to open the main menu |

While a panel is open, a single tap on a pill or anywhere on the dimmed scrim closes it. Only one panel is open at a time, and Android Back steps out of sub-pages first.

### Menu

| Section | What it does |
|---|---|
| **Layout** | Switch presets, pick custom layouts, create / duplicate / edit / import layouts |
| **Motion** | Enable gyro aiming, choose the target stick, set sensitivity (0.5×–3×), invert vertical |
| **Haptics** | Master toggle, strength presets, optional analog rim/notch ticks, test pulse |
| **About** | Version, protocol summary, live latency telemetry, and the project link |
| **Quit** | Releases all inputs, disconnects, unregisters the HID service, removes the notification, and exits |

Opening any panel immediately releases every held input on the host.

---

## Layout Editor

Built-in presets are read-only. To customize, choose **Menu → Layout → Duplicate** (or **New Blank**), which opens the editor on an editable copy.

- **Move** a control by dragging; **pinch** to scale it
- **Eight exterior resize handles** per control. The opposite edge stays anchored, resizing stops at the screen edge, and a minimum touch size is always preserved
- **Square grid snap** (toggleable) derived from the screen layout unit so cells are square on any aspect ratio
- **Nudge arrows** (◀ ▲ ▼ ▶) move the selection by one grid cell (or a fifth of a cell with snapping off)
- **Add Control** / **Add Control Group**: pick an item and a live preview follows your finger until you release to place it
- Place groups as a single **cluster** (moves/resizes as one, no dead spots) or as loose buttons; **Ungroup** a cluster in place at any time
- Per-control toggles: **Digital / Analog** triggers, **Fixed / Dynamic** sticks (with adjustable dynamic throw radius)
- **Appearance:** logo/glyph style (Xbox / PlayStation / Nintendo / plain text), seven preset themes, a custom HSV color picker for resting, pressed, and border colors, and six opacity steps from 100% down to a 25% floor
- **Rename**, **Export JSON**, and **Delete** (with confirmation)
- Unplaced standard buttons are listed as information only; incomplete or minimalist layouts are allowed

Edits render instantly and are saved in the background. Imported files are validated; a corrupt layouts file is never overwritten.

---

## Building From Source

### Prerequisites

- **JDK 17 or newer** (the project targets Java 17 bytecode; newer JDKs work)
- **Android SDK** with Platform **36** and a matching Build-Tools release
- A `local.properties` file pointing at your SDK (Android Studio creates this automatically):

  ```properties
  sdk.dir=/path/to/Android/Sdk
  ```

### Toolchain

| Component | Version |
|---|---|
| Gradle (wrapper) | 8.11.1 |
| Android Gradle Plugin | 8.10.1 |
| Kotlin | 2.1.0 |
| Compose BOM | 2025.10.00 |
| kotlinx.serialization | 1.7.3 |
| DataStore (Preferences) | 1.1.1 |

### Commands

```bash
# Run unit tests and build a debug APK
./gradlew testDebugUnitTest assembleDebug

# Also build the minified release APK (R8 + resource shrinking)
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

On Windows use `gradlew.bat`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Project Structure

```
app/src/main/java/io/github/pilarpaladin/easypad/
├── model/       Pure Kotlin state & layout models (GamepadState, controls, presets, themes, settings)
├── input/       Touch routing, cluster/D-pad resolution, dynamic sticks, progressive triggers, gyro
├── transport/   GamepadTransport interface, HID descriptor/encoder, send thread,
│                latency telemetry, Bluetooth HID foreground service
├── haptics/     Local vibration engine
├── storage/     Layout repository (JSON) and DataStore-backed preferences
└── ui/          Activity, Compose chrome (pills, menus, panels), gamepad surface,
    └── editor/  Layout editor overlay, editor geometry, theme/color picker
```

The transport boundary is intentional: UI and input code depend only on `GamepadTransport` and `GamepadState`, so the delivery mechanism can change without touching the controller UI.

---

## Testing

Core logic is pure Kotlin and covered by fast JVM unit tests (no device or emulator needed):

```bash
./gradlew testDebugUnitTest
```

Coverage includes: HID descriptor integrity (no Report ID, exact 72-bit report, Null State hat, trigger usages, 16 buttons), report encoding for every button and hat direction, send-thread pacing/de-duplication/backoff, telemetry ring buffer, multi-touch routing and chords, cluster and D-pad resolution, dynamic sticks, progressive triggers, gyro mapping across all four display rotations, editor geometry (grid, drag, resize, ungroup, nudge), and layout JSON persistence including corrupt-file handling.

**Manual host testing** is recommended before relying on any release: pair with each target host and verify axes, triggers, hat, and every button; check that nothing sticks after opening a menu, pulling the notification shade, switching apps, locking the screen, or swiping the app away from Recents.

---

## Release Builds & Signing

Release builds enable R8 code shrinking and resource shrinking, with keep rules protecting serialized models and enums so saved layouts load correctly.

To sign a release build:

1. Copy `keystore.properties.sample` to `keystore.properties` (this file is git-ignored).
2. Fill in your keystore path, passwords, and key alias.
3. Run `./gradlew assembleRelease`.

Never commit keystores, `keystore.properties`, or `local.properties`.

---

## Privacy & Permissions

EasyPad has no accounts, no analytics, and no network access. Layouts and settings are stored only on your device.

| Permission | Why |
|---|---|
| `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_SCAN` (`neverForLocation`) | Register as an HID device, make the phone discoverable, and connect to hosts. Declared so location is not required. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (Android ≤ 11) | Legacy Bluetooth access on older Android versions |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Keep the connection alive while the app is in the background |
| `POST_NOTIFICATIONS` | Show the ongoing connection notification (Android 13+) |
| `VIBRATE` | Local touch haptics |

---

## Roadmap

EasyPad currently focuses on doing one thing well: a Bluetooth Classic HID gamepad. Ideas under consideration include per-host layout recall, additional glyph/icon packs, and portrait or large-screen layout variants.

---

## Contributing

Issues and pull requests are welcome. Please:

- Keep changes focused and include unit tests for logic changes
- Run `./gradlew testDebugUnitTest assembleDebug` before submitting
- Preserve the HID contract (unnumbered 9-byte report, `reportId = 0`, SDP subclass `0x08`, `onGetReport`) and the low-latency rules (no allocations on the touch/draw hot path, transport handoff before redraw)
- Never commit keystores, `keystore.properties`, `local.properties`, or build artifacts
