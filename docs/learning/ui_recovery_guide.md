# Understanding the Stolen Guard interface

The home screen is intentionally arranged in the order an owner needs it: current protection state, device readiness, recovery command setup, Android safeguards, then the optional test drill.

## Reading the state

- **Armed** means a correctly formatted `STOLEN ####` SMS can start recovery.
- **Disarmed** means the saved configuration remains, but SMS recovery is paused.
- **Setup required** means recovery codes have not been saved.
- **Recovery active** means the local alarm workflow is running.

## Recovery codes

The four-digit trigger code travels in the SMS. The stop PIN is at least six digits and is entered only on the protected phone. Saved values are represented by salted hashes; the app does not display them later.

The form collapses after setup so the everyday screen stays calm. Use **Change recovery codes** to reveal it again.

## Readiness

A permission button opens Android's system-controlled screen. Return to Stolen Guard and confirm the readiness item says **READY**. Granting every item gives the most reliable behavior, but Android and manufacturer restrictions still apply.

Always use the recovery drill before relying on the app. This build is **Internal Test Only**.
