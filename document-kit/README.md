# PwarDocKit

Document-centric native UI components for Compose Multiplatform, written in Kotlin.

## Status

Early development (0.x). The module currently targets iOS only. Android and Desktop support are planned for a later phase.

## Scope

PwarDocKit provides real native document flows and UI components for Compose Multiplatform applications:

- Document and image picking
- Document export
- Native sharing
- Document scanning (VisionKit on iOS)
- Read-only native PDF viewing (PDFKit on iOS)
- Native single-line and multiline text input

It is **not** a general-purpose UIKit wrapper, a PDF processing engine, or a cloud SDK. PDF processing, OCR, redaction, signing, encryption, and application storage remain the host application's responsibility.

## Design principles

- **Local-only.** No hidden network behavior. Documents never leave the device.
- **Explicit presentation.** No global mutable state for view controller presentation. A `PresentationHost` is supplied by the application.
- **Explicit results.** Flow operations return sealed success, cancellation, and failure results.
- **Real native behavior.** Uses UIKit, PDFKit, and VisionKit directly rather than simulating native look-and-feel with Skia.

## Module layout

```
document-kit/
├── src/
│   ├── commonMain/          # Shared models, flow contracts, state
│   │   └── kotlin/app/privatepdf/dockit/
│   │       ├── model/       # DocumentFile, DocumentType, ScannedPage, DocumentSource
│   │       ├── flows/       # DocumentFlows interface, DocumentFlowResult
│   │       ├── presentation/# PresentationHost contract
│   │       ├── pdf/         # PdfViewState
│   │       └── text/        # (planned) text input state
│   ├── iosMain/             # iOS implementations (UIKit, PDFKit, VisionKit)
│   ├── commonTest/
│   └── iosTest/
├── build.gradle.kts
├── README.md
└── CHANGELOG.md
```

## Targets

| Target | Status |
| --- | --- |
| `iosArm64` | Supported |
| `iosX64` | Supported |
| `iosSimulatorArm64` | Supported |
| Android | Planned (Phase 4) |
| Desktop | Planned (Phase 4) |

## Dependency rules

- The module depends only on Compose runtime, Foundation, UI, and kotlinx.coroutines.
- The module must never depend on the host application module.
- App-specific models are mapped at the app boundary by adapters.

## License

Apache 2.0. See the repository root `LICENSE` file.

## See also

- [Implementation plan](../docs/DOCUMENT_KIT_PLAN.md)
- [Repository README](../README.md)
