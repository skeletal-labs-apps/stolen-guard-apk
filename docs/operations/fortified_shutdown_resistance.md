# Fortified shutdown resistance

Status: Internal Test Only.

## Purpose

Fortified mode reduces the normal power-menu escape route during a real STOLEN response. It uses Android Device Owner policy and lock-task mode. While active, Stolen Guard is allowlisted for lock task, keeps the keyguard available, and omits the global-actions feature so the ordinary long-press power menu is not exposed. Accepting the owner's recovery key exits lock task before the recovery service stops.

The optional Fortified Lock Shield extends this protection to the period before an SMS arrives. A foreground service listens only for the device screen being locked. On lock, it starts a non-exported shield activity and enters lock-task mode behind Android's keyguard. Android's normal successful device authentication broadcasts user-present and releases the shield. The service is restarted after boot only when the user enabled the feature and Stolen Guard is still Device Owner.

## Authority boundary

Device Admin and Device Owner are not interchangeable. Ordinary Device Admin access can lock the screen but cannot configure lock-task packages or System UI features. Device Owner provisioning normally requires a freshly reset device or controlled ADB provisioning before user accounts are added.

On Samsung devices that are already configured, Stolen Guard offers the safe OEM route instead: it opens Security settings and instructs the owner to enable **Lock network and security** and **Lock instantly with Side key** under Secure lock settings. These protected values cannot be read or changed by Stolen Guard, and shutdown behaviour must be tested on the installed One UI version.

For an internal test device that is eligible for ADB provisioning:

```powershell
adb shell dpm set-device-owner app.stolenguard/.admin.StolenGuardAdminReceiver
```

Do not run this against a customer or primary phone without understanding removal and reset consequences. Production onboarding needs a documented Android Enterprise provisioning route and device-support testing.

## Honest limit

This feature removes the normal global-actions power menu in supported lock-task mode. It cannot override manufacturer firmware, a depleted battery, physical battery removal, or a hardwired forced-restart key combination.

## Recovery safety

- Fortified mode is entered only for STOLEN, not MISSING.
- Pre-trigger Lock Shield is opt-in and only available to Device Owner installations.
- The shield preserves Android's own keyguard instead of replacing the device credential.
- The owner recovery key exits lock task.
- Failure to enter fortified mode does not prevent the normal recovery screen from appearing.
- A device test must confirm both entry and authenticated exit before any distribution claim.

