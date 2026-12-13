<p align="center">
  <img src=".github/app_store_icon.png" alt="voyage app icon" height="160">
</p>

<h1 align="center">voyage</h1>

<p align="center">A free 3D globe for tracking the countries you've visited, on iPhone and Android.</p>

<p align="center">
  <a href="https://apps.apple.com/app/id6758411779"><img src="https://developer.apple.com/assets/elements/badges/download-on-the-app-store.svg" alt="Download on the App Store" height="40" align="middle"></a>&nbsp;&nbsp;<a href="https://play.google.com/store/apps/details?id=com.anmol.voyage"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="58" align="middle"></a>
</p>

<p align="center">
  <a href="https://www.buymeacoffee.com/anmols99"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="36"></a>
</p>

## Features

- Interactive 3D globe and flat map of 207 countries
- Mark countries visited or wishlisted with a tap
- Medals as your map fills in
- Daily geography games and timed challenges

Free, with no ads, no tracking and no sign-up. Your travels stay on your device (and in your own iCloud on iPhone).

## Development

The repo holds native iOS (SwiftUI + SceneKit, iOS 17+) and Android (Kotlin/Compose + Filament, Android 8+) apps that share their data in `shared/`.

**iOS**

```bash
cp ios/Secrets.xcconfig.example ios/Secrets.xcconfig   # add your Supabase URL and key
open ios/voyage.xcodeproj
```

**Android:** see [docs/ANDROID_DEVELOPMENT.md](docs/ANDROID_DEVELOPMENT.md).

More in [docs/](docs/): data sources, daily games, device identity.

## Support

Found a bug or have an idea? [Open an issue](https://github.com/AnmolS99/voyage/issues).
