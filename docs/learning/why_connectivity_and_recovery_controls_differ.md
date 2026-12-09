# Why recovery works offline but cannot force connectivity

Android deliberately reserves mobile-data control for system or carrier-privileged software. Modern Android also reserves direct Wi-Fi switching for system, device-owner, or similarly privileged components. Granting ordinary runtime permissions does not change that boundary.

Stolen Guard therefore treats SMS as the activation path and performs its core response locally: full-volume siren, vibration, torch flashing, screen lock, finder contact details, and stop-PIN authentication. Existing connectivity may still help Google's device-finding services, but Stolen Guard cannot honestly promise to switch that connectivity on.

The recovery contact card is designed for the good-finder scenario. It displays the owner and two alternatives only while recovery is active, making the phone returnable without exposing the private stop PIN or trigger code.
