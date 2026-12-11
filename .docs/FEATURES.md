# Somiq — Features & Implementation Logic Catalog

This document inventories every feature currently implemented in **Somiq**, where it lives, what has been built, and the logic powering it behind the scenes.

> For the architectural blueprint and conventions used to create new features, see [ARCHITECTURE.md](./ARCHITECTURE.md).

---

## 1. App Shell, Splash & Settings (`shared`)

### 1.1 Splash (`shared/src/splash/`)
- **What was built:** Startup gate (`SplashScreenHost`, `SplashScreen`, `SplashViewModel`, `CheckForUpdateRepositoryImpl`) that checks app update status and authentication status before routing to Home or Login.
- **Logic behind it:**
  - `SplashViewModel` launches `CheckUpdateUseCase()` and `UserLoginStatus()` concurrently via `async`, then enforces a minimum `3.seconds` splash window (`delay(3.seconds)`).
  - After waiting for login status (`isUserLoggedInDeferred.await()`), if `updateCheckDeferred` has finished it reads `isUpdateNeeded`; otherwise it cancels the update check and proceeds with `false` so a slow update endpoint never blocks app startup.
  - Emits `Effect.NavigateToHome(isUpdateNeeded)` or `Effect.NavigateToLogin(isUpdateNeeded)`.

### 1.2 Home Shell (`shared/src/app/home/`)
- **What was built:** Main post-login container (`HomeNavigationHost`, `HomeScreen`, `HomeViewModel`, `HomeTab`, `BottomNavigationBar`).
- **Logic behind it:**
  - Hosts a `HorizontalPager` (`userScrollEnabled = false`, `beyondViewportPageCount = HomeTab.items.lastIndex`) across 4 tabs in `HomeTab`: `ChatLists` (`ChatListScreenHost`), `Updates` (`FeedScreenHost`), `Calls` (placeholder `{}`), and `Profile` (`ProfileScreenHost`).
  - **Tab re-tap scroll-to-top:** Selecting an already-active tab increments `scrollToTopKey` in `HomeViewModel`, passed down to `FeedScreenHost` and `ProfileScreenHost` to scroll back to the top.
  - **Dynamic TopBar / FAB:** Child tab hosts push `ScreenUiConfig(topBar, fab)` into `uiConfigs[tab]`, allowing `HomeScreen`'s `Scaffold` to swap app bars and FABs per active tab.
  - **Snackbar coordination:** `AppNavigation` hides its root `SnackbarHost` when `HomeGraph` is on top (`isHomeOnTop()`), and `HomeScreen` renders `SnackbarHost(LocalSnackbar.current)` above the bottom bar.

### 1.3 Settings & Logout (`shared/src/navigation/SettingsEntries.kt`, `feature/auth/.../LogoutUseCase.kt`)
- **What was built:** Settings route with a Logout action.
- **Logic behind it:**
  - `AuthRepositoryImpl.logoutUser()` reads the refresh token, immediately clears local tokens (`tokenProvider.clearToken()`) and `authStateManager.clearUserId()`, then fires a best-effort `POST auth/logout` with the refresh token before `SettingsEntries` clears the back stack to `OnBoarding.Login`.

---

## 2. Authentication & Onboarding (`feature/auth`)

