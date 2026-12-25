# PwarPdf

**Private, local-first PDF tools for Android, iOS, and Desktop.**

PwarPdf processes documents on the current device. It has no accounts, cloud sync, analytics, or document-upload service. Sharing and export happen only when you choose them.

Built with Kotlin and Compose Multiplatform, with native PDF, scanning, OCR, sharing, and billing integrations where required.

## Features

- Document import, multi-page scanning, image-to-PDF conversion, and scan filters
- On-device OCR fallback for pages without embedded text
- Merge, split, compress, and PDF-to-Word/JPG/PNG conversion
- Signatures and AcroForm filling
- Real PDF password protection and encryption
- Permanent redaction by rasterizing affected pages, removing covered content rather than hiding it with a reversible overlay
- Page rotation, reordering, and deletion
- Password-aware page rendering, zooming, navigation, and in-document search
- Local library persistence, favorites, folders, filtering, full-text search, and page deep links
- Native export/share sheets, cache measurement and clearing, and CSV library export
- Adaptive Material/Cupertino UI, dark mode, onboarding, and three-page first-run flow
- Google Play Billing and StoreKit purchase/restore flows for the `pwarpdf_pro` product

## Platform implementation

| Platform | PDF engine | Scanning and OCR | Native services |
| --- | --- | --- | --- |
| Android | PDFBox-Android | ML Kit document scanner and text recognition | SAF, FileProvider, Play Billing |
| iOS | PDFKit | VisionKit document camera and Vision text recognition | UIKit pickers/sharing, StoreKit |
| Desktop | Apache PDFBox | Bundled Tesseract OCR, English language data | Swing file pickers, desktop export/open |

Desktop scanning imports existing PNG/JPEG images; live camera capture is provided on Android and iOS. Desktop OCR language data is bundled, so recognition also works offline.

## Privacy and security

- All PDF processing and OCR run locally. No document contents are sent to a server.
- The Android manifest does not request `android.permission.INTERNET`; dependency-contributed Internet/network-state permissions are removed during manifest merging, and CI checks the final APK. Camera access is only for scanning.
- Android backup and cleartext traffic are disabled.
- No analytics, crash reporting, advertising, or cloud synchronization is included.
- Redaction flattens affected pages into images so covered text is no longer present in the output.
- Password protection uses the platform PDF engine's real encryption support.
- Store purchases use the platform billing provider; billing does not include document contents.

## Project structure

```text
PwarPdf/
├── composeApp/
│   └── src/
│       ├── commonMain/       # Shared UI, navigation, models, repository, settings
│       ├── commonTest/       # Cross-platform parsing tests
│       ├── androidMain/      # PDFBox-Android, ML Kit, SAF, Play Billing
│       ├── iosMain/          # PDFKit, Vision/VisionKit, UIKit, StoreKit
│       ├── desktopMain/      # PDFBox, Tesseract OCR, Swing/Desktop integration
│       └── desktopTest/      # Real-file engine, repository, OCR, and storage tests
├── iosApp/                   # SwiftUI entry point and shared Xcode scheme
├── gradle/                   # Version catalog and Gradle wrapper
├── docs/ARCHITECTURE.md      # Current implementation architecture
├── docs/DOCUMENT_KIT_PLAN.md # Proposed document component library
└── .github/workflows/ci.yml  # Desktop, Android, and macOS/iOS CI
```

## Getting started

### Prerequisites

- JDK 17
- Android SDK 35 and build-tools 35.0.0 for Android
- Xcode 16 on an Intel or Apple-Silicon Mac (`iosX64` and `iosSimulatorArm64`, respectively)
- iOS 16 or newer for VisionKit document scanning

### Android

```bash
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:testDebugUnitTest :composeApp:lintDebug
```

### Desktop

```bash
./gradlew :composeApp:run
./gradlew :composeApp:desktopTest
./gradlew :composeApp:packageDistributionForCurrentOS
```

### iOS

Open `iosApp/iosApp.xcodeproj` in Xcode and run the shared `iosApp` scheme. The first build phase invokes the Gradle wrapper to build the correct framework for the active SDK, and the final phase embeds `ComposeApp.framework`.

The equivalent command-line build is:

```bash
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
xcodebuild \
  -project iosApp/iosApp.xcodeproj \
  -scheme iosApp \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  SKIP_KOTLIN_BUILD=YES \
  CODE_SIGNING_ALLOWED=NO \
  build
```

On an Intel Mac, replace `IosSimulatorArm64` with `IosX64` in the Gradle command. The Xcode build phase selects the correct simulator framework automatically on both architectures.

Device and App Store builds require your normal Apple signing configuration. Store purchases also require `pwarpdf_pro` to be configured in App Store Connect or Google Play Console.

## Verification and CI

The CI workflow runs three independent jobs:

- Ubuntu: real-file Desktop tests and native package generation
- Ubuntu: Android debug assembly, unit tests, and lint
- Intel macOS: iOS target compilation, device/simulator framework linking, and unsigned Xcode builds

No CI job publishes artifacts, deploys the app, or requires signing secrets.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for implementation details, [docs/PLAN.md](docs/PLAN.md) for the original product decision log, and [docs/DOCUMENT_KIT_PLAN.md](docs/DOCUMENT_KIT_PLAN.md) for the proposed standalone document-component module.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
