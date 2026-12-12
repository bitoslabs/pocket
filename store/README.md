# Store submission assets

Everything needed to fill the Play Console and App Store Connect forms lives
here. The step-by-step release process is in
[`docs/store-release.md`](../docs/store-release.md).

## Google Play

| File | Use |
| :--- | :--- |
| `play/listing/en-US.md` | App name, short/full description, category, release notes |
| `play/data-safety.md` | Data safety questionnaire answers |
| `play/graphics/icon-512.png` | 512 × 512 listing icon |
| `play/graphics/README.md` | Feature graphic and screenshot requirements |

Still to add before submitting: `feature-graphic-1024x500.png` and phone/tablet
screenshots.

## Apple App Store

| File | Use |
| :--- | :--- |
| `appstore/listing/en-US.md` | Name, subtitle, promo text, keywords, description |
| `appstore/app-privacy.md` | App Privacy nutrition label |
| `appstore/review-notes.md` | Reviewer instructions and build information |

Screenshots are captured from the simulator; sizes are listed in
`play/graphics/README.md`.

The app ships English, Thai, and Lao. Store listings start in English; add
`th-TH` and `lo-LA` listings and screenshots later if you want localized store
pages.

## Submission checklist

- [ ] `VERSION` bumped and `make sync-version` run
- [ ] `make test-all` passes
- [ ] `make store-check` passes
- [ ] Upload keystore backed up (Play) / distribution certificate backed up (Apple)
- [ ] Privacy policy URL reachable and accurate (including the AI section)
- [ ] Data safety / App Privacy answers match the shipped build
- [ ] No Lightning top-up visible in store builds
- [ ] Icons, feature graphic, and screenshots meet the size requirements
- [ ] Review notes and demo steps current
- [ ] Internal testing track / TestFlight build verified on a real device
- [ ] Content rating and target audience completed

## Identifiers

| Store | Package / bundle ID |
| :--- | :--- |
| Google Play | `space.bitos.pocketzap` |
| Apple App Store | `com.bitdigo.pocketzap` |

These IDs are permanent after the first store upload. Do not rename them to
match the other platform without creating a new store listing.
