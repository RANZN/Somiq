# Somiq — Architecture & New Feature Guide

This document is the reference blueprint for building and wiring features in **Somiq** (Kotlin Multiplatform + Compose Multiplatform + Amper). It defines module boundaries, MVI contracts, ViewModels using **Kotlin explicit backing fields**, `ScreenHost` / `Screen` separation, snackbars & common effects, error handling, Navigation 3, DI, networking, and image/media utilities.

> See also: [FEATURES.md](./FEATURES.md) for a catalog of all implemented features and their internal logic.

---

## 1. Module & Project Topology

Somiq uses **Amper** (`project.yaml` + per-module `module.yaml`, Kotlin `2.4.21`) targeting **JVM (Desktop)**, **Android**, and **iOS** (`iosArm64`, `iosSimulatorArm64`).

| Layer | Module(s) | Responsibility |
|-------|-----------|----------------|
| **Infrastructure / Core** | `core` | HTTP clients (`HttpClientFactory`, `safeApiCall`), token & device-ID storage (`TokenStorage`, `TokenProvider`, `TokenRefresher`, `AuthStateManager`, `DeviceIdProvider`), `BaseViewModel`, `BaseContract`, `collectEffects`, `LocalSnackbar`, `AppError` / `Failure` / `UiText`, `AppImageLoaderFactory`, `MediaPicker`, shared UI components (`CustomTextField`, `OnboardingButton`, `AppAsyncImage`), Compose resources (`com.ranjan.somiq.core.resources.Res`). |
| **Feature modules** | `feature/*` (`auth`, `feed`, `profile`, `chat`, `media`, `media-editor`, `content-creation`) | Feature-owned data, domain, MVI presentation (`*Contract`, `*ViewModel`, `*ScreenHost`, `*Screen`), and Koin module. |
| **App shell** | `shared` | Root `App()` composable, `MyApplicationTheme`, `AppNavigation` (Navigation 3), `RememberNavBackStack`, `DiModules` (`sharedModules`), Room `AppDatabase`, plus app-shell screens (`splash`, `app/home`, `app/postDetail`, `app/search`, `collections`, `notifications`). |
| **Platform entry points** | `androidApp`, `desktopApp`, `iosApp` | Thin platform launchers wiring Koin and `App()`. |

### Adding a New Feature Module

1. Create `feature/<name>/module.yaml`:
   ```yaml
   product:
     type: kmp/lib
     platforms: [ jvm, android, iosArm64, iosSimulatorArm64 ]

   dependencies:
     - //core
     - $compose.ui
     - $libs.runtime
     - $libs.foundation
     - $libs.material3
     - $libs.ui
     - $libs.ui.tooling.preview
     - $libs.material.icons.extended
     - $libs.androidx.lifecycle.viewmodelCompose
     - $libs.androidx.lifecycle.runtimeCompose
     - $libs.koin.compose.viewmodel
     - $libs.kotlinx.serialization.json
     - $libs.ktor.client.core
     - $libs.ktor.client.content.negotiation
     - $libs.ktor.serialization.kotlinx.json

   settings:
     compose: enabled
     kotlin:
       serialization: enabled
   ```
   *(Root `project.yaml` already includes `- feature/*`, so new folders under `feature/` are picked up automatically.)*
2. Add `- //feature/<name>` to `shared/module.yaml` dependencies.
3. Add the feature's Koin module to `sharedModules` in `shared/src/di/DiModules.kt`.

### Standard Feature Directory Layout

