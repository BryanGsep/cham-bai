# ChấmBài

Free, offline-first Android app for Vietnamese teachers — scan multiple-choice
answer sheets, shuffle exam questions, print BGD-standard templates. Built so
no feature ever needs a paid AI API.

**App ID**: `vn.chambai.app` · **Min Android**: 7.0 (API 24) · **Language**: Kotlin / Jetpack Compose

---

## Sprint 1 status (this commit)

| # | Module | What works | What's stubbed |
|---|---|---|---|
| 1 | `core` | CapabilityChecker, theme, FeatureRegistry, dialogs | — |
| 2 | `feature_omr` | OpenCV pipeline (warp + bubble grading), ViewModel, Idle/Result UI | Camera capture (Sprint 2) |
| 3 | `feature_phieu_library` | Asset-based PDF catalogue, share/print intents | Replace placeholder PDFs with real BGD ones |
| 4 | `feature_pdf_generator` | Shuffle algorithm, PDF writer (Android `PdfDocument`) | Question-bank import UI (Sprint 2) |

The home screen lists all three features. Tapping one runs the
CapabilityChecker; if requirements aren't met, the user sees a dialog
explaining exactly what's missing instead of the feature crashing.

---

## Project layout

```
cham-bai-app/
├── settings.gradle.kts          # Module list
├── build.gradle.kts             # Root plugins
├── gradle/libs.versions.toml    # Dependency catalog (single source of truth)
│
├── app/                         # Glue: MainActivity, HomeScreen, navigation
│   └── src/main/java/vn/chambai/app/
│
├── core/                        # Capability detection, theme, navigation contracts
│   └── src/main/java/vn/chambai/core/
│       ├── capability/          # CapabilityChecker, Capability sealed types
│       ├── navigation/          # FeatureDescriptor, FeatureRegistry
│       └── ui/                  # Theme + reusable Composables
│
├── feature_omr/                 # OpenCV-based multiple-choice grader
│   └── src/main/java/vn/chambai/feature/omr/
│       ├── opencv/              # Pipeline, SheetTemplate, Grader, OpenCvLoader
│       ├── model/               # StudentAnswers, AnswerKey, GradingResult
│       └── ui/                  # OmrScreen + OmrViewModel
│
├── feature_phieu_library/       # Bundled BGD answer-sheet templates
│   └── src/main/
│       ├── assets/templates/    # PDFs go here, organized by year
│       └── java/vn/chambai/feature/phieu/
│
├── feature_pdf_generator/       # Question shuffler + PDF writer
│   └── src/main/java/vn/chambai/feature/pdf/
│       ├── engine/              # Shuffler + PdfWriter
│       ├── model/               # Question, ExamVariant, ShuffleConfig
│       └── ui/                  # PdfGeneratorScreen
│
└── docs/                        # Setup notes, architecture decisions
```

---

## Adding a new feature

The point of the modular layout is that adding a feature touches **only** the
new module + one line in `app/`:

1. Create `feature_yourthing/` with the same `build.gradle.kts` template.
2. Add `include(":feature_yourthing")` to `settings.gradle.kts`.
3. Implement `YourThingFeature.register()` that pushes a `FeatureDescriptor`
   into `FeatureRegistry`. Declare the capabilities your feature needs there.
4. Call `YourThingFeature.register()` from `ChamBaiApp.onCreate()`.
5. Add a `composable(YourThingFeature.ROUTE) { ... }` in `MainActivity`'s
   `NavHost`.

Done. The home grid picks it up automatically and gates it on capabilities.

---

## Build & run

After installing Android Studio (see `docs/SETUP.md`):

```bash
# from project root
./gradlew assembleDebug          # build APK
./gradlew installDebug           # install on connected device/emulator
./gradlew :feature_omr:test      # run unit tests in one module
```

Or just open the project in Android Studio and click ▶ Run.

---

## Capability gating, in plain words

Each feature declares what it needs:

```kotlin
requiredCapabilities = listOf(
    Capability.MinSdk(24),
    Capability.Camera,
    Capability.MinRamGb(2f)
)
```

`CapabilityChecker.check(...)` returns `Available` or `Unavailable(missing)`.
The home screen calls this for every feature on startup. Unavailable features
are dimmed and tapping shows a dialog like "Cần: 8 GB RAM · Hiện tại: 4 GB".

This means:
- Features never crash on weak phones — they fail closed at the boundary.
- Adding a Cloud fallback later is just another feature with `Internet` as
  its only requirement, that the home screen suggests when the on-device
  version is unavailable.

---

## Sprint 2 backlog (next)

- Camera capture flow in `feature_omr` (CameraX `ImageCapture` → bitmap → pipeline)
- Answer-key entry UI (manual + scan an "answer-key" sheet)
- Question-bank import (`.docx` / `.json`) for `feature_pdf_generator`
- Replace placeholder PDFs in `feature_phieu_library/assets/templates/`
  with the real Công văn 1257/1239 sheets
- Adaptive multi-page scan UI

---

## License & data

- Code: All-rights-reserved by the project authors during the closed beta.
- BGD templates bundled in `feature_phieu_library/assets/templates/` are public
  documents from the Ministry of Education and Training.
- The app does not upload student data to any server. Everything runs on-device.
