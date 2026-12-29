# BambuFlow for Android

**Watch, prepare and print on your Bambu Lab printer from your phone.**

BambuFlow pairs with the BambuFlow bridge on your Mac. The Mac does the heavy work (slicing with Bambu Studio, color handling, AI model generation); the phone shows your printer and sends jobs.

## What you get

- **Printer at a glance**: job progress, layers, time left, nozzle and bed temperatures, chamber camera and light, pause and resume.
- **Your real AMS colors**: every tray's synced color, material and remaining filament.
- **Models from anywhere**: paste a MakerWorld link, reopen a recent print, or import a `.3mf` / `.stl` from Files. Colored 3MFs with more than four colors are split into plates of four.
- **3D preview in true colors**: drag to turn, pinch to zoom, one plate at a time.
- **Slice and print**: sliced on the Mac with your loaded spools, sent through Bambu Cloud after you confirm.
- **Photo to 3D**: Apple's FLiTo (or Hunyuan3D 2.1) on free GPUs turns a photo into a printable model.
- **Built for foldables and tablets**: bottom bar folded, navigation rail and side-by-side panes unfolded, no reload on fold/unfold.
- **Updates itself** from GitHub Releases, with checksum verification.
- System, Light and Dark themes.

## Install

Download `bambuflow-x.y.z.apk` from [Releases](../../releases/latest). Needs Android 10+ and the BambuFlow bridge running on a Mac on the same Wi-Fi (or reachable over Tailscale; type its address in Settings).

## Build

```sh
./gradlew assembleDebug                # debug
./gradlew assembleRelease              # signed, if keystore.properties exists
```

## How it works

| File | Job |
| --- | --- |
| `Navigation.kt` | Tabs, adaptive navigation, two-pane layouts, settings, update banner |
| `ui/PrinterScreen.kt` | Status, camera, temperatures, AMS |
| `ui/ModelsScreen.kt` | MakerWorld lookup, Files import, recent prints |
| `ui/ModelScreen.kt` | 3D preview (SceneView/Filament), slice and print |
| `ui/CreateScreen.kt` | Photo to 3D |
| `ui/AppViewModel.kt` | App state, polling, jobs |
| `data/BridgeClient.kt` | HTTP client for the Mac bridge |
| `data/BridgeDiscovery.kt` | Finds the bridge over Bonjour (`_bambuflow._tcp`) |
| `data/Updater.kt` | Self-update from GitHub Releases |

## License

MIT
