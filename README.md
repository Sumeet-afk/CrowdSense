# CrowdSense

CrowdSense is a fully on-device Android application (Kotlin, Jetpack Compose Material 3, MVVM, Hilt, Coroutines/Flow, Room) that estimates **how many people** (not just devices) are nearby using passive BLE, Bluetooth Classic, and Wi-Fi scanning.

## Architecture

- **`data/`**:
  - `hash/AddressHasher`: hashes raw MAC/BSSID addresses with SHA-256 + a random per-session `SecureRandom` salt immediately at capture and discards the raw address.
  - `scanner/`: `BleScanner` (`SCAN_MODE_LOW_LATENCY`, no filters, periodic restarts, full `ScanRecord` parsing), `ClassicBluetoothScanner` (`startDiscovery()` loop via `BroadcastReceiver`), and `WifiScanner` (throttled `startScan()`, portable hotspot heuristics, and venue AP fingerprinting).
  - `local/`: Room (`HistorySnapshotEntity`, `VenueProfileEntity`) and DataStore (`PreferencesStorage`). Stores only aggregate counts, venue parameters, and non-address fingerprints.
  - `group/`: `GroupModeManager` (`NoOpGroupModeManager` and opt-in offline Google Nearby Connections `P2P_CLUSTER` `NearbyGroupModeManager`).
  - `repository/CrowdRepository`: singleton coordinating scanner lifecycles, 1-second pipeline ticks, 1-minute Room snapshots, calibration, and CSV export.
- **`domain/`** (pure Kotlin, zero Android dependencies):
  - `model/`: `RawSighting`, `DeviceClass`, `DeviceFingerprint`, `Track`, `PersonCluster`, `CrowdEstimate`, `CalibrationModels`, `ScanSettings`, `GroupModeModels`.
  - `pipeline/`:
    1. `DeviceClassifier` + table-driven `DeviceClassificationRules`
    2. `TrackLinker` (MAC-rotation handoff linking + strict simultaneity cannot-link + `LOW_IDENTITY`)
    3. `RssiFilter` (1D Kalman smoothing, outlier rejection, per-class TX offsets, window & range expiry)
    4. `PresenceFilter` (dwell filter, static detector, tracker/infrastructure & empty-room baseline exclusion)
    5. `PersonClusterer` (anchor selection, hard cannot-link, earbud pair merging, Hungarian assignment, ambiguity detection, slot-full promotion, informational group detection)
    6. `CrowdEstimator` (existence probability sum, variance + coverage uncertainty propagation to an 80% interval, density labels)
    7. `CalibrationManager` (least-squares coverage fitting + exponential online updates)
- **`service/`**: `CrowdScanService` (`foregroundServiceType="connectedDevice"`) with persistent notification and Stop action.
- **`ui/`**: Single-activity Jetpack Compose Material 3 app with 4 bottom tabs (`Live`, `Insights`, `History`, `Settings`).

## Important Limitations & Honest Disclaimers

1. **Estimates are approximate and probabilistic.** CrowdSense outputs an estimated count with an 80% confidence interval, never an exact headcount.
2. **People without discoverable radios are invisible.** Anyone without an active BLE, Classic Bluetooth, or portable hotspot device cannot be observed directly; total occupancy relies on a calibrated coverage fraction (default `0.60`).
3. **Android Wi-Fi scans see only access points, not Wi-Fi client devices.** Normal routers are classified as `INFRASTRUCTURE` and never counted as people; Wi-Fi contributes only weak portable-hotspot heuristics and a venue AP fingerprint.
4. **MAC randomization linking and multi-device clustering are heuristics that can err.** Rapidly rotating or sparse advertisements may under- or over-link, and dense crowds with similar RSSI produce ambiguous secondary attachments.
5. **Accuracy depends heavily on per-venue calibration.** Different spaces have different radio attenuation and device-carrying habits; use the **Empty Room Baseline** and **Calibration Wizard** in Settings for each venue.
6. **Ethical and legal use only.** CrowdSense has **no `INTERNET` permission**, no backend, no analytics, and never persists or logs raw hardware addresses. Do not use this app to identify, profile, or track individuals, and comply with all applicable local regulations on wireless-signal crowd analytics.

## Testing

Run the pure-Kotlin unit test suite covering all pipeline stages and all 14 required behavioral scenarios:

```bash
./gradlew :app:testDebugUnitTest
```
