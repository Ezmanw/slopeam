# Slopeam

On-device AI video clips with sound, made by small, new, pretrained models. Professional app, with easter eggs.

## Status

UI shell plus a placeholder engine that fakes progress. No real models yet.

## Build

Open in Android Studio (it will generate the Gradle wrapper), then run `app`.
Min SDK 29, target 35, Kotlin + Jetpack Compose.

## Layout

- `engine/` – `VideoEngine` interface; real engines wrap pretrained models (LiteRT / ONNX Runtime)
- `data/` – settings (Swearing is off by default) and easter egg lines
- `ui/` – Create, Gallery and Settings screens

## Easter eggs

- Rare joke status lines while generating
- Clips up to 30 s; long ones are built in 3 s chunks and degrade as they go
- Tap the title 7 times for Maximum Slop mode
- Swear lines only when Settings → Swearing is on