```text
feature/<name>/
├── module.yaml
├── src/
│   ├── data/
│   │   ├── model/         # @Serializable DTOs
│   │   ├── mapper/        # DTO <-> domain mappers
│   │   └── repository/    # RepositoryImpl using safeApiCall
│   ├── domain/
│   │   ├── model/         # Domain models
│   │   ├── repository/    # Repository interfaces
│   │   └── usecase/       # Single-purpose use cases
│   ├── ui/
│   │   └── <screen>/
│   │       ├── <Feature>Contract.kt
│   │       ├── <Feature>ViewModel.kt
│   │       ├── <Feature>ScreenHost.kt
│   │       ├── <Feature>Screen.kt
│   │       └── <Feature>ErrorMsg.kt   # Optional: form/field validation UiText mapping
│   └── di/
│       └── <Feature>Module.kt
└── test@jvm/              # JVM unit tests (Swing Main dispatcher available for ViewModel tests)
    └── <Feature>ViewModelTest.kt
```

---

## 2. Presentation Layer Pattern (MVI)

Every screen is split into **four** collaborating pieces:

1. **`<Feature>Contract.kt`** — Defines `ScreenError`, `UiState`, `Intent`, and `Effect`.
2. **`<Feature>ViewModel.kt`** — Extends `BaseViewModel<Intent, Effect>`, owns `uiState` via Kotlin explicit backing fields, processes `Intent`s, emits `Effect`s and snackbars.
3. **`<Feature>ScreenHost.kt`** — Connects Koin, lifecycle-aware state collection, `collectEffects` (navigation + snackbars), and optional `ScreenUiConfig` to the stateless screen.
4. **`<Feature>Screen.kt`** — Pure Compose UI taking `(uiState, onIntent, modifier)` with `@Preview`.

```text
User action ──► Screen ──(Intent)──► ScreenHost ──► ViewModel.handleIntent(intent)
                                                         │
                                    ┌────────────────────┴────────────────────┐
                                    ▼                                         ▼
                           uiState.update { ... }                   emitEffect(...) / showSnackbar(...)
                                    │                                         │
                                    ▼                                         ▼
                     collectAsStateWithLifecycle()                   viewModel.collectEffects { ... }
                                    │                                  ├── Screen Effect ──► Navigation / Host callback
                                    ▼                                  └── Common Effect ──► LocalSnackbar.current
                                 Screen
```

---

## 3. Contract Specification (`*Contract.kt`)

Group all screen types inside an `object <Feature>Contract`:

- **`ScreenError`** (`sealed class ScreenError : BaseScreenError`): Screen-specific fallback error cases implementing `fun toUiText(): UiText` (typically backed by `Res.string.*` from `com.ranjan.somiq.core.resources`).
- **`UiState`** (`@Stable` or `@Immutable` `data class`): Immutable UI snapshot with sensible defaults and derived computed properties (`val canSubmit get() = ...`).
- **`Intent`** (`sealed interface Intent : BaseUiIntent`): Every user action or lifecycle trigger (e.g., `Load`, `Refresh`, `Retry`, field changes, button clicks). Use `NoIntent` when a screen has no intents (e.g., `SplashViewModel`).
- **`Effect`** (`sealed interface Effect : BaseUiEffect`): One-shot side effects that must **not** live in `UiState` (navigation, closing a sheet/screen, returning a result).

### Template: `<Feature>Contract.kt`

```kotlin
package com.ranjan.somiq.<feature>.ui.<screen>

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.failed_generic

object ExampleContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadFailed : ScreenError()
        data object ActionFailed : ScreenError()

        override fun toUiText(): UiText = when (this) {
            LoadFailed -> UiText.Resource(Res.string.failed_generic)
            ActionFailed -> UiText.Resource(Res.string.failed_generic)
        }
    }

    @Stable
    data class UiState(
        val items: List<String> = emptyList(),
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val error: AppError? = null,
    ) {
        val showLoading: Boolean get() = isLoading && items.isEmpty()
        val showError: Boolean get() = error != null && items.isEmpty()
    }

    sealed interface Intent : BaseUiIntent {
        data object Load : Intent
        data object Refresh : Intent
        data object Retry : Intent
        data class OnItemClick(val id: String) : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data class NavigateToDetail(val id: String) : Effect
    }
}
```