- **What was built:** Unified phone-first onboarding and login (`PhoneEntry`, `Otp`, `CompleteProfile`), device-bound token persistence, and profile picture upload during signup.
- **Logic behind it:**
  - **Unified Phone → OTP Flow:** There is no separate Login vs. Signup toggle. After phone validation (`isValidPhone()` in `PhoneEntryViewModel`), `POST auth/verify-otp` receives `phone`, `otp`, and a persistent installation UUID from `DeviceIdProvider` (`TokenStorage.getOrCreateDeviceId()`).
    - Existing user: server returns `LOGGED_IN` with access/refresh tokens + `User` → tokens and `userId` are saved and user enters `HomeGraph`.
    - New user: server returns `SIGNUP_REQUIRED` with a short-lived `signupToken` → navigates to `CompleteProfile(signupToken)`.
  - **OTP Lockout (`OtpViewModel`):** Validates 6-digit numeric OTP. Tracks `failedAttempts`; on `MAX_OTP_FAILURES_BEFORE_LOCKOUT` (3rd failure) clears local session/tokens, emits `NavigateBackToPhone`, and shows `otp_too_many_failed_attempts`.
  - **Complete Profile & Username Availability (`CompleteProfileViewModel` & `CompleteProfileScreen`):**
    - Validates `name` (required, ≥ 2 chars), optional `email` (`isValidEmail()`), and `userId` (required, ≥ 3 chars, `^[a-zA-Z0-9_]+$`).
    - **Debounced check:** Typing a valid username schedules a `500 ms` debounce before calling `POST auth/check-user-id` (`CheckUserIdUseCase`). Losing focus (`OnUserIdFocusChanged(false)`) triggers the check immediately only if it hasn't started or completed for the current trimmed username.
    - **Single-flight & cached last-response check on Submit:** Tracks `UserIdCheckState` (`Idle`, `Checking`, `Completed(Available | Unavailable | Failed)`). Clicking Submit reuses the cached response without calling `check-user-id` again; if a check is still in-flight, Submit waits for it (disabling duplicate taps via `isLoading`) and proceeds on `Available` or surfaces the error on `Unavailable` / `Failed`. Editing the username mid-flight cancels the stale job.
    - **UI feedback:** Shows no `"Username available"` text—when available, `CustomTextField` highlights its outline in green (`isSuccess = true`); when unavailable, only the error message (`"This username is not available"`) is shown.
    - **Avatar upload & signup:** If a local avatar image is selected, reads bytes via `readUriToBytes`, infers filename/MIME (`buildUploadFileName`), uploads via `POST v1/media/upload?type=profile_pic` with `Bearer $signupToken`, and then calls `POST auth/complete-signup`. Handles `UsernameAlreadyInUse`, `EmailAlreadyInUse`, and `PhoneAlreadyInUse`.
  - **Automatic Token Refresh (`TokenRefresherImpl` + `HttpClientFactory`):** Authenticated Ktor `HttpClient` attaches Bearer tokens only for `BASE_URL` HTTPS hosts and uses a `Mutex`-synchronized `TokenRefresher` calling `POST auth/refresh` via `NonAuthClient` (preventing circular refresh loops and concurrent refresh races). Failed refreshes clear tokens and user state.

---

## 3. Feed & Stories (`feature/feed`)

- **What was built:** Home feed (`FeedScreenHost`, `FeedScreen`, `FeedViewModel`), stories strip (`StoriesSection`), story viewer (`StoryViewScreenHost`, `StoryViewViewModel`), likes sheet (`LikesBottomSheet`), comments sheet (`CommentsBottomSheet`), double-tap-to-like (`DoubleTapToLike`), paginated list (`PaginatedLazyList`), and upload status banner (`UploadProgressBanner`).
- **Logic behind it:**
  - **Cursor Pagination:** `GetFeedPageUseCase` fetches `v1/posts?limit=...&after=...` returning `PaginationResult<Post>` (`data` + `nextCursor`). `FeedViewModel` guards against duplicate `LoadMore` / `RefreshFeed` triggers.
- **Normalized Sync & Caching (`EntityStore` + `CachePolicy`):** Backed by `:core`'s generic `EntityStore<ID, T>` (`core/src/domain/sync/EntityStore.kt`) and `CachePolicy` (`CacheOnly`, `CacheFirst(maxAge)`, `NetworkOnly`):
  - `FeedRepositoryImpl` and `CommentRepositoryImpl` own `EntityStore` instances directly for normalized posts, comments, and post likers alongside ordered collections (`user:$userId`, `bookmarks`, `post:$postId`), emitting `SharedFlow<EntityEvent<String, Post>>` (`Created`, `Updated`, `Deleted`).
  - `EntityStore.runOptimistic` layers `PendingMutation` transforms for post likes/bookmarks and comment likes across Feed, Profile, PostDetail, and Content Creation simultaneously, committing server confirmations or rolling back failures automatically.
  - Cache-first use cases (`GetPostUseCase`, `GetPostsByUserUseCase`, `GetBookmarkedPostsUseCase`, `GetCommentsUseCase`, `GetPostLikesUseCase`) serve fresh cached domain state via `getOrFetch` / `getListOrFetch` unless stale or `CachePolicy.NetworkOnly` is requested.
  - **Background Upload Monitoring:** `FeedViewModel` observes `PostUploadService.uploadState` (`Idle`, `Uploading`, `Success`, `Failed`) to drive `UploadProgressBanner` (with retry/cancel) and auto-refreshes the feed on `UploadState.Success`.
  - **Comments & Likes Sheets:** Lazily fetches comments (`GetCommentsUseCase`), posts comments (`CreateCommentUseCase`), toggles comment likes (`ToggleCommentLikeUseCase`), and loads post likers (`GetPostLikesUseCase`).
  - **Stories:** `GetStoriesUseCase` populates the horizontal `StoriesSection` above the feed; tapping opens `StoryViewScreenHost` which loads the story via `StoryRepository.getStory(storyId)`.

