# HermesTalk AAC — Security Hardening & Software Bill of Materials (SBOM)

> **Applies to:** HermesTalk Android (`org.hermestalk.aac`) `v1.11.0` (Build 48)  
> **Audit Reference:** Independent Mobile Application Security Audits by Quokka (December 11, 2026 & December 26, 2026)  
> **Verification Baseline (`v1.11.0` / Build 48):** `319/319` JVM unit tests passing across `57` suites (`:app:testDebugUnitTest`), `:app:lintVitalRelease` + R8 release minification clean.  
> **Privacy Model:** 100% offline-first AAC communicator, zero analytics/telemetry SDKs, zero backend infrastructure, persistent OFF-by-default Sentence History on fresh installs (encrypted at rest via AndroidKeyStore when enabled), OS-enforced HTTPS-only transport (`cleartextTrafficPermitted="false"`), and strictly opt-in Caregiver Google Drive sync (`drive.file`).

---

## 1. Native Libraries Bundled in Release (`.aab` / `.apk`)

All 64-bit ELF shared libraries (`arm64-v8a`, `x86_64`) are aligned to `16384` bytes (`16 KB` page size) and verified via `tools/check_16kb_alignment.py`.

### 1.1 `sherpa-onnx` `2.0.3` (`sherpa-onnx-2.0.3.aar`)
- **Upstream Source:** `https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar`
- **AAR SHA-256:** `4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50` (verified deterministically during Gradle build)
- **Bundled Native Libraries (ONNX Runtime + JNI bindings):**

| Library | ABI | Size (bytes) | SHA-256 Digest |
| :--- | :--- | ---: | :--- |
| `libsherpa-onnx-jni.so` | `arm64-v8a` | 5,386,920 | `14d1162efb19436f5ce2309378f6c92c01ba089828500107ccdd261e07500b1c` |
| `libsherpa-onnx-jni.so` | `armeabi-v7a` | 3,911,148 | `43c0d705f885c568f051c8137846a02ff3c54709d22ed7cca5128ceae4fe314b` |
| `libsherpa-onnx-jni.so` | `x86` | 6,152,860 | `fd37fee9acf6f7838f0b9e48fb0ab202927c2ba8635ddf6cbf90f9f94584318f` |
| `libsherpa-onnx-jni.so` | `x86_64` | 5,913,864 | `2f640fd8bd6c5d55b340833892bef3466a08659d6792712605c0b77b3a3668bc` |
| `libsherpa-onnx-c-api.so` | `arm64-v8a` | 5,055,368 | `109347a4e3a0934cdbecfe1a09d0b524e74fb42039c1a57c74af43f4b26fafc1` |
| `libsherpa-onnx-c-api.so` | `armeabi-v7a` | 3,666,172 | `e924c2988f3811d10172781f01623dcbc9c0b8647ba1e948156e74d65bd415f5` |
| `libsherpa-onnx-c-api.so` | `x86` | 5,819,908 | `84382dc38f748f7622850121d075be307a692c21de530edaf955603c02ab6dba` |
| `libsherpa-onnx-c-api.so` | `x86_64` | 5,619,648 | `ef98647eb9b975aac3a4923e346c6ca230bcc76a67d3e37a311a546632b4ffc8` |
| `libsherpa-onnx-cxx-api.so` | `arm64-v8a` | 277,632 | `3b8bf549d0eb37d88c0569bc6d88215414e58ba9c8cfd6511226c1c5e6ad852f` |
| `libsherpa-onnx-cxx-api.so` | `armeabi-v7a` | 187,024 | `f42d79d786ea8ce08c9b71505137ed3df568df0286acd683217695d26edc0c17` |
| `libsherpa-onnx-cxx-api.so` | `x86` | 255,288 | `efea41b4eba50f5a0578fca5258fe0ddcc69dc06ff3bbe3ec3a0bf7e9a4c4a44` |
| `libsherpa-onnx-cxx-api.so` | `x86_64` | 272,672 | `6570dbc12a4b672bb96ac1c598264e72875f7d3df960491b03a9f9d212316ebe` |
| `libonnxruntime.so` | `arm64-v8a` | 22,249,560 | `33847ad43bffe204699fd4a27f7f3603452a8cdaf2f9a44983a0bc31ffcf2da1` |
| `libonnxruntime.so` | `armeabi-v7a` | 15,359,592 | `7a8f17a707e52e0ac3a026be319272876d9eae61f4bb19585292772d785f7744` |
| `libonnxruntime.so` | `x86` | 26,491,148 | `fcb6cd80415f7951e58fdd8158a238946dce3710d5fee492b67174d5131f9eee` |
| `libonnxruntime.so` | `x86_64` | 25,581,120 | `087e84297cad64acb823c3d901d6e0cc934e91add7cdb20da802cd1c0bea5c3e` |

### 1.2 `androidx.graphics:graphics-path` (Transitive via Compose UI `2024.12.01`)

