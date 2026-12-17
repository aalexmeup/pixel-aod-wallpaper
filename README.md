# Pixel AOD Wallpaper

Show a live wallpaper on the Pixel's Always-on Display, made for the Xiaomi
HyperOS **super wallpapers** (Moon, Mars, Earth, Saturn, Snow Mountain,
Geometry) ported to AOSP. Includes a picker that switches the super wallpaper
and applies a matching Material You palette.

Tested on a Pixel 9 (tokay) with Android 17, KernelSU Next, meta-overlayfs and
LSPosed (Zygisk Next).

## How it works

Stock Pixel AOD hides any wallpaper in two places:

1. **Framework config.** `config_dozeSupportsAodWallpaper` is `false`. The
   overlay module (`overlay/`) is a static RRO that sets it to `true`.
2. **SystemUI.** While dozing, the black `LightRevealScrim` covers the screen
   and `NotificationShadeWindowControllerImpl.applyKeyguardFlags` drops
   `FLAG_SHOW_WALLPAPER` once that scrim is opaque. The LSPosed module
   (`module/`) hooks both: it keeps the wallpaper flag while dozing and skips
   drawing the scrim.

With both in place, the wallpaper gets `android.wallpaper.goingtosleep`, and the
Xiaomi super wallpapers switch into their own AOD state (`goToAodState`).

### Screen off

The black reveal scrim still draws normally at first, so whatever app or launcher
was on top is hidden right away. Once the keyguard has been showing for
`aodwp_reveal_ms` (600 ms by default), the scrim stops drawing. SystemUI then
replays the wallpaper's lock → AOD animation through the shade window, so the
animation is actually visible instead of playing behind the app.

### Launcher animations

A second hook in the Pixel launcher (`com.google.android.apps.nexuslauncher`)
sends the wallpaper commands from the launcher window while home is visible:

- **Back to home from an app:** snap to the AOD pose, then play the wake-up
  animation.
- **Unlock:** configurable. Off by default, so there's no zoom into the
  desktop pose.

The super wallpapers understand `action_aod`, `action_lock`, `action_desk`
(plus `action_force_*` variants that jump without animating), `action_msg_in`,
`action_open_recent`, `action_open_folder` and more.

## Install

1. Flash `aod-wallpaper-overlay.zip` in KernelSU or Magisk, then reboot.
2. Install `pixel-aod-wallpaper.apk`, enable it in LSPosed with the
   **System UI** and **Pixel Launcher** scopes, then reboot.
3. Optional, so the Quick Settings tile works without a root prompt:
   `adb shell pm grant local.aodwp android.permission.WRITE_SECURE_SETTINGS`
4. Open **AOD Wallpaper** from the launcher or the LSPosed module settings and
   grant root when asked.

The super wallpapers must run as **privileged system apps**, because Android
only grants `android.permission.AMBIENT_WALLPAPER` to those. Some module
installers also `pm install` the APK as a normal app, and that `/data/app` copy
then shadows the privileged one. Picking the wallpaper then fails with
`SecurityException: ... does not have android.permission.AMBIENT_WALLPAPER`.
Fix it with `adb shell pm uninstall <package>` and reboot. Check with
`dumpsys package <package> | grep codePath`, which should be under
`/system/priv-app`.

