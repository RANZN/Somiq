# Somiq

**Somiq** is a social and messaging application built with **Kotlin Multiplatform** and **Compose Multiplatform**, targeting **Android**, **Desktop (JVM)**, and **iOS** using the [Kotlin Toolchain](https://kotlin-toolchain.org/dev/) (Amper).

---

## Tech Stack

- **Language & Build:** Kotlin (`2.4.21`), Amper (`project.yaml` / `module.yaml`), Kotlin Toolchain wrapper (`./kotlin`)
- **UI:** Compose Multiplatform, Material 3, Navigation 3 (`NavKey` + `NavDisplay`), Coil 3
- **Architecture:** MVI (`Contract`, `BaseViewModel`, `ScreenHost`, stateless `Screen`), Koin DI
- **Networking & Storage:** Ktor Client (with Bearer auth & mutex-guarded refresh), Kotlinx Serialization, DataStore Preferences, Room

---

## Project Structure

| Path | Description |
|------|-------------|
| [`core`](./core) | Shared infrastructure: Ktor HTTP clients, `safeApiCall`, token/device storage, `BaseViewModel`, `AppError`/`UiText`, `LocalSnackbar`/`collectEffects`, Coil `AppImageLoaderFactory`, `MediaPicker`, and common UI components. |
| [`feature/auth`](./feature/auth) | Unified phone → OTP onboarding, device-bound sessions, and profile completion with username availability checks and avatar upload. |
| [`feature/feed`](./feature/feed) | Cursor-paginated home feed, stories strip & story viewer, comments/likes bottom sheets, and `EntityStore`-backed cross-screen sync. |
| [`feature/content-creation`](./feature/content-creation) | Multi-image post creation, background `PostUploadManager`, post editing/deletion, and story creation. |
| [`feature/media-editor`](./feature/media-editor) | Nondestructive cross-platform image editor (crop/rotate/flip, filters, color adjustments, draw strokes, text overlays). |
| [`feature/profile`](./feature/profile) | Own and user profiles with parallel collection loading and live cache sync. |
| [`feature/media`](./feature/media) | Vertical reels feed. |
| [`feature/chat`](./feature/chat) | Chat list, conversation, voice call, and video call UI/navigation scaffolding. |
| [`shared`](./shared) | App shell (`App()`), theme, Navigation 3 graph & back-stack serialization, Koin module aggregation, Room DB, splash, home tabs, post detail, search, collections, and notifications. |
| [`androidApp`](./androidApp), [`desktopApp`](./desktopApp), [`iosApp`](./iosApp) | Thin platform entry points for Android, Desktop (JVM), and iOS. |

---

## Build, Run & Test

The `./kotlin` (macOS/Linux) and `kotlin.bat` (Windows) scripts download and run the pinned Kotlin Toolchain automatically.

- **Build all modules:** `./kotlin build`
- **Run Android app:** `./kotlin run -m androidApp`
- **Run Desktop app:** `./kotlin run -m desktopApp`
- **Run iOS app:** `./kotlin run -m iosApp`
- **Run tests:** `./kotlin test` (or target a module/platform, e.g. `./kotlin test -m auth -p jvm`)

---

## Documentation

- **[Architecture & New Feature Guide](./.docs/ARCHITECTURE.md)** — Module layout, MVI contracts, ViewModel `uiState` with Kotlin explicit backing fields, `ScreenHost`/`Screen` pattern, snackbars, error handling, Navigation 3, and DI.
- **[Features & Logic Catalog](./.docs/FEATURES.md)** — Feature-by-feature breakdown of implemented screens and underlying logic.