| Library | ABI | Size (bytes) | SHA-256 Digest |
| :--- | :--- | ---: | :--- |
| `libandroidx.graphics.path.so` | `arm64-v8a` | 10,096 | `41e9a793c43a0f4fddb19e33f346bace464f30f888ba7b9eaf96294ea115bfb6` |
| `libandroidx.graphics.path.so` | `armeabi-v7a` | 7,252 | `41399eba6fc2a60f6f14642375c1824f3cf25eb8fec7397d753730a3ceda3e2b` |
| `libandroidx.graphics.path.so` | `x86` | 9,284 | `eb0570b41fd3bff25d8204a967c03bd7550719e768b791f680cc40cbe35f29af` |
| `libandroidx.graphics.path.so` | `x86_64` | 10,760 | `4e56c996f13670e70082658de7880c4020eabf4f25e43387f88ed78a713fc9f0` |

---

## 2. Reconciled Gradle Dependency Inventory (`android/gradle/libs.versions.toml`)

| Group / Artifact | Version | License | Role |
| :--- | :--- | :--- | :--- |
| `org.jetbrains.kotlin:*` | `2.1.0` | Apache 2.0 | Kotlin compiler, stdlib, Compose & Serialization plugins |
| `androidx.compose:compose-bom` | `2024.12.01` | Apache 2.0 | Jetpack Compose UI, Foundation, Material 3, Material Icons Extended |
| `androidx.core:core-ktx` | `1.15.0` | Apache 2.0 | Core Android compat APIs, `FileProvider`, `WindowInsetsControllerCompat` |
| `androidx.appcompat:appcompat` | `1.7.0` | Apache 2.0 | `AppCompatDelegate` per-app locale switching |
| `androidx.lifecycle:*` | `2.8.7` | Apache 2.0 | `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` |
| `androidx.activity:activity-compose` | `1.10.1` | Apache 2.0 | Edge-to-edge & SAF / Camera / Permission `ActivityResultContracts` |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.7.3` | Apache 2.0 | Open Board Format (`.obf`) & profile JSON serialization |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.9.0` | Apache 2.0 | Asynchronous I/O, TTS coordination & audio pre-warming |
| `com.caverock:androidsvg-aar` | `1.4` | Apache 2.0 | Offline Mulberry SVG pictogram rendering |
| `com.google.android.play:app-update-ktx` | `2.1.0` | Play Core Software Development Kit Terms | Caregiver-gated flexible Play Store updates (`PlayStoreAppUpdateChecker`) |
| `com.google.android.gms:play-services-auth` | `22.0.0` | Android Software Development Kit License | Optional Caregiver Google Drive OAuth (`drive.file` narrow scope) & native Mobile Picker (`AuthorizationClient`); RAM-only tokens |
| `sherpa-onnx` (`android/app/libs/sherpa-onnx-2.0.3.aar`) | `2.0.3` | Apache 2.0 | Local CPU neural TTS runtime (no network calls) |

### 2.1 Declared Android Manifest Permissions (`AndroidManifest.xml`)

| Permission | Scope & Privacy Boundary |
| :--- | :--- |
| `android.permission.INTERNET` | Strictly for caregiver-initiated HTTPS downloads of optional voice/symbol packs and opt-in Caregiver Google Drive `.obz` sync (`DriveHttpTransport` host-locked to `www.googleapis.com` and `oauth2.googleapis.com`, 250 MB cap, `cleartextTrafficPermitted="false"`). |
| `android.permission.ACCESS_NETWORK_STATE` | Read strictly on-device (`NetworkConnectivityChecker`, fail-closed) to gate optional metadata-only Google Drive update checks on unmetered Wi-Fi by default (`driveAutoCheckWifiOnly = true`). Never transmitted off-device. |
| `android.permission.RECORD_AUDIO` | Requested lazily at runtime only when a caregiver taps Record inside the locked Tile Editor to capture local per-tile voice clips (`filesDir/tile_audio/`). |

---

## 3. Immutable Downloadable Asset Integrity Pins