---

## 4. ViewModel Specification (`*ViewModel.kt`)

### `BaseViewModel<I, E>` (`core/src/presentation/viewmodel/BaseViewModel.kt`)

`BaseViewModel<I : BaseUiIntent, E : BaseUiEffect>` is **stateless** and provides two buffered `Channel` flows:

| Member | Purpose |
|--------|---------|
| `val effect: Flow<E>` | Screen-specific one-shot effects emitted via `emitEffect(effect)`. |
| `val commonEffect: Flow<BaseUiEffect.Common>` | Shared cross-cutting effects (e.g., `ShowSnackbar`) emitted via `showSnackbar(...)`. |
| `fun handleIntent(intent: I)` | Public entry point passed to the UI (`viewModel::handleIntent`); delegates to `onIntent(intent)`. |
| `protected fun emitEffect(effect: E)` | Sends a screen-specific effect via `_effect.trySend(effect)`. |
| `protected fun showSnackbar(...)` | Overloads accepting `UiText` (with optional `actionLabel`, `withDismissAction`, `AppSnackbarDuration`), `AppError`, or `BaseScreenError`. |

### `uiState` via Kotlin Explicit Backing Fields

Somiq targets **Kotlin 2.4+** (`kotlin = "2.4.21"` in `libs.versions.toml`), where **explicit backing fields** are supported. **For all new ViewModels, declare `uiState` using an explicit backing field** instead of the legacy `_uiState` + `.asStateFlow()` pair:

```kotlin
val uiState: StateFlow<UiState>
    field = MutableStateFlow(UiState())
```

**Why use explicit backing fields:**
- Eliminates the redundant private `_uiState` property and `.asStateFlow()` wrapper allocation.
- Inside the ViewModel, `uiState` is automatically smart-typed to `MutableStateFlow<UiState>`, so `uiState.update { it.copy(...) }` and `uiState.value` work directly.
- Outside the ViewModel (`*ScreenHost`, tests), `uiState` is exposed strictly as read-only `StateFlow<UiState>`.

> **Note on existing code:** Older ViewModels written prior to the Kotlin 2.4 upgrade still use `private val _uiState = MutableStateFlow(...)` + `val uiState = _uiState.asStateFlow()`. Keep new ViewModels on explicit backing fields and migrate existing ones opportunistically when editing them.

### Template: `<Feature>ViewModel.kt`

```kotlin
package com.ranjan.somiq.<feature>.ui.<screen>

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.<feature>.ui.<screen>.ExampleContract.Effect
import com.ranjan.somiq.<feature>.ui.<screen>.ExampleContract.Intent
import com.ranjan.somiq.<feature>.ui.<screen>.ExampleContract.ScreenError
import com.ranjan.somiq.<feature>.ui.<screen>.ExampleContract.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ExampleViewModel(
    private val loadItemsUseCase: LoadItemsUseCase,
) : BaseViewModel<Intent, Effect>() {

    val uiState: StateFlow<UiState>
        field = MutableStateFlow(UiState())

    init {
        handleIntent(Intent.Load)
    }

    override fun onIntent(intent: Intent) {
        when (intent) {
            Intent.Load -> loadItems(isRefresh = false)
            Intent.Refresh -> loadItems(isRefresh = true)
            Intent.Retry -> loadItems(isRefresh = false)
            is Intent.OnItemClick -> emitEffect(Effect.NavigateToDetail(intent.id))
        }
    }

    private fun loadItems(isRefresh: Boolean) {
        viewModelScope.launch {
            uiState.update {
                if (isRefresh) it.copy(isRefreshing = true, error = null)
                else it.copy(isLoading = true, error = null)
            }
            loadItemsUseCase().fold(
                onSuccess = { items ->
                    uiState.update {
                        it.copy(items = items, isLoading = false, isRefreshing = false, error = null)
                    }
                },
                onFailure = { throwable ->
                    val appError = throwable.toAppError(
                        if (isRefresh) ScreenError.ActionFailed else ScreenError.LoadFailed
                    )
                    uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, error = appError)
                    }
                    if (isRefresh) showSnackbar(appError)
                },
            )
        }
    }
}
```

