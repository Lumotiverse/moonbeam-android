# Notes for building Moonbeam

Moonbeam is a fork of Moonlight for Android (see README.md). The owner downloads each build as an APK and installs it on his phone.

## Versions

- Version name and code live in `app/build.gradle` (`versionName`, `versionCode`).
- Every build the owner installs must have a **higher `versionCode`** than the one on his phone, or Android refuses the upgrade.
- **Version codes already used:** 12 = 0.1.11, 13 = 0.1.11.1 and 14 = 0.1.11.2 (`wake-relay` branch), 15 = 0.1.12 (`master`, includes the wake relay), 16 = 0.1.13 (hide/show monitor button, hold it to centre the cursor), 17 = 0.1.14 (4 wake attempts, two apps per row), 18 = 0.1.15 (1.5 s holds, hold keyboard button for the gamepad, small box art = three apps per row), 19 = 0.1.16 (stream flips 180° with auto-rotate off), 20 = 0.1.17 (stream starts with the top of the phone to the right, "Auto rotate stream").
  **The next build must use `versionCode` 21 or higher.** Add each new code here when you use it.
- APK files carry the version in their name, e.g. `Moonbeam0.1.11.apk`.

## Branches

- `master`: the main app. Since 0.1.12 it includes tap-to-wake (tapping an offline PC sends a wake packet at once, then every 10 s, 4 in all since 0.1.14, and connects when it answers; gives up after 60 s) and the per-PC wake relay (long-press PC > Wake relay…). Setup guide for relays: `docs/WAKE_RELAY.md`; relay scripts: `tools/wake-relay/`.
- `wake-relay`: where that feature was developed, now merged into `master`. Build from `master`.

## Building and releasing

- There are no Android tools in Claude's workspace: GitHub Actions builds everything.
- `CI` (`.github/workflows/ci.yml`) runs `./gradlew build` (with lint) on every push.
- `Release` (`.github/workflows/release.yml`) builds the signed APK:
  - Push a tag `v<versionName>` (it must match `versionName`) to publish a GitHub release with the APK attached.
  - Or run it by hand on a branch (`gh workflow run release.yml --ref <branch>`) to get the APK as a build artifact without a release.
- Add Moonbeam's strings to `app/src/main/res/values/strings_moonbeam.xml`, not Moonlight's `strings.xml`, to keep upstream merges easy. Mark Moonbeam changes in Moonlight's files with a `// Moonbeam:` comment.
