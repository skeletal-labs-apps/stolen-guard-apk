# MVP setup and recovery operations

## Install and configure

1. Install the internal debug APK on an Android 8.0 or newer test phone.
2. Open Stolen Guard and grant SMS receipt, camera, and notification permissions.
3. Choose a four-digit remote trigger code and a separate stop PIN of at least six digits.
4. Save setup and confirm the status reads **Protected and armed**.
5. Enable immediate screen locking and approve Android's Device Administrator screen.
6. Open the Do Not Disturb access screen and explicitly allow Stolen Guard if the phone must sound during Do Not Disturb.
7. Tap **Allow reliable background recovery** and approve Android's per-app battery-exemption prompt.
8. Run **Test recovery alarm**. Stop it with the configured stop PIN.

The readiness panel must show SMS reception, torch, notifications, immediate locking, full-screen alerts, Do Not Disturb access and battery exemption. Hollow circles identify setup that still needs attention.

## Recovery commands

- Any available phone sends `STOLEN ####`, replacing `####` with the configured four-digit trigger code.
- A message containing only `STOLEN` has no effect.

Five invalid coded attempts within fifteen minutes block that sender for one hour. Other senders remain able to activate recovery with the correct code.

## Active recovery

A valid command records active recovery before starting the foreground service. The service raises the alarm stream, loops a generated siren, vibrates, flashes the torch when camera resources are available, presents a full-screen recovery notification, and locks the screen when Device Administrator is active.

The alarm stops only after the separate stop PIN verifies in the recovery screen. Stopping restores the previous alarm-stream volume and turns off vibration and torch output.

When Do Not Disturb access is granted, active recovery temporarily allows interruptions and restores the phone's previous interruption filter after authenticated stop. If the phone finishes rebooting while recovery is active, the boot receiver attempts to restart the recovery service.

## Current internal-test limitations

- Real incoming-SMS behavior has not yet been tested on a physical device.
- Full-screen notification behavior varies by Android/OEM policy and needs Samsung and Pixel tests.
- Reboot recovery is implemented but still needs a physical-device reboot test.
- Location capture and trusted-contact delivery are not implemented yet.
- Google Play eligibility for restricted SMS permission has not been approved.
- The artifact is debug-signed and is for internal testing only.