---

## 5. Host & Screen Specification (`*ScreenHost.kt` & `*Screen.kt`)

### `*ScreenHost.kt` Responsibilities
1. Obtain the ViewModel via `koinViewModel()` (or `koinViewModel { parametersOf(arg1, arg2) }` when navigation arguments are required).
2. Collect `uiState` lifecycle-safely with `collectAsStateWithLifecycle()`.
3. Collect both screen `Effect`s and common `ShowSnackbar` effects via `viewModel.collectEffects { effect -> ... }`.
4. If the screen lives as a tab inside `HomeScreen` (`HomeTab`), construct a `remember`ed `ScreenUiConfig(topBar = ..., fab = ...)` and push it to the parent via `LaunchedEffect(Unit) { onConfigureUi(config) }`.
5. Render `*Screen(uiState = uiState, onIntent = viewModel::handleIntent)`.

### `*Screen.kt` Responsibilities
1. Pure stateless `@Composable` accepting `(uiState: UiState, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier)`.
2. Never reference `ViewModel`, Koin, `NavBackStack`, or `SnackbarHostState` directly.
3. **No hardcoded UI strings:** Never hardcode user-visible strings (titles, labels, placeholders, buttons, content descriptions, error messages) directly in composables or contracts. Define them in `core/composeResources/values/strings.xml` and resolve via `stringResource(Res.string.*)` in composables or `UiText.Resource(Res.string.*)` in contracts/ViewModels.
4. Include a `@Preview` composable passing a sample `UiState()` and `{}` lambda.

### Template: `*ScreenHost.kt` & `*Screen.kt`

```kotlin
// ExampleScreenHost.kt
@Composable
fun ExampleScreenHost(
    argId: String,
    onNavigateToDetail: (String) -> Unit,
    onConfigureUi: ((ScreenUiConfig) -> Unit)? = null, // Only needed if hosted in HomeScreen tabs
) {
    val viewModel: ExampleViewModel = koinViewModel { parametersOf(argId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    viewModel.collectEffects { effect ->
        when (effect) {
            is Effect.NavigateToDetail -> onNavigateToDetail(effect.id)
        }
    }

    onConfigureUi?.let { configure ->
        val config = remember { ScreenUiConfig(topBar = { /* TopAppBar */ }) }
        LaunchedEffect(Unit) { configure(config) }
    }

    ExampleScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
    )
}

// ExampleScreen.kt
@Composable
fun ExampleScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        uiState.showLoading -> { /* CircularProgressIndicator */ }
        uiState.showError -> { /* Error view with uiState.error?.asString() and Intent.Retry */ }
        else -> { /* Content list / pull-to-refresh */ }
    }
}
```

---

## 6. Snackbar & Common Effect Handling

Snackbars work without passing `SnackbarHostState` or `Scaffold` down into feature screens or ViewModels:

1. **Global Provider (`shared/src/App.kt`)**
   - `App()` remembers a single `SnackbarHostState` and provides it via `CompositionLocalProvider(LocalSnackbar provides snackbarHostState, ...)`.
2. **Host Placement (`AppNavigation.kt` & `HomeScreen.kt`)**
   - `AppNavigation` renders `SnackbarHost(LocalSnackbar.current)` in its root `Scaffold` **except** when `HomeGraph` is on top (`showGlobalSnackbar = !backStack.isHomeOnTop()`).
   - When `HomeGraph` is on top, `HomeScreen` renders its own `SnackbarHost(LocalSnackbar.current)` inside `HomeScreen`'s `Scaffold` so snackbars appear cleanly above the bottom navigation bar instead of behind it.
