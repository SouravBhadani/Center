# Center — Google Play release and identity guide

**Canonical product name:** Center  
**Short descriptor:** Nine Men's Morris & Corner Cross  
**Android application ID:** `com.skyr.centermorris.qrtxmv`  
**Web product:** Center  
**Developer brand:** SKYR (publisher identity only; do not prepend it to the game title)

## Canonical naming and branding
- Use **Center** as the product name in Android, Google Play, website title, screenshots and support references.
- Use **Nine Men's Morris & Corner Cross** as the short descriptor.
- Use the five-petal pink/blue mark in the web header and Android adaptive launcher icon.
- Do not use the old "Silk & Sky Edition" product subtitle.
- Keep the Android application ID unchanged after the Play Console app record is created.

## Public policy URLs
- Privacy: https://center.games.skyr.space/privacy-center.html
- Terms: https://center.games.skyr.space/terms-center.html

The policy pages are publisher-authored disclosures and must be checked against the final SDK configuration and actual target audience before publication. Update the support email references in both policy pages by adding the same support email shown in Play Console if a direct email address is required.

## Suggested Google Play listing copy

### App name
Center

### Short description
Play Nine Men's Morris and Corner Cross. Challenge a friend or the computer.

### Full description
Center brings two classic strategy board games to your device: Nine Men's Morris and 12-Piece Corner Cross.

Play against another person on the same device or challenge the computer. Plan your placements, form mills, capture opposing pieces and outmanoeuvre your opponent.

Features:
- Classic Nine Men's Morris.
- 12-Piece Corner Cross variant.
- Local two-player and computer opponent modes.
- Multiple computer difficulty levels.
- Undo, redo and move hints.
- Board and piece personalisation.
- Match statistics and locally saved progress.
- No account or registration required.

Game progress and preferences are stored locally on your device. The Android app contains advertising.

## Consent implementation

The Android branch integrates Google's User Messaging Platform (UMP) SDK 4.0.0. It refreshes consent information at launch, displays required consent forms, gates AdMob initialization on `canRequestAds()`, and exposes a privacy-choices entry point when UMP requires one. Before release, create and publish the applicable messages in AdMob **Privacy & messaging**, configure the correct privacy policy URL, and test consent flows in required regions. The code integration alone does not configure the AdMob account or establish legal compliance.

## Play Console declarations — complete from actual product configuration
- Contains ads: **Yes** (Google Mobile Ads SDK is integrated).
- App access: no login is required; provide this explanation in the declaration.
- Data safety: complete using Google's current Mobile Ads SDK disclosure and the exact SDK/version shipped. Do not assume "no data collected" because game data is local.
- Target audience: select only the age groups the publisher genuinely intends to reach. If children or mixed audiences are selected, implement applicable Families, ads and consent requirements.
- Content rating: complete the IARC questionnaire truthfully.
- Privacy policy: use the public URL above and confirm it loads without login or geo-blocking.
- Ads consent: verify the Google-certified consent-management requirements applicable to each distribution region before serving personalised ads.
- App signing: verify the upload certificate and Play App Signing configuration.
- Release track: complete any closed-testing requirement shown in this account before requesting production access.

## Final release gate
1. Confirm the Play Console package name equals `com.skyr.centermorris.qrtxmv`.
2. Confirm whether version code 1 has already been uploaded. If so, increment it.
3. Merge the branding/policy changes and build a fresh signed AAB from the resulting main commit.
4. Run JavaScript, Android unit and release build tests; install the release APK on physical devices.
5. Verify production AdMob configuration, ad placement, consent, privacy disclosures and offline behaviour.
6. Verify launcher icon, app name, screenshots and store listing assets.
7. Upload the AAB to the appropriate test track first; inspect pre-launch report and policy status before production.

## Publisher details still required
- A support email address to publish in the store listing and policy pages.
- Confirmation of intended age groups.
- Confirmation of the exact package name registered in Play Console.
- Confirmation of closed-testing/production-access status.
- Confirmation whether any AAB has already been uploaded.
