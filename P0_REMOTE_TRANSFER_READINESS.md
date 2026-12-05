# AR Creator Studio — P0 Remote Transfer Readiness Report

**Task ID:** `P0-REMOTE-TRANSFER-READINESS`  
**Covered Tasks:** `P0-ACCOUNT-FLOW` and `P0-INTEGRATION-SECURITY-REVIEW`  
**Target Repository:** `alamin13579/ArCreatorStudio`  
**Target Branch:** `fix/p0-billing-trial-entitlement` *(do NOT target or push to `main`)*  
**Current Remote / Deployment Status:**  
- **GitHub Status:** **NOT on GitHub.** No `.git` repository, commit, push, or AI Studio GitHub Sync was performed.  
- **Firebase Deployment Status:** **NOT deployed.** Hardened `firestore.rules` and `database.rules.json` exist locally in this workspace only and have **not** been deployed to Firebase project `onecreatorsoft`.

---

## 1. Executive Summary & Transfer Inventory Breakdown

Across `P0-ACCOUNT-FLOW` and `P0-INTEGRATION-SECURITY-REVIEW`, **24 files** were created or modified in the workspace (`4` new P0 files + `20` modified files; plus this readiness report `P0_REMOTE_TRANSFER_READINESS.md` created as a review document):

- **New Files (P0 Deliverables): 4 files** (+ `P0_REMOTE_TRANSFER_READINESS.md` if desired for PR/review docs)
- **Modified Source, Localization, Test, and Rules Files: 20 files**
  - `16` files modified in `P0-ACCOUNT-FLOW` (3 of which—`MainActivity.kt`, `FirebaseRepository.kt`, `CameraStudioScreen.kt`—were also updated again in `P0-INTEGRATION-SECURITY-REVIEW`)
  - `4` additional files modified in `P0-INTEGRATION-SECURITY-REVIEW` (`LyricsCloudSyncAdapter.kt`, `firestore.rules`, `database.rules.json`, and `GuestModeAndAuthGateUnitTest.kt` stayed from `P0-ACCOUNT-FLOW` while `AccountFlowP0Test.kt` + `AR_TASK_COMPLETION_REPORT.md` were updated in `P0-INTEGRATION-SECURITY-REVIEW`)
- **Explicitly Excluded Protected/Sensitive Files:**
  - `app/src/main/java/com/alaminitbd/onecreatorsoft/services/Services.kt` (**NOT included**)
  - `.github/workflows/android-ci.yml` (**NOT included**; does not exist in local workspace)
  - `google-services.json`, `app/google-services.json`, `.env`, `.env.example`, `local.properties`, `debug.keystore`, `debug.keystore.base64` (**NOT included**)

---

## 2. Explicit Confirmation of Required Inclusions & Exclusions

1. **`Services.kt` and `.github/workflows/android-ci.yml` NOT Included:**
   - **Confirmed:** `app/src/main/java/com/alaminitbd/onecreatorsoft/services/Services.kt` (`lines=104`, `sha256_12=8cc99ba8e600`, untouched since `2026-12-05 05:21:19`) was **not** modified by either `P0-ACCOUNT-FLOW` or `P0-INTEGRATION-SECURITY-REVIEW` and is **excluded** from the transfer set.
   - **Confirmed:** `.github/workflows/android-ci.yml` is **not present** in the local AI Studio workspace and is **excluded** so copying files into the branch checkout cannot delete or overwrite remote CI workflows.
2. **`firestore.rules` and `database.rules.json` ARE Included:**
   - **Confirmed:** Both `firestore.rules` (`sha256_12=b7e10444e85c`) and `database.rules.json` (`sha256_12=38abcddd9640`) **are included** in the transfer list because `P0-INTEGRATION-SECURITY-REVIEW` added server-side `email_verified` enforcement to both files. Note: they remain **local workspace changes only and are NOT deployed** to Firebase project `onecreatorsoft`.
3. **`google-services.json` and Secrets Excluded:**
   - **Confirmed:** Both `/google-services.json` and `/app/google-services.json` are **excluded**.
   - **Confirmed:** No `.env`, API keys, OAuth secrets, `local.properties`, `debug.keystore`, or `debug.keystore.base64` (`mtime=2026-12-05 09:40:00`, auto-managed container artifact) are included in the transfer list.

---

## 3. Complete List of Changed Files & Latest Workspace Versions

### A. New Files (Created Across Both P0 Tasks)