3. **Automatic Collection (`core/src/presentation/util/CollectEffect.kt`)**
   - `viewModel.collectEffects { ... }` launches two `LaunchedEffect`s:
     - `effect.collect(onEffect)` for screen-specific navigation/UI effects.
     - `commonEffect.collect { ... }` which intercepts `BaseUiEffect.Common.ShowSnackbar`, dismisses any active snackbar (`snackbarHostState.currentSnackbarData?.dismiss()`), resolves `UiText.resolve()`, maps `AppSnackbarDuration` (`SHORT`, `LONG`, `INDEFINITE`), and calls `snackbarHostState.showSnackbar(...)`.
4. **Triggering from a ViewModel**
   - String resource or dynamic text: `showSnackbar(UiText.Resource(Res.string.some_msg))` or `showSnackbar(UiText.Dynamic("..."))`
   - From `Throwable` / `AppError`: `showSnackbar(throwable.toAppError(ScreenError.ActionFailed))`
   - From `ScreenError`: `showSnackbar(ScreenError.ValidationFailed)`
   - With action/duration: `showSnackbar(message = ..., actionLabel = "Retry", withDismissAction = true, duration = AppSnackbarDuration.LONG)`

---

## 7. Unified Error Handling

Somiq separates **network/infrastructure failures**, **screen-specific errors**, and **inline form validation errors**:

1. **Data Layer (`core/src/data/network/SafeApiCall.kt` & `HttpClientFactory.kt`)**
   - `HttpClientFactory.setupCommonPlugins()` maps transport/HTTP failures into `NetworkException` (`NoNetwork`, `Timeout`, `Generic`, `Unknown`) and `ApiException` (`Unauthorized`, `NotFound`, `ServerError`).
   - Repositories wrap calls in `safeApiCall(apiCall = { ... }, onSuccess = { ... })` (which runs on `Dispatchers.IO`, preserves `CancellationException`, and returns `Result<T>`).
2. **Domain / Presentation Mapping (`core/src/presentation/error/`)**
   - `Throwable.toFailure()` converts `NetworkException` / `ApiException` into domain `Failure` (`NoInternet`, `RequestTimedOut`, `Unauthorized`, `NotFound`, `ServerError`, `Unknown`).
   - `Throwable.toAppError(fallback: BaseScreenError)` returns:
     - `AppError.Infrastructure(failure)` for known infrastructure failures (`Failure.toUiText()` maps to localized strings like `error_no_internet`, `error_unauthorized`, etc.).
     - `AppError.Custom(fallback)` when `Failure.Unknown`, using the screen's `ScreenError.toUiText()`.
3. **Rendering in UI**
   - Transient failures (e.g., refresh, like/bookmark/delete failure): `showSnackbar(appError)`.
   - Blocking initial-load failures: store `error = appError` in `UiState` and display `error.asString()` with an `Intent.Retry` action.
   - Multi-field form validation (e.g., `CompleteProfileContract`): define a nested `UiState.Error` sealed hierarchy with an extension `<Feature>ErrorMsg.kt` (`fun UiState.Error.getMessage(): UiText`) so individual inputs highlight with `isError` + `errorMessage` and `showSnackbar(...)` can announce the first error.

---

## 8. Navigation 3 Wiring (`shared/src/navigation/`)

Somiq uses **Jetpack / JetBrains Navigation 3** (`NavKey`, `NavBackStack<NavKey>`, `NavDisplay`, `entryProvider`) with polymorphic kotlinx serialization for KMP saved-state support.

To add a new screen route:
1. **Declare Key** in `shared/src/navigation/NavDestinations.kt`:
   ```kotlin
   @Serializable
   data class ExampleDetail(val id: String) : AppNavGraph
   ```
   *(Use `data object` if no arguments.)*
2. **Register Serializer** in `shared/src/navigation/RememberNavBackStack.kt`:
   Add `subclass(ExampleDetail::class, ExampleDetail.serializer())` inside `authNavKeys()` or `homeNavKeys()`.
