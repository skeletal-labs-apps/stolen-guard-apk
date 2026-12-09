# Recovery contacts and Settings

Status: Internal Test Only.

## Recovery contacts

The recovery identity now contains the owner's display name and two alternative contacts. The missing phone's own number is deliberately not displayed because it is not a useful route for a finder holding that phone.

Each alternative can be typed manually or selected with Android's phone-number picker. The picker grants temporary access only to the selected record; Stolen Guard does not request broad contact-list access.

The former Guardian directory is hidden from the product flow. It duplicated the recovery-contact concept without adding a distinct security guarantee. Existing locally stored Guardian records are not deleted by this UI change.

## Settings

More > Settings opens a dedicated in-app screen. It contains the missing-phone ringtone selector, appearance control, and an honest explanation of Android's power-button boundary. Settings no longer depends on moving existing views between screens at runtime.

## Power controls

The consumer build does not claim to block shutdown. A normal third-party Android app cannot obtain device-owner lock-task powers from an ordinary runtime permission. Stronger global-actions restrictions require managed-device provisioning and must be treated as a separate deployment model.

## Verification

`gradlew.bat compileDebugKotlin --no-daemon` passed on 1 December 2026. A device-level interaction test and signed release build are still required before distribution.
