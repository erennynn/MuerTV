# Muer TV — Android project

Muer TV is a Turkish-language Android radio and TV directory/player project. It includes the supplied playlists from the uploaded ManOs Player archive, separated into categories.

## Content copied from the supplied archive

- `radyolar-turkiye.m3u` — 126 radio entries from the supplied `radyolar.m3u`.
- `tv-turkiye.m3u` — 165 TV entries after separating the entries labelled `Film` and moving `TRT Kurdî` to the Kurdish TV list.
- `film-kanallari.m3u` — 6 entries whose original `group-title` was `Film` (Tabii TV, Film Screen HD, Cinex TV, Dizi TV, İsviçre TV and SDM Sinema).
- `kurtce-radyolar.m3u` — the separate Kurdish radio list already present in this project.
- `kurtce-tv.m3u` — the separate Kurdish TV list already present in this project.
- `radyolar-orijinal.m3u` and `turk-tv-kanallari-orijinal.m3u` — original supplied playlist files retained in the project unchanged for reference.
- `radyolar-tum-kanallar-kaynak.m3u` and `tv-tum-kanallar-kaynak.m3u` — complete source playlist copies retained for reference.

**Important:** the uploaded archive contained playlists, not downloaded movie/video files. The six entries in `film-kanallari.m3u` are channels/streams labelled as Film in the source playlist, not standalone film files. A user can add another M3U playlist from the Film section.

Some stream URLs may stop working or become unavailable because they are controlled by their publishers. The app does not guarantee that third-party streams will remain online.

## Features

- Separate Kurdish and Türkiye radio sections.
- Separate Kurdish TV, Türkiye TV and Film channels sections.
- M3U import and URL-based playlist refresh for each section.
- Inline TV playback and a dedicated landscape full-screen player for direct video streams.
- Voice assistant: tap the microphone, say **“Muer”**, hear **“Sizi dinliyorum Efendim”**, then say a supported command. This uses Android's speech-recognition service while the app is in use; it does not keep the microphone open in the background.
- Saved parking location, map link and spoken location summary.
- Animated Contributors section in Settings with Kenan Nuyan and Eren Nuyan.
- Android Auto media browsing for radio audio only. Video/film playback is not exposed on the car display.
- GitHub Actions workflow to build a debug APK.

## Build APK with GitHub Actions

1. Upload the contents of this folder to the root of a GitHub repository.
2. Ensure `.github/workflows/build.yml` is present. If GitHub's web uploader skips hidden folders, create the file manually using the exact path `.github/workflows/build.yml` and paste the workflow from this project.
3. Open **Actions** and select **Build Muer TV APK**.
4. After the workflow succeeds, download the `MuerTV-debug-apk` artifact. It contains `app-debug.apk`.

The project uses Java 17, Gradle 8.11.1, Android API 36 and Build Tools 36.0.0. `targetSdk` remains 35; only `compileSdk` is 36.

## Configure in-app update checking

The app checks the latest public GitHub Release. Before using the update feature, edit:

`app/src/main/java/com/muertv/app/UpdateConfig.kt`

Set `GITHUB_OWNER` to the GitHub account/organization and `GITHUB_REPO` to the exact repository name. Example only:

```kotlin
const val GITHUB_OWNER = "your-github-account"
const val GITHUB_REPO = "MuerTV"
```

To publish an update, create a GitHub Release with a newer version tag (for example `v1.1.1`) and attach the APK file named **`MuerTV.apk`**. The app compares the release tag to its installed `versionName`, displays **Yeni versiyon var** and has a single **Güncelle** action. The user still confirms Android's package-installer prompt.

**Signing requirement:** Android only installs an update over an existing app when the APK uses the same signing certificate as the installed version. For reliable in-app updates, create and keep one private release keystore, configure it as GitHub Actions secrets, and sign every release with that same key. Do not commit a private keystore or passwords into a public repository. Debug APKs produced by different GitHub-hosted runners may use different debug keys and therefore may need to be uninstalled before replacing them with another debug build.

## Voice assistant privacy

The assistant opens Android speech recognition only after the user taps the microphone and grants microphone permission. It does not continuously listen for the wake word when the app is closed or in the background.

## Android Auto

The media session publishes Kurdish and Türkiye radio folders for audio playback. TV and film video are intentionally kept on the phone; Android Auto's media UI is not a general-purpose video player.