3. **Register Entry** in `AuthNavEntries.kt`, `HomeNavEntries.kt`, or `SettingsEntries.kt`:
   ```kotlin
   entry<ExampleDetail> { key: ExampleDetail ->
       ExampleScreenHost(
           argId = key.id,
           onNavigateToDetail = { nextId -> backStack.add(ExampleDetail(nextId)) },
       )
   }
   ```
   - Use `backStack.clear(); backStack.add(HomeGraph)` when replacing the root flow (e.g., login/logout).
   - Use `backStack.removeLastOrNull()` for back navigation.

---

## 9. Dependency Injection (Koin)

- **Core (`core/src/di/NetworkModule.kt`)**:
  - `CoroutineScope`: app-wide `CoroutineScope(SupervisorJob() + Dispatchers.Default)` for background services (e.g., `PostUploadManager`).
  - `HttpClient(NonAuthClient)`: non-authenticated client for login/OTP/signup/token refresh.
  - `HttpClient` (default): authenticated client with Bearer auth + `Mutex`-guarded `TokenRefresher`.
  - `HttpClient(ImageClient)`: raw client for Coil image loading without JSON plugins/auth/API validators.
  - `AppImageLoaderFactory`: singleton building and caching the Coil `ImageLoader` (`25%` memory cache, `200 MB` disk cache, `250 ms` crossfade), exposed in Compose via `LocalAppImageLoader`.
- **Feature Module (`feature/<name>/src/di/<Feature>Module.kt`)**:
  ```kotlin
  val exampleModule = module {
      factory<ExampleRepository> { ExampleRepositoryImpl(get()) }
      factoryOf(::LoadItemsUseCase)
      viewModelOf(::ExampleViewModel)
  }
  ```
- **App Registration (`shared/src/di/DiModules.kt`)**:
  Append `exampleModule` to `sharedModules`.

---

## 10. Networking, Images & Platform Utilities

- **Relative API Paths**: `HttpClientFactory` configures `defaultRequest` with `BASE_URL` (`core/src/consts/Constants.kt`) over HTTPS. Repositories pass relative paths such as `httpClient.get("v1/posts")` or `nonAuthHttpClient.post("auth/verify-otp")`.
- **Normalized State & Cross-Screen Sync (`EntityStore` & `CachePolicy`)**:
  - `core/src/domain/sync/EntityStore.kt` provides a generic normalized `(ID -> Entity)` + ordered-collection store with TTL checks (`getOrFetch`, `getListOrFetch`) and race-free layered `PendingMutation<T>` optimistic transactions (`runOptimistic`).
  - `core/src/domain/sync/CachePolicy.kt` (`CacheOnly`, `CacheFirst(maxAge)`, `NetworkOnly`) lets repositories reuse fresh cached data on new loads and reserve network fetches for stale or explicit refresh flows.
  - Singleton repositories (`FeedRepositoryImpl`, `CommentRepositoryImpl`) own `EntityStore` instances directly and expose `Flow` / `EntityEvent` streams through use cases (`GetPostUseCase`, `GetPostsByUserUseCase`, `GetBookmarkedPostsUseCase`, `GetCommentsUseCase`) so optimistic updates and server confirmations stay synced across screens with zero wrapper boilerplate.
- **Image Rendering**: Use `AppAsyncImage` (`core/src/presentation/component/AppAsyncImage.kt`) with `ImageUrlUtils` normalization rather than raw `AsyncImage`.
- **Media Picking & Uploads**: Inject `MediaPicker` (`core/src/platform/MediaPicker.kt`) into ViewModels, read bytes with `readUriToBytes(uri)`, and generate upload filenames/MIME metadata via `buildUploadFileName`, `inferImageContentType`, `inferImageExtension`, and `mimeTypeForImageExtension` (`core/src/util/MediaMimeUtils.kt`).

