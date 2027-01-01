### 💖 Support Our Work

Keep L2TvLauncher fast and independent. As a community-funded, open-source project, we rely on users like you to stay alive. If you enjoy it on your TV, consider backing us on [GitHub Sponsors](https://github.com/sponsors/LeanBitLab) or [Open Collective](https://opencollective.com/leanbitlab-org) or simply share it with a friend!

## L2TvLauncher 1.0.2

### Added
- **Picture list (#17)**: Choose a wallpaper or an app banner from your own pictures, shown as large thumbnails with the newest first, 16 on a page. It works on TVs without a file manager. Android asks for access to your photos the first time; if you refuse, the file manager of the TV opens instead, if it has one.
- **Open hidden apps (#15)**: Choose an app in Settings, Apps, Hidden Apps to open it. It stays hidden on the home screen.
- **Back to the previous app (#16)**: A new choice in Settings, System, Back button action, for using L2TvLauncher next to another home app. The launcher stays ready in the background.
- **Larger banners**: Size 180 for the banners of a category.

### Changed
- **Category names**: The first categories are shown in the language of your TV. Names you chose yourself stay as they are.
- **Backup folder**: When a backup is saved in the folder of the app, a note says that uninstalling the app deletes it.

### Fixed
- **Large banners overlapped**: The space between banners now grows with their size, so the selected one no longer covers the next.
- **Home app on CVTE and HiSilicon TVs (#21)**: These TVs can now open L2TvLauncher as the home app. Thanks to @mmetem55.
- **Empty file picker**: Some TVs have only a stand-in that cannot open files. The launcher no longer takes it for a file manager.

### Maintenance
- New texts translated into all 16 languages.
- The tests also run after each merge, which makes the checks of pull requests faster.

### Download

`L2TvLauncher-universal-release.apk` is the only file you need. It runs on every Android TV, Google TV and Fire TV device with Android 5.0 or newer.

Install directly on TV devices using the Downloader app with quick code **6854991**.
