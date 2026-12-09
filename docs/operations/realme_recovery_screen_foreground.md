# Realme and ColorOS recovery-screen foreground handling

Realme UI and related ColorOS-family software can suppress a background activity even after a valid recovery SMS activates the foreground alarm service. A full-screen notification is also not guaranteed to take over an already unlocked, actively used screen.

Stolen Guard therefore uses layered presentation: the verified SMS receiver requests the recovery activity immediately while processing the system SMS broadcast, the foreground recovery service retries the approved foreground paths at 0, 0.7, 1.8, 4 and 8 seconds, and the high-importance full-screen notification remains as the user-visible fallback. Every retry performs a direct activity request, refreshes the full-screen alarm notification and sends its recovery pending intent. Android 14 and later also receives the explicit background-activity-start option. The manufacturer setup page routes Realme, Oppo and OnePlus users to the system overlay/background-pop-up control where available.

This does not claim that Android or every manufacturer must honor an activity takeover. The persistent notification remains available when the OS denies it. Test both screen-on and screen-off states after reboot on each ColorOS-family release candidate.
