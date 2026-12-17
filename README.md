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

## Install

1. Flash `aod-wallpaper-overlay.zip` in KernelSU or Magisk, then reboot.
2. Install `pixel-aod-wallpaper.apk`, enable it in LSPosed with the
   **System UI** scope, then restart SystemUI (or reboot).
3. Open **AOD Wallpaper** from the launcher or the LSPosed module settings and
   grant root when asked.

The super wallpapers themselves aren't included. The AppPorts ports are on
Telegram ([t.me/AppPorts](https://t.me/AppPorts)).

## App

- **Wallpaper on Always-on Display:** turns the hook on or off live, via
  `Settings.Global aodwp_enabled`.
- **Match Material You colors:** when you pick a wallpaper, also writes
  `theme_customization_overlay_packages` (Mars red, Earth blue, Saturn gold,
  Snow Mountain ice, Geometry purple, Moon monochrome).
- **Super wallpaper list:** every installed `com.miui.miwallpaper.*` style.
  Apps can't set a live wallpaper without `SET_WALLPAPER_COMPONENT`, so the
  app runs its bundled `RootTool` through `app_process` as uid 1000.
  Uid 0 fails `enforcePackageBelongsToUid`.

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

- Pixel's screen-off "light reveal" animation is skipped while the hook is on.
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
