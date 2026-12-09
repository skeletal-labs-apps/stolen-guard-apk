# Realme recovery-screen setup

On Realme UI, open the Stolen Guard manufacturer setup actions and allow auto-launch, unrestricted battery use, background activity, and **Display over other apps** or **Display pop-up windows while running in background** when those controls exist.

After setup, keep another app open and send a safe MISSING command from another phone. The Stolen Guard recovery screen should come forward. Repeat with the screen locked and with STOLEN mode. The notification remains a fallback if the phone's software refuses the foreground screen.

Stolen Guard retries the recovery-screen request for eight seconds after a verified command. Realme and some other manufacturers can still block every automatic request until their background-popup or overlay control is enabled.
