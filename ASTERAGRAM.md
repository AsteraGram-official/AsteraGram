# AsteraGram Android

AsteraGram is an Android client built from the official [Telegram Android source](https://github.com/TelegramMessenger/Telegram-Android/tree/4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7). The Telegram source and its dependencies retain their respective licenses and notices.

## What is included

- AsteraGram appearance, splash, settings cards, chat header and garland, official project channel, saved-file folder.
- Local archive folders with native tabs, the archived-chat picker, and an archive-specific “Add to Folder” action.
- Native Telegram account switching and message actions. External links can require confirmation.
- The existing AsteraGram badge service and catalog, with user, bot, group and channel identifiers. The app preserves Telegram verification and shows badge details separately. No production database migration is required for this app change.
- Background Telegram push registration handling and manually started diagnostics. A successful application build is not proof of push delivery.
- The plugin runtime, catalog, and features inherited from other mods are not part of this source tree.

## Keep the app updatable

The signed variant keeps application ID `com.asteragram.messenger`. Use the same release key as the previously distributed APK; the sample upstream keystore is not that key. The GitHub workflow restores the existing key from repository secrets and uploads one universal APK as a test artifact, not as a GitHub Release. Run it using the **main** branch. Verify the signing certificate against a previous official AsteraGram APK before installing the candidate over it. Do not uninstall the existing app to bypass a signing mismatch.

Verify on a phone: upgrade without uninstalling; switch between two existing accounts; create, add to and switch a folder inside Archive; check a user and channel badge; toggle the garland; check Russian, Arabic and Indonesian UI; send an unmuted message after locking the phone with the app in the background.

## AsteraGram translations

[Crowdin project 954549](https://crowdin.com/project/asteragram) owns translations of the AsteraGram strings. Telegram's UI keeps Telegram localization. The source is `TMessagesProj/src/main/res/values/asteragram.xml`; the active project configuration uses a separate Crowdin source file `/asteragram-telegram-base.xml` so it does not overwrite the old fork's sources or their translations. English is bundled as the fallback, with separate Arabic, Spanish, Indonesian, Brazilian Portuguese, Russian, Turkish, and Ukrainian XML files.

1. With the official Crowdin CLI and the project's `CROWDIN_PERSONAL_TOKEN` set in the environment, run `Tools/sync_asteragram_crowdin.sh upload-source` once the separate source is approved and there is room on the project plan.
2. Translate in Crowdin. Use `Tools/sync_asteragram_crowdin.sh download` to validate and merge the downloaded strings. Missing translations do not erase existing local translations.
3. Review the XML diff and commit on `main` before building. Use `Tools/sync_asteragram_crowdin.sh check` to validate files offline. The APK never contacts Crowdin or needs its token.
