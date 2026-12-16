# SS2 Build Studio — Next Workspace

Android project workspace with a Persian charcoal/gold interface.

## What's included

- Import ZIP projects and safely extract them into the app's private storage.
- Keep multiple imported projects in a recent-project list.
- Detect Gradle root, Android modules, Gradle settings and wrapper presence.
- Configure app label, output APK filename, Application ID, version name and version code.
- Select a custom image; the app converts it to PNG and places it in the chosen module's Android resources.
- Apply changes to the selected module's Gradle build file and `AndroidManifest.xml`.
- Export the modified project as a ZIP, omitting common build caches and machine-specific `local.properties`.
- Persian Gradle error hints.
- GitHub Actions workflow to build the Studio APK itself.
- A Termux script to run `assembleDebug` against an exported project ZIP.

## Build the Studio APK with GitHub Actions

1. Put the contents of this folder at the root of a GitHub repository.
2. Open **Actions**.
3. Run **Build SS2 Build Studio APK**.
4. Download the `SS2-Build-Studio-APK` artifact from the completed workflow.

## Build an imported project locally in Termux

The app prepares and exports a configured project ZIP. It does not embed a full JDK, Android SDK and Gradle distribution inside the APK. For local builds, install the Android SDK and Gradle/Gradle Wrapper in Termux, set `ANDROID_HOME`, then run:

```bash
bash tools/build-project.sh /storage/emulated/0/Download/MyProject-configured.zip
```

The script uses the project's Gradle Wrapper when present, otherwise the installed `gradle` command. It expects the Android SDK platform and build-tools required by the imported project to already be installed.

## Important constraints

- The Studio APK workflow builds **this app**, not arbitrary imported projects.
- The Termux script builds the exported imported project on the device, provided the SDK, JDK and Gradle requirements are met.
- The app currently edits conventional Android Gradle projects whose application module has `build.gradle` or `build.gradle.kts` and `src/main/AndroidManifest.xml`.
- Projects using custom Gradle logic, generated manifests, dynamic application IDs, version catalogs with indirect values, or unusual resource layouts may need manual review.
- Icon replacement updates the selected module's manifest and adds a PNG drawable. Existing adaptive icon XML, density-specific launcher assets, or product-flavor-specific manifests may override it and should be checked after building.
- No successful compile or device test is claimed in this archive. Run the GitHub Actions workflow to compile the Studio app and inspect its build logs.
