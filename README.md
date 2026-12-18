# L2TvLauncher

A native Kotlin rewrite of [LTvLauncher](https://github.com/LeanBitLab/LtvLauncher), an Android TV launcher.
Work in progress, not released.

- Android 5.0 and newer (`minSdk` 21)
- Installs beside LTvLauncher (own application id); offers to import its backup
- Debug builds install next to it, as `com.leanbitlab.l2tvlauncher.debug`

## Build

Needs JDK 17+ and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

## License

[GPL-3.0](LICENSE)
