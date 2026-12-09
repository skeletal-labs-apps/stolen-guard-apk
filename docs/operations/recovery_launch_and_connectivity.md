# Recovery launch and connectivity operations

## STOLEN response order

When an authorised `STOLEN ####` SMS is accepted, Stolen Guard now:

1. Starts its foreground recovery notification.
2. Raises alarm volume and continuously guards that volume.
3. Starts the built-in-speaker siren and repeated spoken recovery message together; this is no longer presented as an either/or choice.
4. Starts vibration and torch pulses.
5. Attempts connectivity through public Android APIs.
6. Wakes and displays the recovery activity.
7. Locks the device after the recovery activity has had time to appear.

The stop-PIN form is always visible above the recovery contacts. It is no longer hidden behind an additional button.

## Connectivity behaviour

- Android 8–9: the app requests Wi-Fi enablement through `WifiManager`.
- All supported versions: the app requests an internet-capable cellular network. This can use an already permitted cellular connection but cannot override a user-disabled mobile-data switch.
- Android 10+: silent Wi-Fi toggling is prohibited for ordinary apps. The recovery screen offers the official Android Internet panel as a manual fallback.

Failures never stop the offline alarm, voice, torch, vibration, contact display or PIN form.

This remains an **Internal Test Only** build.
