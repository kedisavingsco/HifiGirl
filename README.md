<p align="center">
  <img src="docs/banner-1024x500.png" alt="CUE Splitter Banner" width="760" />
</p>

<h1 align="center">HifiGirl — CUE Splitter (Hi-Fi Archiver Edition)</h1>

<p align="center">
  <strong>Offline Android (ARM64) `.cue` + `.flac`/`.wav`/`.ape` Album Splitter • Built-in English &amp; Русский (EN/RU)</strong>
</p>

<p align="center">
  <a href="LICENSE"><img alt="GPL-2.0-or-later" src="https://img.shields.io/badge/License-GPL--2.0--or--later-B36D1C.svg" /></a>
  <img alt="Android 9+" src="https://img.shields.io/badge/Android-9.0%2B%20(API%2028--35)-2E8B57.svg" />
  <img alt="ARM64" src="https://img.shields.io/badge/ABI-arm64--v8a-1D6FB8.svg" />
  <img alt="Languages: EN / RU" src="https://img.shields.io/badge/UI-English%20%2F%20%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-6B5C4A.svg" />
</p>

---

## Install on Android (Sideload) / Установка на Android

1. Download **`CUE-Splitter-v1.0.0-arm64.apk`** from **Releases** (or `github-release-assets/` in this archive).
2. Tap the APK on your Android 9+ (`arm64-v8a`) phone and allow installation from unknown sources if prompted.
3. **SHA-256:** for ver1.0 `ce1ca4d9c12d8d629bd61d1db6b1a2ae4fb938e63818ca24dc0196768779706c`
4. SHA for new versions will be published on the releases page. Please check.

> **Samsung & Sideloading Note:**
> 1. **Samsung Auto Blocker:** Temporarily disable it under **Settings → Security and privacy → Auto Blocker** before installing (you can re-enable it immediately after) [1.1.1].
> 2. **Play Protect:** Because this APK is self-signed outside Google Play, tap **More details → Install anyway** if prompted [1.2.2].

*(Скачайте `CUE-Splitter-v1.0.0-arm64.apk` из раздела Releases, откройте на телефоне Android 9+ ARM64 и установите. Интерфейс автоматически включается на русском языке или переключается кнопкой **EN / RU** в верхнем правом углу.)*

---

## Features / Возможности

- **Exact 75fps CDDA Slicing:** Frame-accurate millisecond timestamps (`INDEX 01`) using bundled native `FFmpeg 7.1.1`.
- **Automatic UTF-8 & Windows-1251 (CP1251) Cyrillic Support:** Decodes Russian lossless `.cue` sheets without mojibake (*автоопределение кодировки UTF-8 и Windows-1251 для кириллических .cue*).
- **One-Tap Album Folder Auto-Detect:** Pick a folder and it automatically finds `.cue`, master audio image (`.flac` / `.wav` / `.ape` / `.wv`), and album artwork (`cover.jpg` / `folder.jpg`).
- **Audiophile Gain & Bit-Depth Controls:** Choose **0.0 dB** (bit-perfect split) or double-precision headroom attenuation (`-3.5 dB` default to prevent inter-sample clipping), plus **16-bit CDDA** or **24-bit FLAC** output.
- **Archiver Post-Processing (`metaflac 1.4.3`):** Strips ghost `CUESHEET` blocks, replaces bloated `PICTURE` blocks with clean cover art, scans Track + Album **ReplayGain 2.0**, and exports `ReplayGain_Log.txt`.
- **Dune Sandstone / Night Theme & Built-in EN/RU Switcher:** Instant light/dark and English/Russian toggles right in the top bar.
- **100% Offline & Pure SAF:** Zero internet permission, zero trackers, zero broad storage permissions.

---

## Build from Source

```bash
gradle --no-daemon testDebugUnitTest
gradle --no-daemon assembleDebug
```

## License
GNU General Public License v2.0 or later (`LICENSE`). See [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md).

## GitHub Pages Install Site
Enable **Settings → Pages → Source: `Deploy from a branch` → `/docs`** to publish the bilingual EN/RU install page (`docs/index.html`).

![Badge](https://hitscounter.dev/api/hit?url=https%3A%2F%2Fgithub.com%2Fkedisavingsco%2FHifiGirl&label=HifiGirl+Repo&icon=github&color=%23331904&message=&style=flat&tz=localtime)
