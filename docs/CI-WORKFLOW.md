# Lama by Its2Pawan - CI

Workflows are included in the repo:
- `.github/workflows/android.yml` - debug + release APK artifacts
- `.github/workflows/test.yml` - unit tests + lint

Push to GitHub (Termux steps in README) and both run automatically.

## Testing checklist
- Opens in landscape, black theme, Lama logo splash, nav rail smooth
- Create instance, pick version from manifest, RAM slider persists
- Controls editor drag, export/import JSON
- Theme Studio accent/background/font (Lama Pixel/Display/Body/Mono),
  export/import theme
- Replay library empty state, recording service starts
- Credits visible: splash/onboarding, Play footer, Settings, About
