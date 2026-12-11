# L2TvLauncher

A native Kotlin rewrite of [LTvLauncher](https://github.com/LeanBitLab/LtvLauncher), an Android TV launcher.
Work in progress, not released.

- Android 5.0 and newer (`minSdk` 21)
- Upgrades LTvLauncher in place: same application id, settings and layout carried over
- Debug builds install next to it, as `com.leanbitlab.ltvL.l2`

## Build

Needs JDK 17+ and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

## License

[GPL-3.0](LICENSE)