| # | Workspace Source Path | Destination Path (`fix/p0-billing-trial-entitlement`) | Tasks | Latest Version Metrics (`lines / bytes / sha256_12 / mtime`) | Latest Content Summary |
|---:|---|---|---|---|---|
| 1 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AccountFlowModels.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AccountFlowModels.kt` | `P0-ACCOUNT-FLOW` | `181 lines` / `7,721 B` / `e5ae56e310f9` / `2026-12-05 08:07:02` | `AuthEmailValidator`, `EmailVerificationCooldownTracker` (60s injectable cooldown), `EmailSignInResult`, `EmailRegisterResult`, `PasswordResetResult`, `EmailNotVerifiedException`, `InvalidEmailFormatException`, `AuthFlowErrorKind`, `AuthErrorClassifier`. |
| 2 | `/app/applet/app/src/test/java/com/alaminitbd/onecreatorsoft/AccountFlowP0Test.kt` | `app/src/test/java/com/alaminitbd/onecreatorsoft/AccountFlowP0Test.kt` | `P0-ACCOUNT-FLOW`, `P0-INTEGRATION-SECURITY-REVIEW` | `412 lines` / `18,764 B` / `3f1fc9f2b8ae` / `2026-12-05 09:17:47` | 8 Robolectric/Compose tests covering email validation, 60s cooldown tracker, unverified route blocking, password reset non-enumeration & 5-language checks, `EmailVerificationScreen` + RTL (`ar`/`ur`), `LoginScreen` validation, `PaywallScreen` non-self-granting buttons, and `FirebaseRepository.hasVerifiedOwnerAccess` + `FirestoreLyricsRemoteGateway` unverified rejection. |
| 3 | `/app/applet/P0_ACCOUNT_FLOW_REPORT.md` | `P0_ACCOUNT_FLOW_REPORT.md` | `P0-ACCOUNT-FLOW` | `18 lines` / `3,357 B` / `02f734990e98` / `2026-12-05 08:25:24` | Concise P0 Account Flow completion summary, Play Billing / server receipt verification gap note, and 5-language RTL summary. |
| 4 | `/app/applet/AR_TASK_COMPLETION_REPORT.md` | `AR_TASK_COMPLETION_REPORT.md` | `P0-ACCOUNT-FLOW`, `P0-INTEGRATION-SECURITY-REVIEW` | `145 lines` / `17,592 B` / `85fb295f21c2` / `2026-12-05 09:31:04` | Full `P0-INTEGRATION-SECURITY-REVIEW` report (findings/severity, files inspected/changed, exact fixes, 16-suite / 153-test pass matrix, `compile_applet` + `assembleDebug` results, remaining security risks, and real-device validation checklist). |
| *(Optional)* | `/app/applet/P0_REMOTE_TRANSFER_READINESS.md` | `P0_REMOTE_TRANSFER_READINESS.md` | `P0-REMOTE-TRANSFER-READINESS` | Created in current turn | This transfer-readiness report for `fix/p0-billing-trial-entitlement`. |

### B. Modified Files (Across Both P0 Tasks)

| # | Workspace Source Path | Destination Path (`fix/p0-billing-trial-entitlement`) | Tasks | Latest Version Metrics (`lines / bytes / sha256_12 / mtime`) | Latest Content Summary |
|---:|---|---|---|---|---|
| 1 | `/app/applet/firestore.rules` | `firestore.rules` | `P0-INTEGRATION-SECURITY-REVIEW` | `106 lines` / `4,016 B` / `b7e10444e85c` / `2026-12-05 09:17:14` | Hardened `isAuthenticated()` to `request.auth != null && request.auth.token.email_verified == true;`, enforcing verified email on `/admins`, `/users`, `/licenses`, `/devices`, `/plans`, `/announcements`, `/appConfig`. **Local only; not deployed.** |
| 2 | `/app/applet/database.rules.json` | `database.rules.json` | `P0-INTEGRATION-SECURITY-REVIEW` | `10 lines` / `230 B` / `38abcddd9640` / `2026-12-05 09:17:16` | Hardened RTDB `/presence` `.read` and `$uid/.write` rules to require `auth != null && auth.token.email_verified === true`. **Local only; not deployed.** |
| 3 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/data/FirebaseRepository.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/data/FirebaseRepository.kt` | `P0-ACCOUNT-FLOW`, `P0-INTEGRATION-SECURITY-REVIEW` | `709 lines` / `30,390 B` / `7d608c5454ea` / `2026-12-05 09:17:37` | Verified email enforcement on `registerWithEmail`, `signInWithEmail` (with `reload()`), `refreshUserVerification`, `resendVerificationEmail`, `requestPasswordReset` (non-enumeration), forced `getIdToken(true)` refresh via `refreshVerifiedToken()`, and `hasVerifiedOwnerAccess()` enforced on `updateUserLanguage`, `getLicense`, `getUserDevices`, `removeDevice`, `getAnnouncements`, `setRealtimePresence`, and `getRealtimeOnlineCount`. |
| 4 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/MainActivity.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/MainActivity.kt` | `P0-ACCOUNT-FLOW`, `P0-INTEGRATION-SECURITY-REVIEW` | `1,881 lines` / `105,286 B` / `1f528e2afd33` / `2026-12-05 09:17:38` | Added `email_verification` route, `isVerifiedAuthenticated` gating across protected routes/dialogs, `RedirectProtectedRouteToLogin`, verification reload/resend/cooldown UI wiring, sign-out/revocation cleanup, plus P0 review fixes: loop-based `LaunchedEffect(resendCooldownSeconds > 0, verificationPendingEmail)` preventing countdown stall and `if (isAuthLoading) return@LaunchedEffect` preventing duplicate concurrent `initializeUserAndLicense` calls. |
| 5 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AuthGateManager.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/auth/AuthGateManager.kt` | `P0-ACCOUNT-FLOW` | `412 lines` / `14,684 B` / `cdb8a061d9c4` / `2026-12-05 08:08:16` | Requires `hasSignedInSession() && isEmailVerified()` in `isAuthenticated()`, adds `isUnverifiedSignedIn()`, returns `AuthGateDecision.Blocked(..., requiresEmailVerification = unverified)`, throws `EmailNotVerifiedException` in `requireAuthenticatedUid()`, and preserves `RouteAccess.PUBLIC` for home/auth/profile/settings and offline tools. |
| 6 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/lyrics/LyricsCloudSyncAdapter.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/lyrics/LyricsCloudSyncAdapter.kt` | `P0-INTEGRATION-SECURITY-REVIEW` | `639 lines` / `28,082 B` / `35e0581bae7e` / `2026-12-05 09:17:16` | Routes `FirestoreLyricsRemoteGateway.currentAuthenticatedUid()` through `AuthGateManager.requireAuthenticatedUid().getOrNull()` so unverified signed-in sessions cannot initiate `/users/{uid}/lyrics` cloud sync or tag local docs with unverified UIDs. |
| 7 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/LoginScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/LoginScreen.kt` | `P0-ACCOUNT-FLOW` | `940 lines` / `41,980 B` / `091651f57af8` / `2026-12-05 08:21:02` | Added `EmailVerificationScreen` composable (scrollable layout, status/error banners, `reload()` check button, 60s cooldown resend button, switch account button, RTL support), `AuthEmailValidator` input validation in Login/Register and Forgot Password dialog, and verification delegation when `verificationPendingEmail` is set. |
| 8 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/PaywallScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/PaywallScreen.kt` | `P0-ACCOUNT-FLOW` | `504 lines` / `21,420 B` / `a6b3f07eeb3e` / `2026-12-05 08:10:05` | Removed local client-side `"active"`/`"premium"` entitlement grants; displays server-backed status banner, shows localized `paywall_billing_unavailable` / `paywall_restore_unavailable` messages on click while calling `onRefreshEntitlement()`. |
| 9 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ProfileScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ProfileScreen.kt` | `P0-ACCOUNT-FLOW` | `398 lines` / `16,980 B` / `aef7d1c80f00` / `2026-12-05 08:08:56` | RTL `LocalLayoutDirection` provider, guest vs verified profile separation without fallback personal strings, and localized status/action labels. |
| 10 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/SettingsScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/SettingsScreen.kt` | `P0-ACCOUNT-FLOW` | `833 lines` / `37,782 B` / `a08b78ac52d6` / `2026-12-05 08:13:26` | Verified-only Firestore license/device fetch in `LaunchedEffect(isAuthenticated)`, RTL layout support, guest vs authenticated card state, and safe password/Google re-authentication deletion prompt. |
| 11 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/HomeScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/HomeScreen.kt` | `P0-ACCOUNT-FLOW` | `648 lines` / `32,987 B` / `1eaadc27115f` / `2026-12-05 08:08:47` | Public tool clicks allow offline access for guests (`RouteAccess.PUBLIC`) while keeping cloud/AI/projects actions gated via discovery sheet and `onRequireAuthForAction`. |
| 12 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ToolsScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/ToolsScreen.kt` | `P0-ACCOUNT-FLOW` | `570 lines` / `24,356 B` / `116fe5ba6964` / `2026-12-05 08:09:51` | Routes `RouteAccess.PUBLIC` offline tools directly without login prompt while gating protected AI/storage tools behind discovery/auth flow. |
| 13 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/CameraStudioScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/screens/CameraStudioScreen.kt` | `P0-ACCOUNT-FLOW`, `P0-INTEGRATION-SECURITY-REVIEW` | `2,750 lines` / `143,527 B` / `82a78dcff6d3` / `2026-12-05 09:17:18` | Offline camera video recording & export work in guest mode, and `P0-INTEGRATION-SECURITY-REVIEW` removed the leftover `!AuthGateManager.isAuthenticated()` check from `startPhotoCaptureFlow()` so offline Photo Mode also works cleanly for guests. |
| 14 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/screenrecord/ScreenRecorderScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/screenrecord/ScreenRecorderScreen.kt` | `P0-ACCOUNT-FLOW` | `1,710 lines` / `98,803 B` / `c65e3f09fbd6` / `2026-12-05 08:08:29` | Offline screen recording and gallery export preserved without forced login gate. |
| 15 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/editor/VideoEditorViewModel.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/editor/VideoEditorViewModel.kt` | `P0-ACCOUNT-FLOW` | `640 lines` / `24,271 B` / `05f15f873894` / `2026-12-05 08:08:30` | Offline video editing and Media3 export preserved without forced authentication errors. |
| 16 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/audio/AudioStudioViewModel.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/audio/AudioStudioViewModel.kt` | `P0-ACCOUNT-FLOW` | `995 lines` / `39,915 B` / `f3b1c4f9ce70` / `2026-12-05 08:08:31` | Offline audio capture and WAV/mix export preserved without forced authentication errors. |
| 17 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/design/DesignStudioViewModel.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/design/DesignStudioViewModel.kt` | `P0-ACCOUNT-FLOW` | `850 lines` / `32,860 B` / `31f0f6060fa6` / `2026-12-05 08:08:32` | Preserves offline design export without login while keeping `generateAiThumbnailSuggestions()` gated behind `AuthGateManager.isAuthenticated()`. |
| 18 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/ui/toolbox/ScriptFormatterScreen.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/ui/toolbox/ScriptFormatterScreen.kt` | `P0-ACCOUNT-FLOW` | `554 lines` / `27,226 B` / `3371ffa0e68c` / `2026-12-05 08:08:38` | Preserves offline script formatting/export while keeping `runAiRewrite()` gated behind `AuthGateManager.isAuthenticated()`. |
| 19 | `/app/applet/app/src/main/java/com/alaminitbd/onecreatorsoft/i18n/Strings.kt` | `app/src/main/java/com/alaminitbd/onecreatorsoft/i18n/Strings.kt` | `P0-ACCOUNT-FLOW` | `6,654 lines` / `565,528 B` / `7a5be776eac3` / `2026-12-05 08:07:22` | Adds 21 new Account Flow, Email Verification, Password Recovery, Error Classification, and Paywall keys across all 5 languages (`bn`, `en`, `hi`, `ar`, `ur`). |
| 20 | `/app/applet/app/src/test/java/com/alaminitbd/onecreatorsoft/GuestModeAndAuthGateUnitTest.kt` | `app/src/test/java/com/alaminitbd/onecreatorsoft/GuestModeAndAuthGateUnitTest.kt` | `P0-ACCOUNT-FLOW` | `958 lines` / `44,356 B` / `da5a9aaa113c` / `2026-12-05 08:19:28` | Updated public/protected route classification tests (`email_verification`, offline camera/audio/video/design/formatter tools) and offline ViewModel export tests. |

---

## 4. Exact Content / Diff Snapshots of Critical Security & Report Files

Because full source files like `Strings.kt` (6,654 lines) and `CameraStudioScreen.kt` (2,750 lines) are large, all 24 latest versions are tracked above by exact line count, byte size, and `sha256_12`. Below are the exact latest security rule contents (`firestore.rules`, `database.rules.json`) and key post-review edits so reviewers can verify them before merging:

### `firestore.rules` (lines 1–12 — `sha256_12=b7e10444e85c`, NOT deployed)
```rules
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    
    function isAuthenticated() {
      return request.auth != null && request.auth.token.email_verified == true;
    }
    
    function isOwner(uid) {
      return isAuthenticated() && request.auth.uid == uid;
    }
