# BambuFlow for Android

**Watch, prepare and print on your Bambu Lab printer from your phone.**

Sign in with your Bambu Lab account (the one from Bambu Handy or MakerWorld) to see your printer, AMS and print history from anywhere. For opening, slicing and AI model generation, BambuFlow pairs with the BambuFlow bridge on your Mac, which runs Bambu Studio.

## What you get

- **Bambu Lab sign-in**: live status over Bambu Cloud, no Mac needed. Password, emailed code (Google/Apple sign-ups) and two-step verification; the token is Keystore-encrypted.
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

Download `bambuflow-x.y.z.apk` from [Releases](../../releases/latest). Needs Android 10+. Sign in with your Bambu Lab account for the printer and library; for opening, slicing and printing models, run the BambuFlow bridge on a Mac on the same Wi-Fi or Tailscale (found automatically, or type its address in Settings).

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
| `ui/AccountDialog.kt` | Bambu Lab sign-in |
| `ui/AppViewModel.kt` | App state, polling, jobs |
| `data/BambuCloud.kt` | Bambu Lab account API: sign-in, printers, print history, MakerWorld |
| `data/CloudMqtt.kt` | Live printer status and commands over Bambu Cloud MQTT |
| `data/SecureStore.kt` | Keystore-encrypted token storage |
| `data/BridgeClient.kt` | HTTP client for the Mac bridge |
| `data/BridgeDiscovery.kt` | Finds the bridge: saved, last-good and Tailscale addresses, then Bonjour (`_bambuflow._tcp`) |
| `data/Updater.kt` | Self-update from GitHub Releases |

## License

MIT
