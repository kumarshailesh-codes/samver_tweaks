# Samver Tweaks

System companion, live telemetry, overlay manager, and OTA utility for HyperOS 4 (`gauguin`).

Created by **Samver (@samver08)**.

## Features
- **Live Telemetry**: CPU LITTLE (0-5), BIG (6-7), and Adreno GPU sparklines, CPU thermal readout, RAM/ZRAM meters, and battery stats.
- **Global Search**: search across tweaks, display options, overlays, power profiles, connectivity defaults, appearance presets, and updates.
- **Appearance & Backdrops**: theme presets (`Auto`, `Neutral`, `Stone`, `Matcha`, `Gothic`, `Y2K`), bundled dark OLED backdrops (`Anime Night`, `Crimson Hero`, `Guardians`), live wallpaper, custom image picker, blur/scrim/opacity controls, and font library.
- **OTA & Hotfix**: checks GitHub Releases on boot and startup, verifies SHA-256 and signing certificate, and applies updates through `samver_ctld`.
- **System Controls**: Default Dialer role, USB mode (`MTP+ADB` / `Tether` / `ADB` / `Charge`), Private DNS, GMS/FCM Doze whitelist, Refresh Rate, Bionic Glass / High-Tier Blur, SmoothCorner, MiShadow, Super Island, overlay manager, Bypass Charging, charge limits, thermal guard, QuietKill, iptables firewall, per-app dexopt, cache cleaner, log capture, and JSON config backup/restore.

## Build
```powershell
$env:ANDROID_SDK_ROOT = "C:\path\to\Android\Sdk"
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:SAMVER_KEYSTORE = "C:\path\to\samver.jks"
$env:SAMVER_KS_PASS = "<password>"
python build_samver_tweaks.py
```

### Daemon
```bash
aarch64-linux-gnu-gcc -static -O2 -Wall -Wextra -o samver_ctld daemon/samver_ctld.c
```

## Releases
Prebuilt signed APKs and `version.json` are published under GitHub Releases.
