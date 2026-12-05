# AR Creator Studio — P0 Final Transfer Manifest

**Package File:** `P0_FINAL_TRANSFER_PACKAGE.zip`  
**Package Size:** `263,215 bytes` (`24` entries)  
**Package SHA-256:** `e927866224e20faf61393f5c25821a218493146492ee52d471da90d71985d586`  
**Covered Tasks:** `P0-ACCOUNT-FLOW` & `P0-INTEGRATION-SECURITY-REVIEW`  
**Target Repository / Branch:** `alamin13579/ArCreatorStudio` — `fix/p0-billing-trial-entitlement`  

> [!IMPORTANT]
> - Nothing in this package has been committed, synced, or uploaded to GitHub.
> - `firestore.rules` and `database.rules.json` are included with local security fixes only and have **not** been deployed to Firebase.
> - No production source files were modified while creating this package.

---

## 1. Exclusions Confirmed

The following files and directories are **strictly excluded** from `P0_FINAL_TRANSFER_PACKAGE.zip`:
- `app/src/main/java/com/alaminitbd/onecreatorsoft/services/Services.kt` (untouched; remote branch `fix/p0-billing-trial-entitlement` version preserved)
- `.github/workflows/android-ci.yml` (not in local workspace; remote CI workflow preserved)
- `google-services.json` and `app/google-services.json`
- Secrets / environment files (`.env`, `.env.example`, `local.properties`, `debug.keystore`, `debug.keystore.base64`)
- Build/workspace directories (`.gradle/`, `build/`, `.aistudio/`, `.build-outputs/`)

---

## 2. Manifest of All 24 Approved Transfer Files

### A. New Files (4)

| # | Relative Path (Workspace & ZIP Archive) | Status | Size (Bytes) | Lines | Full SHA-256 Checksum |
|---:|---|---|---:|---:|---|
| 1 | `app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AccountFlowModels.kt` | New | 7,721 | 181 | `e5ae56e310f98c46e439035621f5ab65bb288c1b72514b1967080bb7226747ac` |
| 2 | `app/src/test/java/com/alaminitbd/onecreatorsoft/AccountFlowP0Test.kt` | New | 18,764 | 412 | `3f1fc9f2b8ae7a50bc7d4fba42dd3711dd70dff23c9fdb6d0e8ad176033d9132` |
| 3 | `P0_ACCOUNT_FLOW_REPORT.md` | New | 3,357 | 18 | `02f734990e989d484e68731c798481f9f4260b5c152923df31466821066b25b0` |
| 4 | `AR_TASK_COMPLETION_REPORT.md` | New | 17,592 | 145 | `85fb295f21c229c3152ab73db6a5649248ece199161691ed71c48b776c7ebb3e` |

### B. Modified Files (20)