Caregiver-initiated optional voice and symbol packs enforce HTTPS-only transport (`SafeDownloadPolicy`), explicit redirect-host allowlisting (`github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `huggingface.co`, `cdn-lfs.hf.co`, `cdn-lfs-us-1.hf.co`, `cas-bridge.xethub.hf.co`), and full SHA-256 verification before promoting `.part` staging files into active storage:

- **Supertonic 3 INT8 (`VoicePackCatalog.SUPERTONIC_PACK`):** Pinned to immutable Hugging Face commit `cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4` with per-file SHA-256 digests verified across all 8 files.
- **Pocket TTS Greek Mixed (`VoicePackCatalog.POCKET_GREEK_PACK`):** Pinned to `voice-pack-pocket-greek-v1` with per-file SHA-256 digests verified across all 15 files (`manifest.json`).
- **Offline SQLite Symbol Packs (`SymbolPackCatalog.ALL_PACKS`):** Full-archive SHA-256 verification across all 5 packs (`arasaac-el-v1`, `mulberry-v1`, `picom-ai-realistic-v1`, `picom-ai-cartoon-v1`, `picom-ai-cute-v1`).

---

## 4. Quokka Security Audit (December 11, 2026) — Remediations & Dispositions

### 4.1 Actionable Hardening Implemented in Build 23 (`v0.9.12`)

1. **Data-at-Rest Encryption & Opt-In Sentence History (`SecureStorageCipher`, `SentenceHistoryStore`, `SentenceHistoryPolicy`):** Spoken-phrase Sentence History defaults **OFF** on fresh installs starting in `v1.11.0` (Build 48; existing upgraders preserve their prior setting, while Starred Favorites stay available). When enabled, saved sentence history and favorite phrases (`files/workspace/history/say_again.json`) are encrypted via hardware/OS-backed `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit key, `SecureRandom` 12-byte IVs, atomic `.tmp` write + move). Existing pre-`v0.9.12` plaintext files are transparently migrated on first read; `AEADBadTagException` / `KeyStoreException` failures reset cleanly to empty history with a non-sensitive warning.
2. **Download Integrity, Immutable URL & Redirect Allowlisting (`SafeDownloadPolicy`):** Pinned Supertonic 3 to commit `cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4`, enforced per-file SHA-256 checks across all voice and symbol packs, and blocked HTTP scheme downgrades or unapproved redirect hosts.
3. **Parameterized Symbol Search (`SymbolSearchSql`):** Eliminated dynamic SQL `WHERE` clause concatenation in `SymbolRepository`; both FTS5 `MATCH` and `LIKE ... ESCAPE '\'` fallback queries use fixed constant SQL templates with all input bound through `selectionArgs`.
4. **Canonical `.obz` ZIP Import Guards (`ZipSecurityGuard`, `ObzArchiveManager`):** Every ZIP entry is verified via canonical path resolution (`targetDir.canonicalPath + File.separator`) and bounded to `2,000` entries and `250 MB` uncompressed bytes.
5. **Cloud Backup / Transfer Exclusions (`data_extraction_rules.xml`, `backup_rules.xml`):** Explicitly maintains `android:allowBackup="false"` and excludes `workspace/`, `workspace/profiles/`, `workspace/history/`, `tile_audio/`, `imported_images/`, and `backups/` from cloud backup and device transfer.
6. **API 33+ Sensitive Clipboard (`SensitiveClipboardHelper`):** Attaches `ClipDescription.EXTRA_IS_SENSITIVE = true` when copying sentences or history phrases on Android 13+.
7. **Temporary PDF Cleanup (`BoardPdfExporter`, `MainActivity`):** Deletes shared temporary PDF files after share-sheet return and prunes stale exports older than 24 hours on startup.
8. **Release Log Hygiene (`proguard-rules.pro`):** Strips `Log.v`, `Log.d`, and `Log.i` calls in R8 release builds; verified `BoardsetRepository` logs zero user phrases or board labels.
9. **Accessibility & TalkBack Semantics Boundary (`CommunicatorScreen`, `v1.11.0` / Build 48):** Scoped `clearAndSetSemantics` to the communicator surface behind Caregiver Settings so TalkBack and Android accessibility services traverse all Caregiver Settings controls cleanly without exposing background communicator tiles.

### 4.2 Documented Risk Acceptances & False-Positive Dispositions

| Audit Item | Classification | Disposition & Rationale |
| :--- | :--- | :--- |
| `minSdkVersion = 26` (Android 8.0) | Intentional Design / Accepted | Required accessibility floor so low-cost school and family Android 8+ tablets remain supported without locking out existing AAC devices. |
| Local Read-Only SQLite Symbol Packs | Informational / Accepted | Symbol `.sqlite` databases (`SQLiteDatabase.OPEN_READONLY`) hold solely public CC-licensed pictograms/SVG keywords (`arasaac`, `mulberry`, `picom`) and zero personal data; archive SHA-256 is enforced prior to installation. |
| Absence of Commercial RASP / Root Blocking | Intentional Design / Accepted | Deliberately omitted so assistive AAC communicators on institutional, LineageOS, or accessibility-modified tablets are never blocked from speaking. |
| `http://` String Literals in SVG / XML Parsers | False Positive | Static `http://www.w3.org/...` / `http://xml.org/sax/...` namespace URIs embedded inside `com.caverock:androidsvg-aar` and Android XML libraries; zero live cleartext network connections exist (`network_security_config.xml` sets `cleartextTrafficPermitted="false"`). |
| `FileProvider` Path Exposure Check | Verified Safe | `FileProvider` is `android:exported="false"`, `grantUriPermissions="true"`, and strictly limited via `res/xml/file_paths.xml` to transient `cache-path` subdirectories (`camera_captures/`, `exports/`). |
| `MediaRecorder` Audio Capture | Verified Safe | Strictly audio-only (`MediaRecorder.AudioSource.MIC`, AAC `.m4a` clips); `RECORD_AUDIO` permission is requested lazily at runtime only when a caregiver taps Record inside the Caregiver-locked Tile Editor. |
