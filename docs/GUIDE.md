# Beginner guide: VS Code, GitHub, signed APK, and updates

You will do the one-time setup (Parts 1-4) once. After that, every update is just Part 5.

**What a "keyfile" is:** a file (`freegba-release.jks`) that proves each APK came from you. Android only lets a new
version install *over* the old one if both are signed with the same key. Lose the key and you can never update
(people would have to uninstall first), so back it up (Part 3).

---
## Part 1: Install the free tools (one time)
1. **VS Code**: https://code.visualstudio.com
2. **Git**: https://git-scm.com/downloads (accept the defaults).
3. **Java 17 (JDK)**: https://adoptium.net (Temurin 17). It provides `keytool`, which makes your keyfile.
4. A free **GitHub account**: https://github.com
5. Restart VS Code. Open a terminal inside it: menu **Terminal > New Terminal**. Check:
   ```
   git --version
   keytool -help
   ```
   Both should print something instead of "not found".

## Part 2: Put the project on GitHub
1. Unzip `FreeGBA.zip`. In VS Code: **File > Open Folder...** and choose the `FreeGBA` folder.
2. Tell git who you are (once, in the terminal):
   ```
   git config --global user.name "Your Name"
   git config --global user.email "you@example.com"
   ```
3. Click the **Source Control** icon (left bar, branch symbol) > **Initialize Repository**.
4. Type a message like `first version` in the box > click **Commit** (choose "Yes" if asked to stage all).
5. Click **Publish Branch**. VS Code asks you to sign in to GitHub. Choose **Publish to GitHub public repository**
   (public is simplest and free; your keyfile and passwords are never uploaded, see below).
6. Make sure the branch is named `main`. If not, run `git branch -M main` then `git push -u origin main`.

## Part 3: Make your keyfile (one time)
In the VS Code terminal (inside the FreeGBA folder):
```
keytool -genkeypair -v -keystore freegba-release.jks -alias freegba -keyalg RSA -keysize 2048 -validity 10000
```
- It asks for a **password**: pick a strong one and write it down. Press Enter to reuse it for the key password.
- The name/organisation questions can be anything; type `yes` at the end.
- This creates `freegba-release.jks`. It is already in `.gitignore`, so git will not upload it.

**BACK IT UP NOW**: copy `freegba-release.jks` and your password into a password manager, a private cloud folder,
and a USB stick. If both are lost you cannot update the app.

## Part 4: Give GitHub the key as secrets (one time)
GitHub builds your APK in the cloud, so it needs the key. Secrets are stored encrypted and never shown.
1. Turn the keyfile into text and copy it:
   - **Windows (PowerShell):** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("freegba-release.jks")) | Set-Clipboard`
   - **Mac:** `base64 -i freegba-release.jks | pbcopy`
   - **Linux:** `base64 -w0 freegba-release.jks`  (then copy the output)
2. On github.com open your repo > **Settings > Secrets and variables > Actions > New repository secret**.
   Add these four (name exactly as shown):

   | Name | Value |
   |---|---|
   | `KEYSTORE_BASE64` | the long text you just copied |
   | `KEYSTORE_PASSWORD` | your keystore password |
   | `KEY_ALIAS` | `freegba` |
   | `KEY_PASSWORD` | your key password (same as above if you pressed Enter) |

## Part 5: Build, install, and update (every time)
**Build:** any push to `main` starts a build automatically.
1. Edit code in VS Code.
2. **Source Control** icon > type a message (e.g. `fix controls`) > **Commit** > **Sync Changes** (this pushes).
3. On github.com open the repo > **Actions** tab > click the newest run. Wait ~10-15 minutes for a green tick.
4. Scroll down to **Artifacts** > download `FreeGBA-apk` (a zip containing `FreeGBA-<number>.apk`).
5. Send the APK to your phone, tap it, allow "install unknown apps" for the app you opened it with, and install.

**Updating:** repeat steps 1-5. Each build gets a higher version number automatically and is signed with your key,
so it installs *over* the old one and keeps your saves.

**Easier downloads (optional):** tag a release and the APK appears on the repo's **Releases** page, which you can
open straight from your phone's browser:
```
git tag v0.1.1
git push origin v0.1.1
```

**Red cross on the build?** Open the failed run, click the failed step, and copy the last ~30 lines of red text.
Send it to me and I'll fix it. (The first build is the most likely to need a small fix.)

---
## Safety checklist
- Never commit `freegba-release.jks`, `keystore.properties`, or passwords. `.gitignore` already blocks them.
  If you ever do push them, tell me and change the key before shipping.
- Do not share your secrets or keyfile with anyone.
- Don't install a locally built APK (version 1) and then try to update from CI; CI numbers are higher so CI-then-CI
  is always fine. If Android says "app not installed", uninstall the old one first (this deletes its data).

## Optional: build on your own PC instead
Install Android Studio, run `./setup_mgba.sh` (Git Bash on Windows), copy `keystore.properties.example` to
`keystore.properties`, fill it in, then run `./gradlew assembleRelease`.
The APK is in `app/build/outputs/apk/release/`.
