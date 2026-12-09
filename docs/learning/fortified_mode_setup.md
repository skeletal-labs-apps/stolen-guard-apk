# Understanding fortified mode

## Check the status

1. Open **Protection**.
2. Open **Android safeguards**.
3. Tap **Fortified shutdown resistance**.
4. Read whether this installation has Device Owner authority.
5. On an eligible Device Owner test installation, tap **Enable shield**.

When enabled, an ongoing notification confirms that the lock monitor is running. Lock the device normally, wake it, and authenticate using the system PIN, pattern, password, or biometric. Authentication should release the shield without opening Stolen Guard.

Standard Device Admin access is not enough. If the screen says advanced setup is required, the app must be provisioned during controlled device setup; there is no ordinary permission switch that upgrades an existing installation.

On a Samsung that must not be reset, tap **Samsung lock protection**, open Secure lock settings, and enable **Lock network and security** plus **Lock instantly with Side key**. Lock the phone and test the normal power menu. Samsung firmware—not Stolen Guard—determines whether that One UI version requires authentication for power-off.

## Test safely

Use a spare test phone. Trigger a STOLEN drill only after confirming the recovery key. Verify that the normal global power menu is unavailable, then enter the correct recovery key and confirm normal navigation returns.

Never promise that the phone is physically impossible to power down. Android policy can suppress the ordinary menu, but firmware-level forced restart, battery depletion, and removable batteries remain outside app control.
