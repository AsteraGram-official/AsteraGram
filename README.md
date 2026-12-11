<p align="center">
  <img src="TMessagesProj/src/main/res-appicons/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="AsteraGram">
</p>

<h1 align="center">AsteraGram</h1>

<p align="center">
  An independent Android client based on the
  <a href="https://github.com/DrKLO/Telegram">official Telegram sources</a>.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-orange.svg" alt="License"></a>
</p>

## Features

- Python plugins with their own settings and SDK.
- Material You themes, icon packs and alternative app icons.
- Additional interface and chat customization options.

## Editions

| Flavor | What is included | ABIs |
|--------|------------------|------|
| `full` | Python runtime, plugins and method hooking | `armeabi-v7a`, `arm64-v8a` |
| `lite` | Client without Python plugins and method hooking | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` |

The ABI dimension supports `armv7`, `arm64`, `x86`, `x64`, and `afat` (universal ARM). The `beta` flavor is an internal universal ARM build.

## Building

### Requirements

- JDK 17 and Android command-line tools (or compatible Android Studio).
- Android SDK 36 and NDK 29.0.14206865.
- Python 3.11 for the `full` flavor.

### Steps

1. Clone this repository and its submodules:
   ```bash
   git clone --recursive --shallow-submodules https://github.com/AsteraGram-official/AsteraGram.git
   ```
   If submodules were not cloned:
   ```bash
   git submodule update --init --recursive --depth=1
   ```
2. Create the ignored `API_KEYS` file in the repository root with your own Telegram API ID, API hash and required Maps key. Keep private credentials out of commits and build logs.
3. Configure release signing credentials and place the signing keystore at `TMessagesProj/config/asteragram-release.jks`.
4. Build a variant, for example:
   ```bash
   ./gradlew :TMessagesProj:assembleFullArm64Release
   ```

APK files are written to `TMessagesProj/build/outputs/apk/` and use the `AsteraGram-` filename prefix.

## Translations

Telegram-provided strings use the official Telegram translations. AsteraGram-specific translations are maintained with the project.

## Acknowledgements

- [Telegram for Android](https://github.com/DrKLO/Telegram)
- [Catogram](https://github.com/Catogram/Catogram)
- [Nekogram](https://gitlab.com/Nekogram/Nekogram)
- [OwlGram](https://github.com/OwlGramDev/OwlGram)

## License

[GNU General Public License v3.0 or later](LICENSE). See [ADDITIONAL_TERMS.md](ADDITIONAL_TERMS.md) for the applicable attribution and licensing requirements.
