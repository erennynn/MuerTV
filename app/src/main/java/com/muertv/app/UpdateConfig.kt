package com.muertv.app

/** Repository identity is injected by GitHub Actions at build time. */
object UpdateConfig {
    private val repoParts: List<String> = BuildConfig.GITHUB_REPOSITORY.split("/")
    val GITHUB_OWNER: String get() = repoParts.getOrNull(0).orEmpty()
    val GITHUB_REPO: String get() = repoParts.getOrNull(1).orEmpty()
    const val APK_ASSET_NAME = "MuerTV.apk"
}
