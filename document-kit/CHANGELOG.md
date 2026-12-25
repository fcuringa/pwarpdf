# Changelog

All notable changes to PwarDocKit are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Initial module skeleton with iOS targets (`iosArm64`, `iosX64`, `iosSimulatorArm64`).
- Core document models: `DocumentFile`, `DocumentType`, `ScannedPage`, `DocumentSource`.
- `DocumentFlowResult` sealed type for explicit success, cancellation, and failure results.
- `DocumentFlows` interface defining pick, export, share, and scan operations.
- `PresentationHost` contract for explicit presentation architecture.
- `PdfViewState` for native PDF viewer configuration.
- `IOSPresentationHost` — explicit presentation host with topmost controller resolution, main-thread confinement, and iPad popover support.
- `IOSDocumentFlows` — iOS implementation of document flows using UIKit, PDFKit, and VisionKit:
  - Document/image picking via `UIDocumentPickerViewController`
  - Document export via `UIDocumentPickerViewController`
  - Native sharing via `UIActivityViewController` with completion handling
  - Document scanning via `VNDocumentCameraViewController`
  - Proper delegate retention and exactly-once completion
  - Coroutine cancellation dismisses presented controllers
  - Temporary file cleanup after export/share
  - Off-main-thread file I/O for picker and scanner results
- Unit tests for document models, flow results, and PDF view state.