```

### `database.rules.json` (complete file — `sha256_12=38abcddd9640`, NOT deployed)
```json
{
  "rules": {
    "presence": {
      ".read": "auth != null && auth.token.email_verified === true",
      "$uid": {
        ".write": "auth != null && auth.token.email_verified === true && auth.uid === $uid"
      }
    }
  }
}
```

### `LyricsCloudSyncAdapter.kt` (lines 83–85 — `sha256_12=35e0581bae7e`)
```kotlin
class FirestoreLyricsRemoteGateway : CloudLyricsRemoteGateway {
    override fun currentAuthenticatedUid(): String? = AuthGateManager.requireAuthenticatedUid().getOrNull()
```

---

## 5. Conflict Risk Analysis Against Remote Branch `fix/p0-billing-trial-entitlement`

Because this container has no `.git` history or remote read access, conflicts below are identified by domain overlap with `fix/p0-billing-trial-entitlement` (known to contain prior billing/trial/entitlement commits, fail-closed `Services.kt`, and `.github/workflows/android-ci.yml`):

| Conflict Level | File(s) | Reason & Required Manual Merge Check |
|---|---|---|
| **HIGH (Do Not Transfer)** | `app/.../services/Services.kt`, `.github/workflows/android-ci.yml` | Remote branch holds fail-closed `BillingService` and CI workflow absent locally. **Exclude completely** from transfer. |
| **HIGH (Merge Carefully)** | `PaywallScreen.kt`, `FirebaseRepository.kt`, `MainActivity.kt` | Branch `fix/p0-billing-trial-entitlement` specifically targets billing/trial/entitlement. Compare `git diff` against remote commits so branch-specific trial/entitlement logic is merged cleanly with `P0-ACCOUNT-FLOW` + `P0-INTEGRATION-SECURITY-REVIEW` (`getIdToken(true)`, `hasVerifiedOwnerAccess`, cooldown loop, `isAuthLoading` guard). |
| **MEDIUM (Merge Carefully)** | `firestore.rules`, `database.rules.json`, `AuthGateManager.kt`, `Strings.kt`, `LoginScreen.kt`, `SettingsScreen.kt`, `ProfileScreen.kt` | Remote branch may contain prior rule updates, `Strings.kt` keys, or auth UI tweaks. Inspect `git diff` and preserve any remote additions while keeping the `email_verified` rule hardening and new P0 keys. |
| **LOW** | `LyricsCloudSyncAdapter.kt`, `CameraStudioScreen.kt`, `HomeScreen.kt`, `ToolsScreen.kt`, `ScreenRecorderScreen.kt`, `VideoEditorViewModel.kt`, `AudioStudioViewModel.kt`, `DesignStudioViewModel.kt`, `ScriptFormatterScreen.kt`, `AccountFlowP0Test.kt`, `GuestModeAndAuthGateUnitTest.kt` | Unlikely to clash with billing work unless touched by prior PRs; verify via `git diff` before staging. |
| **LOW / DOCS** | `AccountFlowModels.kt`, `P0_ACCOUNT_FLOW_REPORT.md`, `AR_TASK_COMPLETION_REPORT.md` | Net-new P0 files unless `AR_TASK_COMPLETION_REPORT.md` already exists on the remote branch (merge chronologically if present). |

---

## 6. Safe Transfer Recommendation (Preserving Branch History)

> [!IMPORTANT]
> Do **NOT** click AI Studio GitHub Sync (it targets `main` only), do **NOT** push to `main`, and do **NOT** force-push.

1. **Export Workspace Safely:** Export the AI Studio project as a ZIP archive locally (do not use AI Studio's `main`-only sync).
2. **Checkout Target Branch Cleanly:**
   ```bash
   git clone https://github.com/alamin13579/ArCreatorStudio.git
   cd ArCreatorStudio
   git fetch origin
   git checkout fix/p0-billing-trial-entitlement
   git pull --ff-only origin fix/p0-billing-trial-entitlement
   ```
3. **Verify Remote Protected Files Before Copying:** Confirm `Services.kt` and `.github/workflows/android-ci.yml` are present on `fix/p0-billing-trial-entitlement`, and keep them untouched.
4. **Selectively Copy Only the 24 P0 Files** *(optionally plus `P0_REMOTE_TRANSFER_READINESS.md`)* from the unzipped workspace into matching destination paths listed in Section 3.
   - **Do NOT copy:** `Services.kt`, `.github/`, `google-services.json`, `app/google-services.json`, `.env`, `.env.example`, `local.properties`, `debug.keystore`, `debug.keystore.base64`, `.aistudio/`, `.build-outputs/`, `build/`, `.gradle/`.
5. **Inspect Diffs Before Staging (Preserve Existing Remote Commits):**
   ```bash
   git status
   git diff
   ```
   Review `PaywallScreen.kt`, `FirebaseRepository.kt`, `MainActivity.kt`, `firestore.rules`, `database.rules.json`, and `Strings.kt` hunk by hunk (`git add -p`) so existing branch commits on `fix/p0-billing-trial-entitlement` are preserved and combined cleanly with the P0 security and account-flow updates.
6. **Verify Build & Tests on the Branch Checkout:** Run the Robolectric test batches and `gradle :app:assembleDebug` locally before committing.
7. **Commit & Push Safely to Target Branch Only:**
   ```bash
   git commit -m "Complete P0 account flow hardening and integration security review"
   git push origin fix/p0-billing-trial-entitlement
   ```
8. **Separate Firebase Rules Deployment (Human Approval Required):** After pushing/reviewing, deploy `firestore.rules` and `database.rules.json` explicitly to Firebase project `onecreatorsoft` via Firebase CLI (`firebase deploy --only firestore:rules,database`) or Firebase Console, and verify on a physical device.

---

## 7. Latest Verified Build & Test Results (From `P0-INTEGRATION-SECURITY-REVIEW`)

No files were modified and no unrelated tests were rerun during `P0-REMOTE-TRANSFER-READINESS`. The latest verified results after all code, test, and rule edits are:

- **`compile_applet`:** `Build succeeded - the applet is compiled`
- **`gradle :app:assembleDebug`:** `BUILD SUCCESSFUL in 4s`
- **Targeted Offline Robolectric SDK 36 Test Suite (`JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7"`):**

| Suite | Passed / Total | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|
| `AccountFlowP0Test` | 8 / 8 | 0 | 0 | 0 |
| `DatabaseMigrationUnitTest` | 4 / 4 | 0 | 0 | 0 |
| `GuestModeAndAuthGateUnitTest` | 17 / 17 | 0 | 0 | 0 |
| `OfficialBrandIdentityUnitTest` | 2 / 2 | 0 | 0 | 0 |
| `Phase053LocalizationAndNavigationTest` | 3 / 3 | 0 | 0 | 0 |
| `Phase055LyricsStudioUnitTest` | 8 / 8 | 0 | 0 | 0 |
| `Phase056DesignStudioUnitTest` | 8 / 8 | 0 | 0 | 0 |
| `AiScriptWriterUnitTest` | 12 / 12 | 0 | 0 | 0 |
| `ArSceneUnitTest` | 6 / 6 | 0 | 0 | 0 |
| `AudioStudioUnitTest` | 27 / 27 | 0 | 0 | 0 |
| `CameraStudioUnitTest` | 15 / 15 | 0 | 0 | 0 |
| `PhotoModeUnitTest` | 8 / 8 | 0 | 0 | 0 |
| `PhotoProModeUnitTest` | 8 / 8 | 0 | 0 | 0 |
| `ProjectManagerUnitTest` | 6 / 6 | 0 | 0 | 0 |
| `VideoEditorUnitTest` | 12 / 12 | 0 | 0 | 0 |
| `VideoProControlsUiAndLocalizationTest` | 9 / 9 | 0 | 0 | 0 |
| **Total (16 suites)** | **153 / 153** | **0** | **0** | **0** |

*Excluded / Unverified:* Legacy `@Config(sdk = [28])` Robolectric suites require an offline SDK 28 artifact unavailable in this container; live Firebase Console rule evaluation, real-device email link verification + `getIdToken(true)`, Google Credential Manager sign-in, and Google Play Billing remain unverified on hardware.

---

**Readiness Conclusion:** `P0_REMOTE_TRANSFER_READINESS.md` is complete and ready for review. All P0 code, tests, and local rule updates are accounted for locally and prepared for selective, history-preserving transfer to `fix/p0-billing-trial-entitlement`.
