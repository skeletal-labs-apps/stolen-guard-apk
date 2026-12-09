# Android architecture

## Battery model

Stolen Guard does not keep a service alive while protection is armed. Android delivers an incoming SMS broadcast to a short-lived `BroadcastReceiver`. The receiver validates the sender and command from local encrypted configuration, then exits immediately when the trigger is invalid.

Only a valid trigger starts the foreground recovery service. Location is requested after activation rather than polled continuously. Torch, vibration, alarm audio, and location work stop after authenticated recovery.

## Components

- `SmsTriggerReceiver`: parses the SMS broadcast, assembles multipart messages, and delegates validation.
- `TriggerValidator`: pure Kotlin decision logic for exact coded triggers.
- `ProtectionRepository`: trigger-code verifier, stop-PIN verifier, armed state, and recovery state.
- `RecoveryService`: foreground service controlling alarm audio, vibration, torch, and the recovery notification.
- `RecoveryActivity`: full-screen recovery state and authenticated stop flow.
- `BootReceiver`: resumes only a previously active recovery after reboot; it does not create a persistent idle service.
- `DeviceAdminReceiver`: optional immediate screen lock after explicit owner activation.

## Accepted SMS commands

| Sender | Body | Result |
| --- | --- | --- |
| Any sender | `STOLEN` | Ignore |
| Any sender | `STOLEN 1234` | Activate only when `1234` verifies |
| Any sender | Anything else | Ignore |

Comparison is case-insensitive after trimming surrounding whitespace. No partial match is accepted. The app does not retain unrelated message bodies.

## Security boundaries

The four-digit remote code authorizes activation only. It never authorizes alarm cancellation or configuration changes. Failed coded triggers use a rolling per-sender attempt limiter so one sender cannot block attempts from every other phone.

The app recovery credential is stored independently from the activation code. Sensitive values must be protected by Android Keystore-backed encryption or non-reversible verification material.
