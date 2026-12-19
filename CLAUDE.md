# Notes for building Moonbeam

Moonbeam is a fork of Moonlight for Android (see README.md). The owner downloads each build as an APK and installs it on his phone.

## Versions

- Version name and code live in `app/build.gradle` (`versionName`, `versionCode`).
- Every build the owner installs must have a **higher `versionCode`** than the one on his phone, or Android refuses the upgrade.
- **Version codes already used:** 12 = 0.1.11 (`master`), 13 = 0.1.11.1 and 14 = 0.1.11.2 (`wake-relay` branch).
  **The next release on `master` must use `versionCode` 15 or higher.** Add each new code here when you use it.
- APK files carry the version in their name, e.g. `Moonbeam0.1.11.apk`.

## Branches

- `master`: the main app.
- `wake-relay`: adds tap-to-wake for offline PCs (resends the wake packet every 5 s once the PC is found asleep, gives up after 90 s) and a per-PC wake relay (long-press PC > Wake relay…), which sends a copy of every wake packet to a device on the PC's home network (the owner's Raspberry Pi on Tailscale, UDP port 9). Kept separate from `master` for now.

## Building and releasing

- There are no Android tools in Claude's workspace: GitHub Actions builds everything.
- `CI` (`.github/workflows/ci.yml`) runs `./gradlew build` (with lint) on every push.
- `Release` (`.github/workflows/release.yml`) builds the signed APK:
  - Push a tag `v<versionName>` (it must match `versionName`) to publish a GitHub release with the APK attached.
  - Or run it by hand on a branch (`gh workflow run release.yml --ref <branch>`) to get the APK as a build artifact without a release.
- Add Moonbeam's strings to `app/src/main/res/values/strings_moonbeam.xml`, not Moonlight's `strings.xml`, to keep upstream merges easy. Mark Moonbeam changes in Moonlight's files with a `// Moonbeam:` comment.
