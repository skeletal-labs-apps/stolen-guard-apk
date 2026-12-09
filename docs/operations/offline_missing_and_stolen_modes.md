# Offline MISSING and STOLEN modes

Both commands use the same four-digit **Alarm Bell** code: `MISSING ####` and `STOLEN ####`. The command may arrive from any sender. Saved Guardian names and numbers do not receive separate codes. The separate six-or-more-digit **Your Key** PIN is the only credential that stops an active response.

## MISSING mode

MISSING is intended for a phone believed to be nearby. It plays the ringtone selected in Protection, uses alarm audio attributes, requests Do Not Disturb override when authorized, guards maximum alarm volume, prefers the built-in speaker on a best-effort basis, vibrates, uses slower torch pulses, avoids Device Administrator locking, and presents a calm Your Key screen.

## STOLEN mode

STOLEN activates the synthesized siren, guarded maximum alarm volume, best-effort built-in-speaker routing, vibration, rapid torch flashing, Device Administrator lock when available, full-screen finder interface, recovery contacts and Your Key authentication.

Ordinary applications do not control every manufacturer audio policy. Firmware, system UI, shutdown, safe mode and physical modification remain outside the guarantee.

This build is **Internal Test Only**.
