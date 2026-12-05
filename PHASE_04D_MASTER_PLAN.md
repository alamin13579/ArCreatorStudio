# AR CREATOR STUDIO — PHASE 04D MASTER PLAN
## Professional Video Manual Controls & Live Telemetry

- **Project:** AR Creator Studio
- **Application ID / Namespace:** `com.alaminitbd.onecreatorsoft`
- **Firebase Project:** `onecreatorsoft` (Spark / Free)
- **Room Database Version:** Version 6 (Migrations V1–V6 immutable; zero schema changes)
- **Previous Accepted Phase:** Phase 04C — Video Hardware Capability Detection & Stabilization Foundation
- **Development Mode:** Preserve-First Production Implementation
- **Verified Toolchain / Dependencies (`gradle/libs.versions.toml`):**
  - CameraX: `1.5.0` (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`, `camera-video`)
  - Media3: `1.11.1`
  - Room: `2.7.0`
  - Kotlin: `2.2.10` (Gradle `9.3.1`, AGP `9.1.1`)
  - `compileSdk`: `36.1`, `targetSdk`: `36`, `minSdk`: `24`

---

## 1. Strict Preservation & Scope Boundaries

### Preserved Without Modification or Regression
- **App Identity & Branding:** Official logo, launcher icons, `metadata.json`, `strings.xml` app name.
- **Database & Auth:** Room V6 schema & migrations `MIGRATION_1_2`..`MIGRATION_1_6`, `AuthGateManager` guards.
- **Photo Mode & Photo Pro (`CameraPhotoEngine`, `PhotoProCapabilityResolver`, `PhotoProControlsPanel`, `PhotoModeControls`, `PhotoCaptureReviewDialog`):** Untouched, completely independent of Video Pro; `CAM_PHOTO_*` and `CAM_PHOTO_PRO_*` keys untouched.
- **Teleprompter Studio (`TeleprompterRecorderController`, `SmartTeleprompterComponent`, `TeleprompterStudioViewModel`):** Uses `SharedCameraVideoEngine(..., enableContinuousMonitors = false)`. All Phase 04D manual controls and telemetry remain gated behind `enableContinuousMonitors == true` (Camera Studio only).
- **Phase 04B & 04C Foundations:** IO-based finalization, `VideoStorageMonitor`, `VideoThermalMonitor`, `VideoAudioMeter`, mute, front mirror, gallery export, `VideoMetadataBuilder` v3 compatibility, `VideoHardwareCapabilityResolver`, `VideoStabilizationModels`, `VideoDynamicRangeModels`, `VideoCaptureCompatibilityResolver`, `VideoHardwareCapabilitySheet`, async off-main capability probing & per-lens cache.

### Strictly Out of Scope for Phase 04D
- HDR video recording (SDR remains active)
- 8K recording, 120/240 FPS, slow-motion
- Multi-lens physical camera switching
- Green screen, AI background removal, panorama/360
- News Broadcast Studio, live streaming
- MediaCodec / custom muxer recorder replacement
- Major UI redesign

---

## 2. Task A Architecture & Compatibility Decisions
1. **Shared Capture Session Control (`Camera2CameraControl`):** Preview and VideoCapture share one `CameraCaptureSession` inside `SharedCameraVideoEngine`. Live changes use a single unified `VideoProCaptureRequest` applied via `Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(...)` without rebinding or interrupting active recordings (and without conflicting per-UseCase `Camera2Interop.Extender` keys).
2. **Continuous Video AF:** Default AF in Video Mode uses `CONTROL_AF_MODE_CONTINUOUS_VIDEO` (fallback to `CONTINUOUS_PICTURE` -> `AUTO` from `availableAfModes`), distinct from Photo Mode's `CONTINUOUS_PICTURE`.
3. **Manual ISO & Shutter Constraints:** Requires `REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR`, `CONTROL_AE_MODE_OFF`, valid `SENSOR_INFO_SENSITIVITY_RANGE`, and valid `SENSOR_INFO_EXPOSURE_TIME_RANGE`. Shutter durations slower than active FPS frame interval (`1_000_000_000L / activeFps`) are excluded/clamped to avoid silently slowing recording FPS.
4. **Manual Focus:** Requires `LENS_INFO_MINIMUM_FOCUS_DISTANCE > 0f` and `CONTROL_AF_MODE_OFF`. Tap-to-focus skips `FLAG_AF` when manual focus is active.
5. **White Balance:** Preset AWB modes verified against `CONTROL_AWB_AVAILABLE_MODES`. Manual Kelvin white balance is honestly marked unavailable (`"Manual Kelvin white balance is unavailable in this recording pipeline."`).
6. **AE/AF Lock:** Mutually exclusive with Manual Exposure (AE Lock) and Manual Focus (AF Lock), verified against `CONTROL_AE_LOCK_AVAILABLE` and `CONTROL_AF_AVAILABLE_MODES`, confirmed strictly via `CaptureResult`.
7. **Live Telemetry:** Observed inside existing `SharedCameraVideoEngine` `SessionCaptureCallback` (gated by `enableContinuousMonitors == true`, zero `ImageAnalysis`, zero duplicate camera sessions), throttled (~140ms) to avoid unnecessary recomposition.

---

## 3. Incremental Task Breakdown

- **Task A (COMPLETE — Read-Only Audit & Checkpoint Docs):** Complete architecture audit, verify APIs, establish the 5 progress documents.
- **Task B (COMPLETE — Video Pro Models, Capabilities, Controller & Engine Integration):**
  - Created `camera/VideoProModels.kt`, `camera/VideoProCapabilityResolver.kt`, `camera/VideoProTelemetry.kt`, `camera/VideoProController.kt`.
  - Integrated Video Pro into `SharedCameraVideoEngine.kt` strictly behind `enableContinuousMonitors == true` (Teleprompter isolated).
- **Task C (COMPLETE — PreferencesManager, CameraStudioManager, CameraStudioState, CameraStudioViewModel & Startup/Runtime Wiring):**
  - Added isolated `CAM_VIDEO_PRO_*` DataStore keys and sanitization/recovery helpers in `PreferencesManager.kt`.
  - Exposed `videoProCapabilities`, `videoProState`, `videoProTelemetry`, startup `applyPersistedVideoProDefaults`, and Video Pro action delegates in `CameraStudioManager.kt`.
  - Added `VideoProSettings` + immutable `VideoProUiState` in `CameraStudioState.kt`.
  - Integrated stale-load-guarded persistence, coalesced DataStore writes, convenience setters, runtime control/telemetry collection, and failure AUTO fallback persistence in `CameraStudioViewModel.kt`, with minimal startup/runtime wiring in `CameraStudioScreen.kt` (no UI layout changes).
  - Kept `VideoMetadataBuilder` at `CURRENT_SCHEMA_VERSION = 3` unchanged in Task C (v4 deferred until explicitly authorized).
- **Task D (COMPLETE — 5-Language Localization & Compact DSLR-Style Video Pro UI):**
  - Added 39 `video_pro_*` keys across `bn`, `en`, `hi`, `ar`, `ur` in `Strings.kt` while reusing existing `pro_*` and `wb_*` keys.
  - Built `ui/camera/VideoProTelemetryHud.kt` (`VideoAutoProModeTogglePill`, `VideoProLiveTelemetryHudStrip`) and `ui/camera/VideoProControlsPanel.kt` (`VideoProControlsPanel` with Header, AUTO/PRO selector, Exposure ISO/Shutter drawers with FPS ceiling notice, Focus drawer with min focus distance + tap hint, WB presets + Kelvin unavailability note, AE/AF lock mutual-exclusion explanations, probing/fallback notices, and Reset to AUTO confirmation dialog).
  - Integrated into `CameraStudioScreen.kt` Video Mode only (Photo Mode, Photo Pro, and Teleprompter untouched) and verified with `VideoProControlsUiAndLocalizationTest` + full regression.
- **Task E / QA (PENDING AUTHORIZATION — Metadata v4 Option & Physical Device HAL Check):**
  - Optional metadata v4 extension if authorized, and physical-device Camera2 HAL validation.
