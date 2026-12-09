# Initial device test matrix

Test each supported Android version on at least a Google Pixel and one major OEM device.

- Screen on, app foreground
- Screen on, app background
- Screen locked
- Silent mode
- Do Not Disturb enabled
- Wi-Fi and mobile data disabled
- Battery saver enabled
- App process removed from recents
- Device rebooted during active recovery
- SIM has no airtime but can receive SMS
- Any sender sends `STOLEN` without a code
- Any sender sends `STOLEN` with the correct four-digit code
- Repeated incorrect codes block only that sender
- A different sender with the correct code still works during another sender's lockout
- Duplicate and multipart SMS delivery
- Torch/camera already in use
- Wrong recovery PIN and repeated attempts
- Correct recovery PIN restores prior volume

No reliability claim should be made until the relevant case passes on the stated device and OS version.