---

## 4. Content Creation & Post Editing (`feature/content-creation`)

- **What was built:** Multi-image post creator (`CreatePost`), background upload manager (`PostUploadManager`), existing post editor/deleter (`EditPost`), and story creator (`CreateStory`).
- **Logic behind it:**
  - **Create Post (`CreatePostViewModel`):**
    - Picks up to `MAX_IMAGES` (10) images via `MediaPicker`, supports reordering (`MoveImage`), removing, hashtag appending, tags (`MAX_TAGS` = 10, deduplicated case-insensitively), location, and `commentsDisabled` toggle, with a discard-changes confirmation dialog (`hasUnsavedChanges`).
    - Maintains `SelectedMediaItem(id, originalUri, editedUri, editConfig)` so launching `MediaEditorScreen` on any image keeps `originalUri` intact for re-editing while previewing and uploading `editedUri`.
    - Submitting delegates to `PostUploadManager.uploadPost(...)` and navigates back immediately (`Effect.PostSubmitted`).
  - **Background Upload (`PostUploadManager` implementing `PostUploadService`):**
    - Runs on the app-wide `CoroutineScope` from `NetworkModule` so uploads survive screen closure.
    - Reads each image URI via `readUriToBytes`, infers extension/MIME (`inferImageExtension`, `mimeTypeForImageExtension`), submits multipart `formData` to `POST v1/posts` (or JSON when text-only), stores `PendingUpload` for `retryUpload()`, and updates `StateFlow<UploadState>` (`Idle` / `Uploading` / `Success` / `Failed`).
  - **Edit & Delete Post (`EditPostViewModel`):**
    - Loads via `GetPostUseCase(postId)` (`CachePolicy.CacheFirst()` returns fresh cached posts immediately without extra network calls).
    - Snapshots initial fields (`initialCaption`, `initialMediaUrls`, `initialLocation`, `initialTags`, `initialCommentsDisabled`) to compute `hasChanges` and `canSave`.
    - Supports removing individual images (keeping at least 1 if media exists) via `keepMediaUrls` in `UpdatePostRequest` (`PATCH v1/posts/{id}`), updating `InMemoryPostCache` on success.
    - Delete confirmation triggers `DeletePostUseCase(postId)`, removing the post from `InMemoryPostCache` and emitting `PostCacheEvent.Deleted` (popping both `EditPostScreen` and `PostDetail` if on the back stack).
  - **Create Story (`CreateStoryViewModel`):**
    - Picks an image, optionally opens `MediaEditorScreen` inline (`showEditor`), uploads image bytes (`feedRepository.uploadImage`), and creates the story (`storyRepository.createStory`), with unsaved-changes discard confirmation.

---

## 5. Cross-Platform Media Editor (`feature/media-editor`)

- **What was built:** Nondestructive image editor (`MediaEditorScreen`, `MediaEditorReducer`, `CropStage`, `EditedPreviewStage`, `EditorToolPanels`, `ColorMatrixUtils`, `PlatformMediaProcessor`) supporting **Crop/Transform**, **Filters**, **Adjust**, **Draw**, and **Text**.
- **Logic behind it:**
  - **Pure State & Reducer (`MediaEditorState.kt`):** All edits are stored declaratively in `MediaEditConfig`:
    - *Crop & Transform:* `rotationDegrees` (90° increments, resetting crop on rotate), `flipHorizontal`, `flipVertical`, `CropAspectRatio` (`ORIGINAL`, `SQUARE`, `PORTRAIT`, `LANDSCAPE`, etc.), and normalized `NormalizedRect` (`0f..1f`).
    - *Filters & Adjustments:* Preset `MediaFilter` values combined with `ColorAdjustments` (`brightness`, `contrast`, `saturation`) converted into a 4×5 color matrix (`buildColorMatrixValues`) for live Compose preview.
    - *Draw & Text:* Normalized `DrawStroke` point lists (with `undoStroke` / `clearStrokes`) and draggable/editable `TextOverlay` items (`upsertTextOverlay`, `moveTextOverlay`, `removeTextOverlay`).
  - **Platform Export (`PlatformMediaProcessor` `expect`/`actual`):** Renders the final `MediaEditConfig` onto the source image natively on **Android** (`src@android`), **iOS** (`src@ios`), and **JVM Desktop** (`src@jvm`) and writes the exported image to a temporary file URI returned to `CreatePost` or `CreateStory`.

---

## 6. Profile (`feature/profile`)

