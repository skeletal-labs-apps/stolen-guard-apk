# UI recovery workflow

## Purpose

The interface keeps routine protection status visible while hiding sensitive or infrequent controls until they are needed.

## Home screen

- The hero area states whether protection is armed, paused, requires setup, or is actively recovering.
- Readiness lists every required Android capability and marks any item needing attention.
- Once codes are saved, the code fields collapse. **Change recovery codes** reveals them with a 320 ms eased transition.
- Safeguard buttons open the relevant Android settings. They do not imply a permission was granted until readiness confirms it.
- **Run recovery drill** remains visually separate from configuration to reduce accidental activation.

## Recovery screen

- The screen uses a distinct danger atmosphere and cannot be captured because `FLAG_SECURE` is active.
- The alarm continues until the correct stop PIN is entered.
- Five incorrect stop attempts impose a 60-second delay.

## Operator checks

After installation, confirm the status pill, readiness count, collapsed code form, settings actions, recovery drill, wrong-PIN throttle, and correct-PIN stop behavior on the target device.

This build is **Internal Test Only**.
