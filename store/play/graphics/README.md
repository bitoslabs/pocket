# Store graphics

Canonical source: `shared-resources/icons/logo.svg`. Regenerate app icons with
`make icons`; the Play listing icon is copied from `shared-resources/icons/icon-512.png`.

## Google Play

| Asset | Size | Format | File |
| :--- | :--- | :--- | :--- |
| App icon | 512 × 512 | 32-bit PNG | `icon-512.png` (present) |
| Feature graphic | 1024 × 500 | PNG or JPEG, no alpha | `feature-graphic-1024x500.png` (add) |
| Phone screenshot | 2–8 images | PNG/JPEG, 16:9 or 9:16, 320–3840 px | `screenshots/phone/` (add) |
| 7-inch tablet | 2–8 images | PNG/JPEG, 16:9 or 9:16 | `screenshots/tablet-7/` (add) |
| 10-inch tablet | 2–8 images | PNG/JPEG, 16:9 or 9:16 | `screenshots/tablet-10/` (add) |

Suggested phone shots (dark theme, real data):

1. Dashboard with sats balance and net worth
2. Ledger with a zap receipt and filters
3. Budgets / Goals progress
4. Encrypted journal entry
5. AI assistant with a budget question

Capture on an emulator at 1080 × 2400 or higher, then add captions in a separate
design tool. Do not include personal data, real npubs, or API keys.

## Apple App Store

App Store Connect requires screenshots for the device families the app supports
(`TARGETED_DEVICE_FAMILY = 1,2` in `apps/ios/project.yml`):

| Display | Size | Notes |
| :--- | :--- | :--- |
| iPhone 6.9-inch | 1320 × 2868 | Required |
| iPhone 6.7-inch | 1290 × 2796 | Accepted alternative |
| iPad 13-inch | 2064 × 2752 | Required while iPad is supported |
| iPad 12.9-inch | 2048 × 2732 | Accepted alternative |

Capture from the simulator:

```sh
make run-ios                       # boot, install, and launch
xcrun simctl io booted screenshot ~/Desktop/pocketzap-home.png
```

Navigate to each screen and repeat. Export as PNG without transparency.