The super wallpapers themselves aren't included. The AppPorts ports are on
Telegram ([t.me/AppPorts](https://t.me/AppPorts)).

## App

- **Wallpaper on Always-on Display:** turns the hook on or off live, via
  `Settings.Global aodwp_enabled`.
- **Match Material You colors:** when you pick a wallpaper, also writes
  `theme_customization_overlay_packages` (Mars red, Earth blue, Saturn gold,
  Snow Mountain ice, Geometry purple, Moon monochrome).
- **Quick Settings tile "AOD wallpaper":** the same on/off switch, one tap
  from the notification shade.
- **Super wallpaper list:** every installed `com.miui.miwallpaper.*` style.
  Apps can't set a live wallpaper without `SET_WALLPAPER_COMPONENT`, so the
  app runs its bundled `RootTool` through `app_process` as uid 1000.
  Uid 0 fails `enforcePackageBelongsToUid`.

### Tuning (Settings.Global)

| Key | Default | Meaning |
| --- | --- | --- |
| `aodwp_enabled` | `1` | Wallpaper on AOD on or off (app switch and QS tile). |
| `aodwp_reveal_ms` | `600` | How long after the keyguard shows before the black scrim is dropped. |
| `aodwp_seq_sleep` | `0:action_force_lock,30:action_aod` | Sent once the AOD is uncovered. |
| `aodwp_seq_app` | `0:action_force_aod,30:android.wallpaper.wakingup` | Sent when returning home from an app. |
| `aodwp_seq_unlock` | `0:action_desk` (empty disables it) | Sent when home appears after unlocking. |
| `aodwp_fx_enabled` | `1` | Launcher animations on or off. |

Sequences are `delayMs:action` pairs separated by commas, with delays adding
up. Example: `adb shell settings put global aodwp_seq_unlock ""`. To try a
sequence live while home is visible:
`adb shell su -c 'am broadcast -a local.aodwp.WPCMD --es seq "0:action_force_aod,30:action_desk"'`.

## Crash before first unlock

The ported wallpaper services are `directBootAware`, so after a reboot they
start before the user unlocks and crash on credential-encrypted storage.
`tools/nodboot.py` flips every `directBootAware=true` to `false` in the binary
manifest and repacks the APK. Re-sign it afterwards:

```sh
python3 tools/nodboot.py in.apk unsigned.apk
zipalign -f -P 16 4 unsigned.apk aligned.apk
apksigner sign --ks your.jks --out fixed.apk aligned.apk
```

## Build

```sh
adb pull /system/framework/framework-res.apk
ANDROID_JAR=/path/to/android.jar BUILD_TOOLS=/path/to/build-tools \
FRAMEWORK_RES=framework-res.apk KEYSTORE=your.jks KS_PASS=... ./build.sh
```

You need a JDK 17+ (`javac`) and `zip`. `module/stubs/` holds compile-only
stubs of the legacy Xposed API. They aren't packaged.

## Caveats

- The black screen-off scrim is dropped about 0.6 s after the keyguard shows.
  If your lock timeout isn't "immediately", the keyguard doesn't show at
  screen-off, so the AOD stays black as on stock until it does.
- After a reboot, the ported wallpapers can't start until the first unlock
  (they aren't direct-boot aware), and Android may give the lock screen its own
  fallback image. Pick the wallpaper again to set it for both screens.
- OLED burn-in: the wallpaper is static on the AOD and Pixel's pixel-shift
  only moves the clock. Watch out if the AOD runs for many hours a day.
- The hooks target SystemUI method names from Android 17. A future SystemUI
  refactor can break them. The module logs `AODWP:` lines to the LSPosed log.

## Credits

- **Xiaomi:** the original HyperOS super wallpapers (Moon, Mars, Earth,
  Saturn, Snow Mountain, Geometry). All rights to the wallpapers belong to
  Xiaomi. This project doesn't include or redistribute them.
- **[AppPorts](https://t.me/AppPorts):** the ports of the super wallpapers to
  AOSP and Pixel, by [@linuxct](https://t.me/linuxct),
  [@romashkagene](https://t.me/romashkagene) and
  [@Frxncyyy](https://t.me/Frxncyyy). Without their work there'd be nothing to
  show on the AOD.
- [LSPosed](https://github.com/LSPosed/LSPosed) and
  [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next), which make
  the hooks and the overlay possible.

## License

[GPL-3.0](LICENSE). You can use, modify and share this project for free. If
you distribute a modified version, it has to stay open source under the same
license. The license covers this repository's code only, not the Xiaomi
wallpapers or the AppPorts ports.
