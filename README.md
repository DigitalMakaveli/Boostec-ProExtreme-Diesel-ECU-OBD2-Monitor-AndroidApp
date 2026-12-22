# Boostec Monitor (prototype)

Native Android app for a **Bluetooth Classic / SPP** ELM327 adapter. Read-only standard OBD-II Mode 01 live data discovery and dashboard. No ECU tuning, code clearing, or writes.

## Build in cloud without administrator access
1. Create a free GitHub account, then create a new **private** repository (for example `boostec-monitor`).
2. In the repository, choose **Add file > Upload files**. Upload the **contents** of this ZIP, preserving the directory layout. GitHub's web uploader may not preserve folders reliably when uploading individually. The easiest reliable approach is to use GitHub's web editor at `github.dev` to drag the extracted project folder into the Explorer, commit and push, or use a browser-based Codespace. Alternatively upload files one by one via the GitHub website with their full paths.
3. Ensure default branch is `main`. Open **Actions > Build Android APK > Run workflow** (or push to main).
4. After a successful run, open the run and download the `BoostecMonitor-APK` artifact ZIP. Extract `app-debug.apk` on your phone and install it. Android may ask permission to install apps from the browser/file manager.
5. Pair your ELM327 in Android Bluetooth settings first. Open the app, grant Nearby Devices permission, choose the paired adapter and tap Connect and scan.

## Important compatibility notes
- Requires an ELM327 **Bluetooth Classic serial port profile** adapter. BLE-only adapters are not supported.
- The ECU and OBD socket must support standard OBD-II Mode 01 queries. A physical OBD socket does not prove compatibility. Boostec-specific parameters such as EGT, boost, AFR and custom ECU inputs require verified proprietary PID definitions and may not be discoverable.
- The supported-PID scan lists standard Mode 01 PIDs the ECU advertises; only PIDs implemented in the app's decoder are displayed. The dashboard selection is saved locally.
- Prototype has not been tested against the actual Boostec ProXtreme ECU or your adapter. Do not rely on it as a safety-critical instrument or operate controls while driving.
- The workflow builds a debug-signed APK for personal sideloading. For public distribution, use a persistent release signing key.
