# Nimzz Camera for iOS

SwiftUI, iOS 16+, Core Image. A separate project from the Android app, with the same editor and workflow ideas.

## What it does

| Area | Content |
| :--- | :--- |
| Home | Photo library grid, button to open the system camera (`UIImagePickerController`), import with `PhotosPicker`, multi-select, cull |
| Editor | Filters, light, color (HSL, 3-way balance), curves, effects (halation, bloom, soft, light leak), local masks (linear, radial, brush, luminance), geometry, frame, watermark, looks |
| Workflow | Saved looks, batch export, half-frame and double exposure combine |
| Viewer | Photo and video (AVKit), share, edit |

The system camera is used on purpose: it keeps the full quality of the phone's own camera. The app edits what that camera saves.

## Build

The project file is generated, not committed.

```bash
brew install xcodegen
cd ios
xcodegen generate
open NimzzCamera.xcodeproj
```

On GitHub, run the **iOS Build** workflow (`.github/workflows/ios-build.yml`). It produces `NimzzCamera-unsigned-ipa` as an artifact.

## Signing

The IPA is **unsigned**. To install it, sign it yourself with Sideloadly, AltStore, or an Apple developer account. No certificate is stored in this repository.

## Status

These sources have not been compiled by their author. The first CI run can show Swift errors; send the log and they get fixed.

## Notes

Icons are Font Awesome Free (CC BY 4.0). Fonts are Fira Sans and JetBrains Mono (OFL 1.1). The film look is built from Core Image filters and 3D color cubes written for this project.
