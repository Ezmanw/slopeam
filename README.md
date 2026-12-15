# Slopeam

On-device AI video clips with sound, made by small, new, pretrained models. Professional app, with easter eggs.

## Models

- Video: [Movetoy](https://huggingface.co/Kompaktion/Movetoy) – 51M params, MIT, 32×32 × 16 frames, upscaled
- Audio: [Stable Audio Open Small](https://huggingface.co/stabilityai/stable-audio-open-small) – 341M params, runs on Arm CPUs (Stability AI Community License: check terms before a paid release)

Presets: Big Slop (4 steps, 192×128), Draft, Standard, High.

## Status

UI shell plus a placeholder engine that fakes progress. No real models yet.

## Build

Open in Android Studio (it will generate the Gradle wrapper), then run `app`.
Min SDK 21 (Android 5.0), target 35. One universal APK for every device, Kotlin + Jetpack Compose.

## Layout

- `engine/` – `VideoEngine` interface; real engines wrap pretrained models (LiteRT / ONNX Runtime)
- `data/` – settings (Swearing is off by default) and easter egg lines
- `ui/` – Create, Gallery and Settings screens

## Easter eggs

- Rare joke status lines while generating
- Clips up to 30 s; long ones are built in 2 s chunks and degrade as they go
- Tap the title 7 times for Maximum Slop mode
- Swear lines only when Settings → Swearing is on

## CI

Every push to `main` builds a release APK (Actions → Build APK → artifacts). Pushing a `v*` tag also attaches it to a GitHub release.

Signing uses these repo secrets; without them the APK is signed with a throwaway debug key:

- `KEYSTORE_BASE64` – the .jks file, base64-encoded
- `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
