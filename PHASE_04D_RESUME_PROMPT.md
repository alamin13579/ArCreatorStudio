# AR CREATOR STUDIO — PHASE 04D RESUME PROMPT

Copy and paste the block below into a new AI Studio conversation if the session is interrupted.

---

```text
Resume AR Creator Studio — Phase 04D (Professional Video Manual Controls & Live Telemetry).

Project Identity (LOCKED):
- App Name: AR Creator Studio
- Application ID / Namespace: com.alaminitbd.onecreatorsoft
- Firebase Project: onecreatorsoft (Spark / Free)
- Room Database: Version 6 (Migrations V1–V6 immutable)
- Previous Accepted Phase: Phase 04C (Video Hardware Capability Detection & Stabilization Foundation)

Current Checkpoint State:
1. Phase 04D Objective: Implement hardware-aware Video Pro manual controls (ISO, FPS-bounded Shutter Speed, Manual Focus, Camera2 AWB Presets, AE Lock, AF Lock), live throttled Camera2 CaptureResult telemetry, isolated CAM_VIDEO_PRO_* DataStore preferences, 5-language localization (bn, en, hi, ar, ur), and compact DSLR-style Video Pro UI inside Camera Studio Video Mode ONLY.
2. Already Implemented:
   - TASK_A complete: Read-only architecture audit and all 5 persistent checkpoint files in /.
   - TASK_B complete: VideoProModels.kt, VideoProCapabilityResolver.kt, VideoProTelemetry.kt, VideoProController.kt, SharedCameraVideoEngine.kt gated integration, and unit tests.
   - TASK_C complete:
     - PreferencesManager.kt: 7 isolated CAM_VIDEO_PRO_* DataStore keys, sanitizeVideoProSettings, parseVideoProSettingsFromPreferences, cameraVideoProSettingsFlow with IOException/corrupt recovery, update/reset helpers.
     - VideoProController.kt & SharedCameraVideoEngine.kt: pre-probe AUTO safety, release() reset, applyInitialVideoProPreferences preserving quick WB when AUTO.
     - CameraStudioManager.kt: exposed videoProCapabilities/videoProState/videoProTelemetry, applyPersistedVideoProDefaults, and 8 delegates.
     - CameraStudioState.kt & CameraStudioViewModel.kt: VideoProUiState projection, stale-load version guard, coalesced single-writer DataStore persistence, setters with mutual exclusion, bindVideoProRuntime, and didFallbackToAuto AUTO persistence.
     - CameraStudioScreen.kt: minimal startup defaults + runtime binding only (zero UI layout changes).
     - VideoProPreferencesAndViewModelUnitTest.kt (11 tests) + VideoProControllerUnitTest test #19.
   - TASK_D complete:
     - Strings.kt: Reused existing pro_*/wb_* keys and added 39 video_pro_* keys across all 5 languages (bn, en, hi, ar, ur).
     - ui/camera/VideoProTelemetryHud.kt: Built VideoAutoProModeTogglePill and VideoProLiveTelemetryHudStrip displaying strict CaptureResult confirmation status (Confirmed / Pending / Mismatch / Auto / Unknown), ISO, Shutter, Focus, AE/AF/AWB, and Stabilization pills.
     - ui/camera/VideoProControlsPanel.kt: Built CapCut-inspired dark VideoProControlsPanel (Header with lens/HW level/probe status/close, AUTO/PRO switcher, Reset to AUTO AlertDialog confirmation, probing/unsupported/AUTO-fallback/partial-fallback banners, horizontal LazyRow parameter tabs, mutual-exclusion disabled explanations, coalesced ISO & FPS-bounded Shutter sliders, Manual Focus slider + tap-to-focus honesty hint, Camera2 AWB preset row + Kelvin unavailability notice).
     - ui/screens/CameraStudioScreen.kt: Wired VideoAutoProModeTogglePill, VideoProLiveTelemetryHudStrip, collapsible VideoProControlsPanel, top fallback banner, manual AE EV slider lockout, manual focus/AF-L tap-to-focus hint guard, and quick WB sync in Video Mode only.
     - VideoProControlsUiAndLocalizationTest.kt: 9 Robolectric Compose UI, 5-language localization, Arabic/Urdu RTL, and Photo/Photo Pro/Room/Metadata regression tests.
3. Remaining Incomplete Tasks:
   - TASK_E / QA: Optional VideoCaptureMetadata v4 extension (if authorized), final Phase 04D wrap-up report, and physical-device Camera2 HAL testing.
4. Files Modified / Created in Phase 04D So Far:
   - Docs (/): PHASE_04D_MASTER_PLAN.md, PHASE_04D_PROGRESS.md, PHASE_04D_CHANGELOG.md, PHASE_04D_TEST_RESULTS.md, PHASE_04D_RESUME_PROMPT.md
   - Created: VideoProModels.kt, VideoProCapabilityResolver.kt, VideoProTelemetry.kt, VideoProController.kt, ui/camera/VideoProTelemetryHud.kt, ui/camera/VideoProControlsPanel.kt
   - Modified: SharedCameraVideoEngine.kt, PreferencesManager.kt, CameraStudioManager.kt, CameraStudioState.kt, CameraStudioViewModel.kt, Strings.kt, CameraStudioScreen.kt
   - Created Tests: VideoProCapabilityResolverUnitTest.kt, VideoProControllerUnitTest.kt, VideoProTelemetryUnitTest.kt, VideoProPreferencesAndViewModelUnitTest.kt, VideoProControlsUiAndLocalizationTest.kt
5. Tasks Not to Repeat: Do not redo Task A, Task B, Task C, or Task D unless extending them for Task E.
6. Latest Successful Build / Test Baseline:
   - compile_applet PASSED; gradle :app:assembleDebug PASSED (app/build/outputs/apk/debug/app-debug.apk = 40,339,320 bytes; +927,636 bytes vs Task C 39,411,684 bytes).
   - 19 test suites / 120 tests passed, 0 failed, 0 errors, 0 skipped (run Robolectric with JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7" in this container).
7. Exact Next Implementation Step: Await user authorization for Task E (optional VideoCaptureMetadata v4 / final Phase 04D QA wrap-up) after reviewing Task D.
8. Absolute Preservation Requirements:
   - Never modify Photo Mode (CameraPhotoEngine), Photo Pro (PhotoProCapabilityResolver, PhotoProControlsPanel, PhotoProModels), Teleprompter Studio (TeleprompterRecorderController), Room V6 schema/migrations, metadata.json, VideoMetadataBuilder v3 (unless explicitly authorized), or official branding/launcher assets.
   - Never fake manual sliders or manual Kelvin WB; report Kelvin WB unavailable in this recording pipeline.
   - Do not implement out-of-scope features (HDR video, 8K, 120/240fps, multi-lens switching, MediaCodec replacement).
```