- **What was built:** User profile screen (`ProfileScreenHost`, `ProfileScreen`, `ProfileViewModel`, `ProfileRepositoryImpl`) supporting both the signed-in user's profile and viewing other users' profiles.
- **Logic behind it:**
  - **Own vs. Other Profile:** When `userId == null`, loads via `LoadOwnProfileUseCase` and triggers `loadOwnProfileCollections` in parallel (`coroutineScope` fetching user posts, `GetMyStoriesUseCase`, and `GetBookmarkedPostsUseCase`). When `userId != null`, loads via `GetProfileUseCase(userId)` + `loadUserPosts`.
  - **Live Cache Sync:** Subscribes to `getPostsByUserUseCase.myPostsFlow` and `getBookmarkedPostsUseCase.bookmarkedPostsFlow` from `InMemoryPostCache` so newly created, edited, deleted, or bookmarked posts appear immediately without manual reloads.
  - **Tabs & AppBar:** Supports switching between Posts and Saved tabs (`SelectTab`), pull-to-refresh (`RefreshProfile`), and providing `ScreenUiConfig` (Settings button in top bar) when embedded in `HomeScreen`.

---

## 7. Reels (`feature/media`)

- **What was built:** Vertical short-video/media reels feature (`ReelsScreenHost`, `ReelsScreen`, `ReelsViewModel`, `ReelsRepositoryImpl`, `GetReelsUseCase`).
- **Logic behind it:**
  - Loads reels via `GetReelsUseCase`, supports pull-to-refresh (`RefreshReels`) with snackbar errors, and emits navigation effects for `OnReelClick`, `OnCommentClick`, and `OnShareClick`. (`OnLikeClick` currently has a `TODO` placeholder; `ReelsScreenHost` is not yet wired into a `HomeTab` slot.)

---

## 8. Chat & Calls (`feature/chat`)

- **What was built:** MVI scaffolding, UI screens, and navigation routes for `ChatList`, `Conversation`, `VoiceCall`, and `VideoCall`.
- **Logic behind it:**
  - `ChatListScreenHost` is wired into the `ChatLists` tab in `HomeScreen` and navigates to `Conversation(userId)`, which in turn navigates to `VoiceCall(userId)` or `VideoCall(userId)`.
  - `ChatRepositoryImpl` currently returns stubbed/empty lists for `getConversations` and `getMessages`, and returns a local mock `Message` for `sendMessage` (marked with `TODO` until backend chat endpoints are connected).

---

## 9. Shared App-Level Features (`shared`)

### 9.1 Post Detail (`shared/src/app/postDetail/`)
- **What was built:** Full post detail view with likes sheet, comment list, comment creation, comment liking, bookmarking, and author options (Edit / Delete).
- **Logic behind it:**
  - Concurrently loads post (`GetPostUseCase`) and comments (`GetCommentsUseCase`) on `Initialize` and `Refresh` (`joinAll`).
  - Subscribes to `feedRepository.postEvents` so edits update the displayed post in-place and `PostCacheEvent.Deleted` emits `Effect.PostDeleted` to pop the screen.
  - Compares `authStateManager.userId` (`currentUserId`) to enable author Edit/Delete actions.

### 9.2 Search (`shared/src/app/search/`)
- **What was built:** Search across users, hashtags, and posts (`SearchScreenHost`, `SearchScreen`, `SearchViewModel`, `SearchRepositoryImpl`, `SearchUseCase`).
- **Logic behind it:**
  - Executes `SearchUseCase(query)` for non-blank queries and emits `NavigateToUser`, `NavigateToHashtag`, or `NavigateToPost` effects.

### 9.3 Collections (`shared/src/collections/`)
- **What was built:** Saved collections management (`CollectionsScreen`, `CollectionsViewModel`, `CollectionRepositoryImpl`, `GetCollectionsUseCase`).
- **Logic behind it:**
  - Loads existing collections on init and supports creating new collections (`CreateCollection(name, description)`), emitting `Effect.CollectionCreated` and refreshing the list on success.

### 9.4 Notifications (`shared/src/notifications/` & `shared/src/app/home/data/`)
- **What was built:** Activity notifications screen (`NotificationsScreenHost`, `NotificationsScreen`, `NotificationsViewModel`, `NotificationsContract`, `NotificationRepositoryImpl`, `GetNotificationsUseCase`).
- **Logic behind it:**
  - Loads notification list and unread count (`getUnreadCount`) on init and refresh, and supports marking a single notification or all notifications as read (`markAsRead`, `markAllAsRead`) before reloading both list and unread count.