---

## 11. SOLID Principles, Clean Architecture & Zero-Hardcoded-Text Verification

Every PR and feature change **must** be verified against the following architectural invariants before completion.

### 11.1 Clean Architecture Layering & Dependency Rule

Dependencies must point **inward** toward `domain`:

```text
ui (*Contract, *ViewModel, *ScreenHost, *Screen) ──► domain (models, repository interfaces, use cases)
                                                          ▲
data (DTOs, mappers, local/remote sources, RepositoryImpl)┘
```

- **Strict Layer Boundaries:**
  - `ui/` **must never** import `data.*` DTOs, Ktor (`io.ktor.*`), or Room (`androidx.room.*`) types, and **must never** inject `*Repository` or `*DataSource` directly — ViewModels inject domain `*UseCase`s and `:core` interfaces (`AuthStateManager`, `MediaPicker`, `PostUploadService`).
  - `domain/` **must be** pure Kotlin + Coroutines (no Compose, no Ktor, no Room). Domain models are distinct from `@Serializable` network DTOs and `@Entity` database models, with explicit `mapper/` conversions in `data/`.
  - `data/` implements `domain/repository/*` interfaces, owns DTOs, Room/local sources (`*LocalDataSource`), WebSocket clients, and `EntityStore` / `safeApiCall`.
  - **Module Isolation:** `feature/*` modules depend **only** on `//core`, never on another `feature/*` or `//shared`. Cross-feature wiring happens solely in `shared`.

### 11.2 SOLID Principles Verification

| Principle | How Somiq Enforces It | What to Reject in Review |
|-----------|----------------------|--------------------------|
| **S — Single Responsibility** | One `UseCase` per business operation, one `ScreenHost` (wiring), one stateless `Screen` (rendering), one `ViewModel` per route, separate `ChatWebSocketClient` / `LocalDataSource` / `RepositoryImpl`. | God ViewModels doing HTTP/JSON/SQL directly, or `Screen` composables running business logic or Koin lookups. |
| **O — Open/Closed** | Behavior extends via sealed `Intent`, `Effect`, `ScreenError`, `CachePolicy`, and `EntityStore` `PendingMutation` transforms rather than editing shared core branches. | Adding feature-specific `if/when` special cases inside `:core` (`SafeApiCall`, `EntityStore`, `BaseViewModel`). |
| **L — Liskov Substitution** | Any `Repository`, `*LocalDataSource`, or `WebSocketClient` interface can be substituted with a `Fake*` / `InMemory*` implementation in unit tests without altering caller invariants. | Implementations throwing `NotImplementedError` for interface methods or tightening preconditions on overrides. |
| **I — Interface Segregation** | Small, feature-scoped interfaces (`ChatRepository`, `ChatLocalDataSource`, `ChatWebSocketClient`, `MediaPicker`, `TokenProvider`). | Bloated shared interfaces forcing unrelated callers/fakes to stub dozens of unused methods. |
| **D — Dependency Inversion** | ViewModels and UseCases depend on domain abstractions and `:core` interfaces; Koin wires concrete implementations (`RepositoryImpl`, `RoomChatLocalDataSource`, `KtorChatWebSocketClient`) in `di/`. | Injecting concrete `*Impl` classes, `HttpClient`, or `AppDatabase` into `ViewModel`s or `UseCase`s. |

### 11.3 Zero Hardcoded UI Text Rule

- **All user-visible strings** — titles, subtitles, button labels, placeholders, empty/error states, snackbar messages, confirmation labels, and `contentDescription` accessibility labels — **must** live in `core/composeResources/values/strings.xml`.
- Resolve strings via `stringResource(Res.string.*)` in `@Composable` functions and `UiText.Resource(Res.string.*)` in `*Contract` / `*ViewModel`.
- **Verification check:** Run the check below on any touched feature module and verify zero user-visible literals remain:
  ```bash
  grep -rn 'Text("' feature/<name>/src/ shared/src/
  grep -rn 'contentDescription = "' feature/<name>/src/ shared/src/
  ```