| # | Relative Path (Workspace & ZIP Archive) | Status | Size (Bytes) | Lines | Full SHA-256 Checksum |
|---:|---|---|---:|---:|---|
| 5 | `firestore.rules` | Modified | 4,016 | 106 | `b7e10444e85c93813681224170a30e4693998c63c62df6110dffc959647bd5b0` |
| 6 | `database.rules.json` | Modified | 230 | 10 | `38abcddd9640034720a8e244a0697cdea853765429a7d7076d242fd704f7f096` |
| 7 | `app/src/main/java/com/alaminitbd/onecreatorsoft/data/FirebaseRepository.kt` | Modified | 30,390 | 709 | `7d608c5454ea8b155934ed0992acb8d8ec508ab059ac15fd82f478b7ee79f270` |
| 8 | `app/src/main/java/com/alaminitbd/onecreatorsoft/MainActivity.kt` | Modified | 105,286 | 1,881 | `1f528e2afd33ad5cb691be8db140bb5d9de31fa8e22974348b153c2af40d651d` |
| 9 | `app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AuthGateManager.kt` | Modified | 14,684 | 412 | `cdb8a061d9c4eb17b7b2d9b9a1aa392b79ec860b0ade6c888ca674a3bca7797b` |
| 10 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/lyrics/LyricsCloudSyncAdapter.kt` | Modified | 28,082 | 639 | `35e0581bae7edcb94c7ae18346eb1a1ebcd025cb0ac57e65310765274b128d06` |
| 11 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/LoginScreen.kt` | Modified | 41,980 | 940 | `091651f57af84ea132591083923d579fc9a18cdfeca259d8ff2d835753ab2c66` |
| 12 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/PaywallScreen.kt` | Modified | 21,420 | 504 | `a6b3f07eeb3e5777592912ee8c2f9ab6780b69b717dea6065c7dc2750c4cbf39` |
| 13 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ProfileScreen.kt` | Modified | 16,980 | 398 | `aef7d1c80f000a7024cecfe36d7e3bfd44993598b7ed62cfc0d5d9b0955597d6` |
| 14 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/SettingsScreen.kt` | Modified | 37,782 | 833 | `a08b78ac52d607c5d3fa9058d3cd1b7603f7301cf32f0ecdce87cc775ce402f5` |
| 15 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/HomeScreen.kt` | Modified | 32,987 | 648 | `1eaadc27115fcf621ae8c9c65432046fa20f4736eb498ff6067ed71387122e67` |
| 16 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ToolsScreen.kt` | Modified | 24,356 | 570 | `116fe5ba696432ede7cba446a3cd39d1208b7d712127b2712fe15c97b126950b` |
| 17 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/CameraStudioScreen.kt` | Modified | 143,527 | 2,750 | `82a78dcff6d35fec4a59f1c448bd3f294df29381c8f7728e1f1066441749a774` |
| 18 | `app/src/main/java/com/alaminitbd/onecreatorsoft/screenrecord/ScreenRecorderScreen.kt` | Modified | 98,803 | 1,710 | `c65e3f09fbd615efed0385ceb4172b7b253fc796fc83995a71c5cc32b9176de9` |
| 19 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/editor/VideoEditorViewModel.kt` | Modified | 24,271 | 640 | `05f15f87389427f0a01495b9ab95e3393e0f31a2a4f537d4457e0b0aef0945ad` |
| 20 | `app/src/main/java/com/alaminitbd/onecreatorsoft/audio/AudioStudioViewModel.kt` | Modified | 39,915 | 995 | `f3b1c4f9ce70303a70a316eea5d6a15aca3d74ed6ee2b95a5fa70e5dbbd232e0` |
| 21 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/design/DesignStudioViewModel.kt` | Modified | 32,860 | 850 | `31f0f6060fa6d0d8422dfc2a31fa821cbb6c19d3e79cf4580d62b40af16b93cc` |
| 22 | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/toolbox/ScriptFormatterScreen.kt` | Modified | 27,226 | 554 | `3371ffa0e68cf21a8f6d370d775c623d46a9dcfa7c095da24e08c3e57b40d937` |
| 23 | `app/src/main/java/com/alaminitbd/onecreatorsoft/i18n/Strings.kt` | Modified | 565,528 | 6,654 | `7a5be776eac3a52ec058b3c5ee62b5bf612c1a187ca9eb343fe82ad620130d23` |
| 24 | `app/src/test/java/com/alaminitbd/onecreatorsoft/GuestModeAndAuthGateUnitTest.kt` | Modified | 44,356 | 958 | `da5a9aaa113c0a7b69b2b27237b68f6330d05af8dcec8c6d645d91b8a6aab82d` |

---

## 3. Integrity & Safe Application Verification

- Every archived entry inside `P0_FINAL_TRANSFER_PACKAGE.zip` was verified byte-for-byte against the current workspace file (`24/24` matches).
- When extracting into a clean local checkout of `alamin13579/ArCreatorStudio` on `fix/p0-billing-trial-entitlement`, inspect `git diff` (especially on `PaywallScreen.kt`, `FirebaseRepository.kt`, `MainActivity.kt`, `firestore.rules`, `database.rules.json`, and `Strings.kt`) so existing remote commits on `fix/p0-billing-trial-entitlement` are preserved cleanly.
