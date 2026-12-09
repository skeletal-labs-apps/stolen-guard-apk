# Product specification

## Recovery setup

The owner:

1. Creates a six-or-more digit recovery PIN.
2. Creates a memorable four-digit remote trigger code.
4. Explicitly grants SMS receipt, notification, camera/torch, vibration, and location permissions.
5. Optionally enables device-administrator access for immediate locking.
6. Completes a local test trigger before protection is marked ready.

## Trigger validation

An incoming SMS activates a response only when it contains exactly `MISSING ####` or `STOLEN ####`, where `####` is the owner's shared four-digit Alarm Bell code, protection is enabled, and that sender is not rate-limited. Plain keywords never activate recovery. MISSING uses the calm nearby-search response; STOLEN uses the aggressive theft response.

The four-digit code is deliberately memorable but has only 10,000 possible values. The app therefore enforces a rolling per-sender attempt limit. Five failures within fifteen minutes block that sender for one hour without blocking a different emergency phone. The trigger code is stored only as PBKDF2-HMAC-SHA256 verification material with a random salt and is never written to logs or analytics.

The remote trigger code is only for starting recovery. It must not stop the alarm, change configuration, expose stored location history, or grant access to the app.

The app must inspect the incoming message locally and must not upload SMS content or retain unrelated messages.

## Active recovery state

When a valid trigger arrives, the app should:

1. Start a foreground recovery service.
2. Show an urgent full-screen recovery notification/screen where Android permits it.
3. Save the previous alarm-stream volume and raise the alarm stream.
4. Loop a bundled alarm sound and vibration pattern.
5. Flash the torch while camera resources are available.
6. Request an immediate device lock if device-administrator access is enabled.
7. Capture the most recent available location and queue delivery to approved contacts when connectivity is available.

Recovery continues across screen locking. Restart recovery after reboot only when a durable active-recovery flag exists and Android permits startup.

## Stopping recovery

Unlocking the handset alone does not stop recovery. The owner opens the Stolen Guard recovery screen and authenticates with the app recovery PIN. Biometrics may be offered as a convenience only when the device reports a strong biometric and the product's threat-model tests accept it.

After successful authentication, the app stops sound, vibration, and torch activity; restores the previous alarm-stream volume; clears the active-recovery flag; and records a local audit event.

The stop credential is separate from the four-digit remote trigger code. It should be at least six digits, because anyone who learns the trigger code is allowed to start the alarm but must never gain the ability to stop it.

## Constraints

- A powered-off phone cannot receive SMS or run the alarm.
- Removing the SIM or losing cellular service prevents an SMS trigger from arriving.
- Modern third-party Android apps cannot force-enable Wi-Fi.
- Third-party apps without carrier/system privileges cannot force-enable mobile data.
- Torch use can fail when camera resources are unavailable.
- OEM battery controls and Android background restrictions require real-device testing.
- Google Play approval for restricted SMS permission is not guaranteed.
