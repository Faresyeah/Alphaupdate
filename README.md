# AlphaFlix Android source

AlphaFlix is an Android application built with Kotlin, Android Views, Material Components, RecyclerView, Glide, and Media3. The catalog, search, details, favorites, profiles, login, settings, playback, and watch-room entry use native Android Activities and Views. The app does not embed a website or use a JavaScript bridge.

## Native app structure and recent improvements

- `MainActivity` renders the native catalog, movie/series/Top sections, details, seasons/episodes, local favorites, profile selection, Kids filtering, search history, a featured hero card, and paginated movie/series results. Poster rows use horizontal `RecyclerView` to recycle card views. Home requests run in parallel with smaller initial page sizes.
- Poster loading uses Glide memory/disk caching and size-aware image requests. Catalog metadata responses are cached in process for 90 seconds; recently cached data may be reused for up to 24 hours after a network failure. This is best-effort and depends on provider responses.
- `SettingsActivity` exposes playback speed, Auto Next, poster quality, image/catalog cache clearing, profile-specific notification toggles/history, Kids usage/limits, account sign-out, privacy, and help.
- `PlayerActivity` uses Media3/ExoPlayer for playback, local/cloud resume, PiP, speed controls, Auto Next, and an on-screen retry action for stream failures.
- `LoginActivity` and `SupabaseClient` provide email/password authentication when Supabase project values are configured.
- `RoomActivity` and `RoomRelay` provide the native Watch Party client. Remote rooms require the separately deployed Cloudflare Durable Object Worker.

## Backend setup and limits

Supabase account features require build values `SUPABASE_URL` and `SUPABASE_ANON_KEY`, the SQL migrations in `supabase/`, and real account testing. Never put a Supabase service-role key in the Android app or repository.

Watch Party rooms require deploying the worker resources in `worker/` and configuring the resulting URL as `ROOM_RELAY_URL`. Notifications require Firebase client configuration, an API Worker, sender credentials held outside the app, and runtime testing. Cloudflare Workers, Firebase delivery, and Supabase are not bundled as working hosted services.

Content comes from the existing external provider API in `ApiClient`. The project does not control that provider's uptime, metadata, classification quality, stream availability, or authorization. Kids filtering remains best-effort and depends on supplied rating metadata. Recommendations use a simple local-genre match against favorites, not a Netflix-scale recommendation model.

## Validation

`.github/workflows/build.yml` runs Android XML checks and Cloudflare Worker tests, then builds Debug APKs on GitHub Actions. It accepts GitHub Variables for `ROOM_RELAY_URL`, `SUPABASE_URL`, `SUPABASE_ANON_KEY`, and `CLOUDFLARE_API_URL`. `gradle.properties` and workstation-specific files are excluded from version control; use GitHub Actions Variables or an ignored local `gradle.properties` for local builds.

A successful CI build confirms source compilation under that runner; it does not prove streaming, Firebase delivery, Supabase synchronization, room synchronization, 32-bit device behavior, or device performance. Those require a successful GitHub Actions run and testing on real devices with the actual services configured. This source update does not claim that an APK build or end-to-end service test has passed.

## Not implemented or still requiring external/runtime work

- No native offline Download Manager / HLS offline downloads are implemented.
- Full Arabic/English/French localization and a complete light theme are not included.
- The home screen is improved but does not have a verified real-time Top 10 or studio-grade recommendations.
- Watch-party timing/reconnection and notification delivery require deployed services and multi-device tests.
- Release signing requires the user's keystore secrets; no store-ready signed APK is included.
