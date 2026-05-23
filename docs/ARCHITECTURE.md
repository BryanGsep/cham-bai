# Architecture

## Mục tiêu thiết kế

1. **Modular**: thêm/xoá feature không động chạm các module khác.
2. **Capability-first**: mỗi feature tự khai báo yêu cầu, app tự gating.
3. **Offline-first**: 13/15 features hoạt động không cần internet.
4. **Zero server cost**: dùng hạ tầng của user (storage, compute, distribution).

## Module dependency graph

```
                ┌─────────┐
                │   app   │  Application + Activity + NavHost + HomeScreen
                └────┬────┘
                     │
        ┌────────────┼─────────────────────────┐
        │            │                         │
        ▼            ▼                         ▼
 ┌────────────┐ ┌──────────┐          ┌──────────────────┐
 │ feature_omr│ │feature_  │          │feature_pdf_      │
 │            │ │phieu_    │          │generator         │
 │ + OpenCV   │ │library   │          │ + Android        │
 │ + CameraX  │ │          │          │   PdfDocument    │
 └─────┬──────┘ └────┬─────┘          └────────┬─────────┘
       │             │                         │
       └─────────────┼─────────────────────────┘
                     ▼
                ┌─────────┐
                │  core   │  CapabilityChecker, Theme, Navigation contracts
                └─────────┘
```

Quy tắc: feature modules **không bao giờ** depend lên nhau. Nếu feature A
cần feature B thì refactor logic dùng chung lên `core/` hoặc tạo
`feature_shared_X/`.

## Capability gating flow

```
User opens HomeScreen
        │
        ▼
HomeScreen reads FeatureRegistry.all()
        │
        ▼
For each FeatureDescriptor:
        │
        ├─► CapabilityChecker.check(feature.requiredCapabilities)
        │           │
        │           ├─► Available     ──► render normal card
        │           │
        │           └─► Unavailable   ──► render dimmed card
        │                                       │
        │                                       ▼
        │                            On tap: show CapabilityRequirementDialog
        │                                       │
        │                                       └─► Optionally launch fallback route
        │
        └─► Render
```

## Threading model

- **Main thread**: Compose UI, navigation
- **Default dispatcher**: OpenCV pipeline, PDF generation, shuffling (CPU-bound)
- **IO dispatcher**: file IO, asset extraction
- Never on main: anything that touches OpenCV `Mat` or iText.

ViewModels exposing `StateFlow<UiState>` — single source of truth for screen state.

## File-system layout (runtime)

| Where | What |
|---|---|
| `app.assets/` | BGD PDF templates (read-only, bundled in APK) |
| `app.cacheDir/` | Generated exam PDFs, extracted phiếu PDFs (cleared by OS) |
| `app.filesDir/` | Persistent user data (answer keys, history) — Sprint 2+ |
| Google Drive | User backup ZIP (Sprint 3) |

## Naming conventions

- Module: `feature_<thing>` (snake_case, never camelCase)
- Package: `vn.chambai.feature.<thing>`
- Feature object: `<Thing>Feature` (e.g., `OmrFeature`, `PhieuFeature`)
- Composable screen: `<Thing>Screen`
- ViewModel: `<Thing>ViewModel`
- Pure logic class: noun (e.g., `Shuffler`, `Grader`, `OmrPipeline`)

## Why these tech choices

| Choice | Why |
|---|---|
| Kotlin + Compose | Standard for new Android in 2026 |
| OpenCV via JitPack mirror | Official Maven Central artifact has version mismatches with AndroidX |
| Android `PdfDocument` over iText | iText is overkill for text-only exams; smaller AAR |
| iText included anyway | Sprint 2 needs MathType/LaTeX rendering — switch over then |
| CameraX (not Camera2 directly) | Less boilerplate, lifecycle-aware |
| Capability checker (custom) | Existing libraries (e.g. Firebase Remote Config) need server |
| Version catalog (`libs.versions.toml`) | Single source of truth for all module dependencies |
