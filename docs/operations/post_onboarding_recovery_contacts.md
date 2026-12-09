# Post-onboarding recovery contacts

## Purpose

Recovery-contact entry is deliberately separated from the essential first-run security setup. After the user completes permissions, recovery codes and the practice response, the dashboard appears first. A required three-step dialog then collects:

1. the phone owner's name;
2. the first trusted contact's name and phone number;
3. the second trusted contact's name and phone number.

The missing phone's own number is not requested or displayed. Both trusted numbers are intended to be called from another phone.

## Behaviour

- The dialog appears only while one or more required recovery-contact fields are blank.
- It cannot be dismissed with Back or by tapping outside.
- Each step validates its fields before continuing.
- Each trusted-contact step presents the name field and a dedicated contact-picker icon in one row. The icon opens Android's contact picker and fills both the visible name and phone fields; manual typing remains available.
- Input hints are vertically centred with explicit horizontal padding on both compact and large screens.
- Saved values immediately populate the editable contacts section in Protection.
- Existing complete contact records do not trigger the dialog.
- An active recovery response always takes priority; the contact dialog is not shown during recovery.

## Manual confirmations

Manufacturer and device-specific checklist items begin selected to reduce setup friction. The accompanying copy explicitly tells the user to untick anything they did not complete or could not find. Android-observable permissions, device-admin, full-screen access and battery-exemption states are never inferred from these checkboxes and continue to display their actual system state.
