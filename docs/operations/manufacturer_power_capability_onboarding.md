# Manufacturer power capability onboarding

Status: Internal Test Only.

## Detection model

Stolen Guard uses native Android build identity and PackageManager intent resolution during onboarding. A manufacturer power-protection step is created only for a conservatively allowlisted manufacturer with a resolvable Security settings destination. The initial registry covers Samsung, Realme, Oppo, and OnePlus.

This is capability routing, not privileged state inspection. Android does not expose a public API that lets a third-party app read or change protected options such as **Require password to power off**. Stolen Guard therefore never labels this safeguard as system-verified.

## Verification states

- `UNKNOWN`: guidance is available but the owner has not completed the test.
- `VERIFIED_BY_OWNER`: the owner reports that a locked-phone power-off attempt required authentication.
- `UNAVAILABLE_ON_DEVICE`: the expected option was not present on that model or software build; the onboarding page is not shown again.

The owner must open the manufacturer settings, enable the option, lock the phone, attempt normal power-off, and record the result. Device Owner Fortified Lock Shield remains a separate capability.

## Expansion rule

Do not add a manufacturer based on guesswork. Add it only after identifying an appropriate protected setting and testing at least one representative device. Model-specific exceptions must be allowed to mark the feature unavailable.

