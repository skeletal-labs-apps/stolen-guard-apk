# How triggering works

Stolen Guard waits for Android to notify it about a newly received SMS. It does not repeatedly check the inbox, GPS, Wi-Fi, or a server. This keeps idle battery use close to the cost of a registered broadcast receiver rather than a continuously running tracker.

The owner can use any available phone to send `STOLEN` followed by the four-digit activation code. A message containing only `STOLEN` gets no response.

Once recovery starts, the phone deliberately uses more power because it is sounding, vibrating, flashing, and attempting to obtain location. That power use ends only after the owner authenticates in Stolen Guard.

The four-digit trigger code can start recovery but cannot stop it. The separate stop PIN is hashed with a random salt and a deliberately expensive password derivation function before local storage. The app compares derived values without storing either PIN as readable text.

Optional Device Administrator access grants one narrow additional capability: immediate screen locking. Stolen Guard requests only the force-lock policy and does not request data wiping or password-changing policies.

Do Not Disturb access is also narrow and reversible: when recovery starts, the app records the existing interruption filter, temporarily allows the alarm through, and restores the recorded filter after the correct stop PIN is entered.
