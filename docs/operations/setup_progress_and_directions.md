# Setup progress and directions

Onboarding assigns stable identifiers to its welcome, codes, permissions, device-setting and finder-contact steps. The current step is persisted for interrupted setup; code verification material is saved before opening Android settings, and the optional diagnostics choice is saved when selected. Android permissions and device settings are checked from their actual system state rather than a stored success flag. Incomplete codes, contacts or safeguards prompt once per MainActivity session with a route to the appropriate Protection screen; users may choose Later.

Before opening a system safeguard, the guide explains the action and offers “I’m ready”. Denied permissions remain incomplete. Verify interruption, denied permissions, rotating the device, and returning from system settings on real devices before release.
# Smart pending-task priority

Stolen Guard evaluates setup health whenever the main screen resumes and selects only the highest-priority unfinished task.

- **Required:** recovery codes, recovery contacts, SMS reception and screen-lock authority. The prompt offers **Do now** only because recovery cannot perform its core job without them.
- **Important:** torch, notifications, Do Not Disturb access, full-screen recovery, battery reliability and device-family review. These offer **Do now** or **Later**. Later pauses reminders for 24 hours.

Messages use a short title, one plain-language reason and one clear action. A single modal is shown at a time.

Manufacturer and Android settings are opened through a guarded launcher. Missing or broken OEM activities fall back to Stolen Guard's App info rather than crashing. When the owner has enabled diagnostics, these failures are reported to Firebase Crashlytics as non-fatal events with manufacturer, model, Android API and failure area; private codes, SMS content, contacts and location are excluded.

