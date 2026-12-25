# PwarDocKit Implementation Plan

> **Last updated:** 2026-12-25  
> **Status:** Proposed. Implementation has not started.  
> **Working library name:** PwarDocKit  
> **Gradle module:** `:document-kit`  
> **Initial package:** `app.privatepdf.dockit`  
> **Repository:** `fcuringa/PwarPdf`  
> **License:** Apache 2.0

This plan defines a document-centric component library that can be developed inside PwarPdf and published independently later. It is based on the current implementation described in [ARCHITECTURE.md](ARCHITECTURE.md), not the historical scaffold inventory in [PLAN.md](PLAN.md).

---

## 1. Decision Summary

Create a separate Gradle module in this repository that exposes reusable document flows and native UI components to Compose Multiplatform consumers.

The initial library will focus on iOS and allow developers to write document-related iOS UI in Kotlin using UIKit, PDFKit, and VisionKit. It will not attempt to wrap all of UIKit.

The first public capabilities will be:

1. Document and image picking.
2. Document export.
3. Native sharing.
4. Document scanning.
5. A read-only native PDF viewer.
6. Native single-line and multiline text input.

PDF processing, OCR, redaction, signing, encryption, billing, and application storage remain in PwarPdf unless a later plan explicitly moves them.

### Positioning

**PwarDocKit is real native document UI for Compose Multiplatform, written in Kotlin.**

It is not:

- A Cupertino look-alike drawn with Skia.
- A complete UIKit or SwiftUI replacement.
- A new PDF processing engine.
- A cloud or remote-document SDK.
- A reason to rewrite PwarPdf in Swift.

### Differentiation

Existing projects already explore native wrappers, including `compose-cupertino`, NativeComposeKit, Native-CMP-UI-Kit, and nav3-uikit. PwarDocKit should differentiate itself through:

- A document-centric scope instead of another generic button and switch kit.
- Production-quality presenter, delegate, cancellation, and cleanup behavior.
- Local-only document handling with no hidden network behavior.
- Real UIKit, PDFKit, and VisionKit behavior rather than visual imitation.
- Practical APIs validated inside a complete application before publication.

Reference points:

- [JetBrains UIKit integration](https://kotlinlang.org/docs/multiplatform/compose-uikit-integration.html)
- [compose-cupertino](https://github.com/alexzhirkevich/compose-cupertino)
- [NativeComposeKit](https://klibs.io/project/Apdelrahman1911/NativeComposeKit)
- [Native-CMP-UI-Kit](https://github.com/waqas028/Native-CMP-UI-Kit)
- [nav3-uikit](https://github.com/ysmsm/nav3-uikit)

---

## 2. Goals and Non-Goals

### Goals

- Keep the library in the PwarPdf repository while making the module independently publishable.
- Maintain a one-way dependency: `composeApp` may depend on `:document-kit`; `:document-kit` must never depend on `composeApp`.
- Expose real native iOS behavior through Kotlin APIs.
- Use `UIKitView` and `UIKitViewController` for native views and controllers.
- Keep Swift limited to the existing app shell and APIs that genuinely require Swift.
- Make presentation, cancellation, errors, and resource cleanup explicit and testable.
- Preserve PwarPdf behavior during extraction.
- Publish only after the API has been used by PwarPdf and at least one external consumer.

### Non-Goals for the Initial Releases

- Wrapping every UIKit control.
- Guaranteeing that surrounding Compose layout and animation become native.
- Supporting remote URLs or uploading document contents.
- Moving PwarPdf's PDF engine, OCR, billing, settings, or repository into the library.
- Building annotation editing, form filling, and redaction into the first PDF viewer.
- Claiming Android or Desktop support before those targets and tests exist.
- Publishing to Maven Central as part of the initial implementation.

---

## 3. Current Code and Extraction Sources

| Current code | Role | Planned action |
| --- | --- | --- |
| `composeApp/src/iosMain/kotlin/app/privatepdf/data/IOSPlatformServices.kt` | iOS picking, export, sharing, and VisionKit scanning | Extract document flows in Phase 1; leave billing, external links, and app paths in PwarPdf |
| `composeApp/src/iosMain/kotlin/app/privatepdf/MainViewController.kt` | Installs the current global presenter | Replace global presenter usage with an explicit library host |
| `composeApp/src/commonMain/kotlin/app/privatepdf/ui/viewer/ViewerScreen.kt` | Bitmap page rendering with Compose scrolling and zoom buttons | Add a native iOS viewer through an app wrapper in Phase 2; retain the current viewer as fallback |
| `composeApp/src/commonMain/kotlin/app/privatepdf/data/PlatformServices.kt` | Application-wide platform contract | Adapt document operations to the library; do not move the entire contract |
| `composeApp/src/commonMain/kotlin/app/privatepdf/data/model/PdfDocument.kt` | App and document models | Introduce library-owned flow models and map them at the app boundary |
| `composeApp/src/androidMain/kotlin/app/privatepdf/data/AndroidPlatformServices.kt` | SAF, FileProvider, ML Kit scanning, and Android sharing | Migrate only in the later multiplatform phase |
| Desktop platform services | Swing import/export and image import | Migrate only in the later multiplatform phase |
| `.github/workflows/ci.yml` | Desktop, Android, and macOS/iOS verification | Add module compilation, tests, linking, and sample-app verification |

### Current iOS Issues to Fix During Extraction

The extraction must not blindly preserve these implementation details:

- `IOSPresentation.rootViewController` is global mutable state and is not guaranteed to be the topmost presented controller.
- Some presentation calls are not consistently confined to the main thread.
- Delegate retention and coroutine cancellation can leave a presented controller or continuation unresolved.
- Sharing currently returns immediately after presentation rather than waiting for the share controller's completion.
- Temporary export files have no defined cleanup policy.
- Picker file reading should not perform potentially slow I/O on the main thread.
- iPad popover presentation needs an explicit source view or bar button item and a valid source rectangle.

These are library correctness requirements, not optional polish.

---

## 4. Module and Target Strategy

### Initial Target: iOS Only

Phases 0 through 3 will create an iOS-only KMP module with:

- `iosArm64`
- `iosX64`
- `iosSimulatorArm64`

PwarPdf will consume it from `composeApp/src/iosMain`, not from `commonMain`.

This avoids placeholder Android and Desktop implementations and allows the iOS library to be useful and publishable without pretending to be multiplatform.

### Later Multiplatform API

A later phase may add:

- `androidTarget`
- `jvm("desktop")`
- A stable `commonMain` API
- Real Android and Desktop implementations

Only after those targets exist should `composeApp/src/commonMain` depend on the module. Until then, PwarPdf will call the library through small `iosMain` wrappers and existing `expect`/`actual` boundaries.

### Dependency Rules

- The module may depend on Compose runtime, Foundation, and UI.
- The module may use Kotlin/Native platform frameworks such as UIKit, PDFKit, VisionKit, Foundation, and UniformTypeIdentifiers.
- The module must not import `app.privatepdf.data`, app screens, app repositories, or app billing.
- App-specific models must be mapped by adapters in `composeApp`.
- The app remains responsible for embedding the final `ComposeApp.framework`.
- The library produces KMP libraries and Klibs; it does not replace the app's Xcode project or framework embedding.

---

## 5. Proposed Module Layout

```text
PwarPdf/
├── composeApp/
├── document-kit/
│   ├── build.gradle.kts
│   ├── README.md
│   ├── CHANGELOG.md
│   └── src/
│       ├── commonMain/
│       │   └── kotlin/app/privatepdf/dockit/
│       │       ├── model/
│       │       ├── flows/
│       │       ├── presentation/
│       │       ├── pdf/
│       │       └── text/
│       ├── iosMain/
│       │   └── kotlin/app/privatepdf/dockit/
│       │       ├── flows/
│       │       ├── presentation/
│       │       ├── pdf/
│       │       └── text/
│       ├── commonTest/
│       └── iosTest/
├── iosApp/
├── docs/
│   └── DOCUMENT_KIT_PLAN.md
└── .github/workflows/ci.yml
```

Later multiplatform work may add `androidMain`, `desktopMain`, `androidUnitTest`, and `desktopTest` without changing the module's dependency direction.

---

## 6. Public API Direction

The exact names are provisional during the 0.x series. The API should favor explicit state and explicit hosts over global singletons.

### Document Models

Library-owned models should cover only reusable concepts:

- `DocumentFile`: name, MIME type or uniform type, byte content or local file reference.
- `DocumentType`: PDF, image, or another explicitly supported type.
- `ScannedPage`: image data, page index, and optional metadata.
- `DocumentSource`: local file or local bytes for viewer input.
- Sealed success, cancellation, and failure results for new flow APIs.

Remote URLs are intentionally excluded from the initial `DocumentSource` API.

### Document Flows

A conceptual API:

```kotlin
interface DocumentFlows {
    suspend fun pickDocuments(
        types: Set<DocumentType>,
        allowMultiple: Boolean,
    ): DocumentFlowResult<List<DocumentFile>>

    suspend fun exportDocument(file: DocumentFile): DocumentFlowResult<Unit>

    suspend fun shareDocument(file: DocumentFile): DocumentFlowResult<Unit>

    suspend fun scanDocuments(): DocumentFlowResult<List<ScannedPage>>
}
```

PwarPdf adapters may temporarily map cancellation to its existing empty-list or `ExportResult` behavior. New consumers should receive explicit cancellation and failure results.

### Native PDF Viewer

A conceptual API:

```kotlin
@Composable
fun NativePdfView(
    source: DocumentSource,
    state: PdfViewState,
    modifier: Modifier = Modifier,
    onPageChanged: (Int) -> Unit = {},
    onError: (Throwable) -> Unit = {},
)
```

`PdfViewState` should explicitly represent:

- Current zero-based page index.
- Password for protected documents.
- Single-page or continuous display.
- Vertical or horizontal scrolling.
- Automatic scaling or explicit zoom.
- Loading and error state where appropriate.

Initial viewer capabilities:

- Local PDF files and local byte content.
- Password unlocking.
- Page navigation and page-change callbacks.
- Native zooming and scrolling.
- Single-page and continuous modes where PDFKit supports them.
- Light and dark mode.
- Accessibility through the native viewer.
- Explicit error reporting.

Initial viewer non-goals:

- Annotation editing.
- Signature placement.
- Redaction editing.
- Form filling.
- OCR.
- Remote document loading.

Annotation coordinate conversion must be designed and tested before signing or redaction moves onto the native viewer.

### Native Text Input

Planned components:

- `NativeTextField` for single-line, search, and secure input.
- `NativeTextEditor` for multiline input.

Parameters should cover value, focus, enabled state, placeholder, keyboard type, secure entry, autocorrection, submit action, and focus callbacks.

The implementation must prevent Compose-to-UIKit-to-Compose update loops and must handle first-responder changes, keyboard avoidance, Dynamic Type, and VoiceOver.

---

## 7. Presentation and Lifecycle Architecture

### Explicit Presentation Host

Replace the public use of global `IOSPresentation` state with an explicit host.

The host must:

- Be supplied by the application or through a CompositionLocal at the Compose root.
- Resolve the current topmost suitable `UIViewController` at presentation time.
- Confine UIKit presentation to the main thread.
- Support iPad popover source configuration.
- Reject presentation when no valid host is attached.

`MainViewController.kt` should install or provide this host during app integration. The library must not require consumers to use PwarPdf's `MainViewController`.

### Delegate and Continuation Rules

Every delegate-based flow must follow these rules:

1. Retain the delegate for exactly as long as the native controller needs it.
2. Complete the continuation exactly once.
3. Make cancellation idempotent.
4. Dismiss the native controller when the calling coroutine is cancelled, when appropriate.
5. Release the delegate after success, failure, cancellation, or reset.
6. Clear references in `UIKitView` reset and disposal callbacks where applicable.
7. Never resume a cancelled continuation.
8. Serialize conflicting presentations or reject concurrent requests explicitly.

### File and Memory Rules

- Perform file reading and writing off the main thread.
- Prefer file-backed document sources for large PDFs.
- Treat byte-array sources as convenient for small documents, with documented memory limitations.
- Use unique temporary filenames.
- Clean temporary export and share files after completion, cancellation, or failure.
- Use read-only URI or file grants where the platform supports them.
- Never add network permission or remote loading as a side effect of the library.

---

## 8. Phased Implementation

### Phase 0: Module Skeleton

Tasks:

- Create `:document-kit` with the package and iOS targets listed above.
- Add Compose runtime, Foundation, and UI dependencies only where needed.
- Add module README, changelog, license reference, and explicit API settings.
- Include the module in `settings.gradle.kts` when its first source file is added.
- Add iOS module compilation to CI and retain the existing app link jobs as regression checks.
- Do not change PwarPdf behavior in this phase.

Acceptance criteria:

- All three iOS targets compile on macOS CI.
- The existing PwarPdf iOS framework and Xcode builds still succeed.
- No app code depends on the module yet.

### Phase 1: Extract Document Flows

Tasks:

- Move iOS document/image picking, export, sharing, and scanning behind the library API.
- Introduce the explicit presentation host.
- Add app adapters so existing `PlatformActions` behavior remains available.
- Keep billing, external links, app paths, and dependency creation in PwarPdf.
- Fix main-thread, cancellation, delegate-retention, and temporary-file issues during the move.
- Add tests for result mapping and cancellation semantics.

Acceptance criteria:

- Pick success, pick cancellation, export success, export cancellation, share completion, scan success, scan cancellation, and scan failure all terminate correctly.
- Repeated cancellation does not crash or leak a delegate.
- A second presentation request cannot corrupt the first request's state.
- iPad sharing does not crash due to a missing popover source.
- Temporary files are removed according to the documented policy.
- Existing PwarPdf iOS builds and manual flows still work.

### Phase 2: Read-Only Native PDF Viewer

Tasks:

- Implement `NativePdfView` using PDFKit `PDFView` hosted by `UIKitView`.
- Support local file and local data sources.
- Add page state, password handling, zoom, display mode, and page callbacks.
- Create an app-specific iOS wrapper around the existing viewer contract.
- Keep the current bitmap viewer as a fallback and comparison implementation.
- Test page deep links and protected documents.
- Measure memory and rendering behavior with large documents.

Acceptance criteria:

- Page navigation works in both directions and through deep links.
- Correct and incorrect password behavior is explicit.
- Rotation and size changes do not break page state.
- Native scrolling and zooming work without Compose touch conflicts.
- VoiceOver can traverse the native viewer.
- No document data leaves the device.
- The existing viewer remains available if the native viewer fails or is disabled.

### Phase 3: Native Text Input

Tasks:

- Implement single-line and multiline UIKit text wrappers.
- Add secure entry for the existing document-password use case.
- Add search-field behavior for the existing viewer search use case.
- Manage focus, first responder, delegates, and state updates.
- Test keyboard and accessibility behavior.

Acceptance criteria:

- External state changes update UIKit without loops.
- UIKit edits update Compose exactly once per change.
- Focus loss and keyboard dismissal behave predictably.
- Secure text is not logged or included in error messages.
- Dynamic Type and VoiceOver remain usable.

### Phase 4: Optional Multiplatform Consolidation

This phase is not required for an iOS-only 0.x release.

Tasks:

- Add Android and Desktop targets.
- Move reusable document flow models into `commonMain`.
- Migrate Android SAF, sharing, and scanning behavior without losing current permissions or FileProvider grants.
- Migrate Desktop import/export and image-import fallbacks.
- Add real Android and Desktop viewer backends or explicitly document unsupported operations.
- Only then move the PwarPdf dependency from `iosMain` to `commonMain` where appropriate.

Android sharing must use a configurable FileProvider authority and read-only grants. Desktop scanning must remain image import unless a real camera backend is added.

Acceptance criteria:

- Every promised target has a real implementation and tests.
- No target uses a silent no-op stub.
- PwarPdf's Android permission checks still pass.
- Desktop tests and packaging still pass.

### Phase 5: External Dogfood and API Hardening

Tasks:

- Publish an experimental 0.x artifact only after separate release approval.
- Ask at least one external CMP project to integrate the library.
- Record integration problems and API confusion.
- Stabilize naming, cancellation, error handling, and supported-version policies.
- Add binary compatibility validation for the public API.
- Complete the module README, sample app, changelog, and migration guide.

### Phase 6: Standalone 1.0 Release

A separate decision and release workflow are required. No publishing credentials or automatic deployment are authorized by this plan.

1.0 requires:

- PwarPdf uses the released API successfully.
- At least one external project has evaluated it.
- The promised platform matrix is accurate.
- CI covers every promised target.
- Public API compatibility checks are enabled.
- Documentation includes installation, usage, limitations, privacy, and troubleshooting.
- Maven Central coordinates, versioning, signing, and release ownership are decided.

---

## 9. PwarPdf Integration Plan

1. Add `:document-kit` to `settings.gradle.kts` when the module is created.
2. Add the dependency initially to `composeApp`'s `iosMain` source set only.
3. Replace iOS document-flow internals with library calls through adapters.
4. Provide the presentation host from the existing iOS Compose entry point.
5. Wrap `NativePdfView` in an app-owned iOS viewer actual so `ViewerScreen.kt` remains shared.
6. Retain the existing bitmap viewer until the native viewer passes the verification matrix.
7. Migrate text input only after secure-entry and search behavior are verified.
8. Do not move app models wholesale. Map between app and library models at the boundary.
9. Do not move `IOSPdfEngine`, OCR, billing, StoreKit, repository, or settings code into the module.

---

## 10. Verification Matrix

### Automated Tests

- Common model and state tests.
- Result mapping and cancellation tests with fake hosts.
- Delegate retention and exactly-once completion tests where practical.
- PDF viewer state tests for page bounds, passwords, and display modes.
- Temporary-file cleanup tests.
- Public API compatibility checks before 1.0.
- Existing PwarPdf common, Desktop, and Android tests must remain green.

### iOS Simulator and Real-Device Checks

- Present from the topmost controller, including after another modal is visible.
- Rotate during picking, sharing, scanning, and viewing.
- Test iPad popover presentation.
- Test scanner success, cancel, and failure.
- Test share completion and cancellation.
- Test protected PDFs with correct and incorrect passwords.
- Test page deep links and large documents.
- Test light mode, dark mode, Dynamic Type, and VoiceOver.
- Test keyboard focus and secure text entry.
- Test coroutine cancellation at each stage.
- Verify temporary files are cleaned up.
- Verify no network requests or document uploads occur.

### CI Changes

- Add `:document-kit` iOS compilation to the existing macOS job.
- Link the module into the existing PwarPdf iOS framework.
- Build the existing Xcode app against the module.
- Add module tests when the test targets are introduced.
- Add Android and Desktop jobs only when those targets are added.
- Keep publishing disabled in ordinary CI.

---

## 11. Risks and Mitigations

| Risk | Mitigation |
| --- | --- |
| Library work delays PwarPdf | Extract existing flows first and keep every phase independently shippable |
| Scope becomes a full UIKit framework | Reject non-document components unless a separate plan approves them |
| Native interop leaks or crashes | Require explicit host, delegate, cancellation, and cleanup rules |
| Viewer gesture conflicts | Test native scrolling and zooming on real devices before replacing the fallback |
| Annotation coordinates are wrong | Keep signing and redaction on the current path until coordinate tests exist |
| Large PDFs consume excessive memory | Prefer file-backed sources and document byte-array limits |
| Target support is overstated | Start iOS-only and add other targets only with real implementations |
| Apple or CMP updates break wrappers | Pin supported versions, run macOS CI, and maintain a changelog |
| Too little external demand | Require external dogfood before calling the project 1.0 |
| Publishing distracts from app delivery | Separate implementation approval from publishing approval |

---

## 12. Ordered Implementation Backlog

- [ ] Create the `:document-kit` module and iOS target skeleton.
- [ ] Add module compilation to macOS CI and retain app link checks.
- [ ] Define library document models and flow results.
- [ ] Replace global presentation with an explicit host.
- [ ] Extract iOS document and image picking.
- [ ] Extract iOS export and sharing with completion and cleanup handling.
- [ ] Extract VisionKit scanning with cancellation handling.
- [ ] Adapt existing PwarPdf `PlatformActions` to the library.
- [ ] Verify all existing iOS document flows.
- [ ] Implement the read-only PDFKit viewer.
- [ ] Integrate the viewer behind an app-owned iOS wrapper.
- [ ] Complete the viewer device and accessibility matrix.
- [ ] Implement native single-line and multiline text input.
- [ ] Migrate password and search input only after verification.
- [ ] Write module usage and troubleshooting documentation.
- [ ] Obtain external dogfood feedback.
- [ ] Decide whether to add Android and Desktop targets.
- [ ] Decide separately on experimental publication and later 1.0 release.

---

## 13. Decisions Deferred Until Publication

These decisions do not block Phases 0 through 3:

- Final library name.
- Maven Central group and artifact coordinates.
- Minimum supported iOS and CMP versions for publication.
- Whether Android and Desktop belong in the first published artifact.
- Annotation and form-editing scope.
- Release signing and credential ownership.
- Long-term maintainer and contribution policy.

The implementation should record these decisions in this document and in `PLAN.md` when they are made.