- **Test tags (`Modifier.testTag`)**: Keep stable, non-localized `testTag` identifiers on primary interactive controls (`chat_list`, `chat_new_fab`, `new_chat_search_input`, `conversation_message_list`, `conversation_input`, `conversation_send_button`) so Android Macrobenchmark / UI Automator and iOS XCTest can target UI reliably.

---

## 12. Performance Benchmarks (Android, Desktop JVM & iOS)

Every non-trivial feature (especially lists, local Room queries, search, pagination, media/image loading, and animations) must stay within latency, frame-pacing, and memory budgets defined in **[PERFORMANCE_BENCHMARKS.md](./PERFORMANCE_BENCHMARKS.md)**.

- **Android:** 12-test Macrobenchmark suite (referenced from *Benchmark Your Android App: 12 Tests Every Developer Should Run*) covering Cold/Warm/Hot Startup, Scrolling, Navigation, Search UI, Search Filtering, Database Queries, Image Loading, Animations, Memory, Pagination, and Background/Foreground transitions (`benchmarks/android/`).
- **Desktop (JVM):** Automated JUnit benchmark suite (`shared/test@jvm/ChatPerformanceBenchmarkTest.kt` + `benchmarks/desktop/run_desktop_benchmarks.sh`) measuring DI + Room init, bulk Room queries/pagination, search filtering, JSON/WebSocket throughput, and heap usage.
- **iOS:** `XCTest` + `XCTMetric` suite (`benchmarks/ios/SomiqPerformanceTests.swift`) measuring launch, scroll deceleration, memory, CPU, and clock metrics.

---

## 13. New Feature Fast-Start & Review Checklist

- [ ] Add `feature/<name>/module.yaml` (if creating a new module) and add `- //feature/<name>` to `shared/module.yaml`.
- [ ] Define DTOs, repository interface/impl (`safeApiCall`), optional `*LocalDataSource`, and single-purpose use cases.
- [ ] Create `<Feature>Contract.kt` (`ScreenError`, `UiState`, `Intent`, `Effect`).
- [ ] Create `<Feature>ViewModel.kt` extending `BaseViewModel<Intent, Effect>` with `val uiState: StateFlow<UiState> field = MutableStateFlow(UiState())` — inject only UseCases and `:core` interfaces (never `*Repository` or `HttpClient`).
- [ ] Create `<Feature>ScreenHost.kt` (`koinViewModel`, `collectAsStateWithLifecycle()`, `viewModel.collectEffects { ... }`, optional `ScreenUiConfig`).
- [ ] Create stateless `<Feature>Screen.kt` + `@Preview` with `Modifier.testTag` on primary controls.
- [ ] **Zero hardcoded text check:** Place all user-visible strings & content descriptions in `core/composeResources/values/strings.xml` (`stringResource(Res.string.*)` / `UiText.Resource(Res.string.*)`).
- [ ] **SOLID & Clean Architecture check:** Verify `ui` has no `data`/Ktor/Room imports, `domain` has no framework dependencies, and dependencies are inverted through interfaces.
- [ ] Register DI bindings in `<Feature>Module.kt` and add to `sharedModules` in `DiModules.kt`.
- [ ] Add `@Serializable` `NavKey` in `NavDestinations.kt`, serializer in `RememberNavBackStack.kt`, and `entry<...>` in `HomeNavEntries.kt` / `AuthNavEntries.kt`.
- [ ] Add unit tests in `feature/<name>/test@jvm/` or `test/`, verify `./kotlin test -m <name> -p jvm` and `./kotlin build -m <name>`, and run the performance benchmarks in [PERFORMANCE_BENCHMARKS.md](./PERFORMANCE_BENCHMARKS.md).
