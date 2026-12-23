# PwarPdf

**Private, local-first, open-source PDF utility for iOS and Android.**

Your documents never leave your device. No accounts. No cloud. No tracking.

Built with [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/) — one Kotlin codebase for iOS, Android, and Desktop.

## Features

- 📄 **Scan** — Document scanning with auto edge detection
- 🔗 **Merge** — Combine multiple PDFs into one
- ✂️ **Split** — Extract pages into separate files
- 🗜️ **Compress** — Reduce PDF file size
- 🔄 **Convert** — PDF to Word, JPG, PNG and back
- ✍️ **Sign & Fill** — Add signatures and fill forms
- 🔐 **Protect** — Password and encrypt PDFs
- ▮ **Redact** — Permanently remove sensitive information
- 📐 **Organize** — Rotate, reorder, delete pages

## Privacy

- All processing happens **on-device**
- **No network permission** requested
- **No analytics** or crash reporting
- **Open source** (Apache 2.0) — audit the code yourself

## Tech Stack

| Layer | Technology |
|-------|-----------|
| UI Framework | Compose Multiplatform 1.8+ |
| Language | Kotlin 2.1+ |
| iOS Adaptive UI | [compose-cupertino](https://github.com/alexzhirkevich/compose-cupertino) |
| PDF Rendering | [pdfmp](https://github.com/dshatz/pdfmp) (libpdfium) |
| Navigation | Jetpack Navigation Compose |
| License | Apache 2.0 |

## Project Structure

```
PwarPdf/
├── composeApp/
│   └── src/
│       ├── commonMain/          # Shared Kotlin code
│       │   └── kotlin/app/privatepdf/
│       │       ├── App.kt
│       │       ├── theme/        # Adaptive color system
│       │       ├── ui/           # Screens (home, tools, viewer, scan)
│       │       ├── data/         # Repository interface & models
│       │       └── navigation/   # Nav graph
│       ├── androidMain/          # Android entry point
│       ├── iosMain/              # iOS entry point
│       └── desktopMain/          # Desktop entry point
├── gradle/
│   └── libs.versions.toml       # Dependency versions
└── iosApp/                       # Xcode project (to be generated)
```

## Getting Started

### Prerequisites

- JDK 17+
- Android Studio (for Android target)
- Xcode 16+ (for iOS target, macOS only)

### Build

```bash
# Android
./gradlew :composeApp:assembleDebug

# Desktop
./gradlew :composeApp:run

# iOS (macOS only)
./gradlew :composeApp:linkDebugFrameworkIosArm64
```

## Roadmap

- [x] Project scaffold & navigation
- [x] Home screen with file library UI
- [x] Tools grid screen
- [ ] PDF viewer with annotation toolbar
- [ ] Document scanning (camera + edge detection)
- [ ] Platform-specific PdfRepository implementations
- [ ] Merge / Split / Compress implementations
- [ ] Cupertino adaptive theme for iOS
- [ ] Sign & Fill workflow
- [ ] Protect / Encrypt implementation
- [ ] App Store & Google Play release

## License

Apache License 2.0 — see [LICENSE](LICENSE) for details.
