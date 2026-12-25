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
