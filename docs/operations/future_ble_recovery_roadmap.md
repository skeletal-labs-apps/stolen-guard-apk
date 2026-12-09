# Future BLE recovery roadmap

BLE community recovery is intentionally excluded from the current offline release. The present release must first pass STOLEN, MISSING, lock-screen, reboot and no-internet acceptance tests.

## Proposed future architecture

1. A recovery-active phone advertises a short-lived, rotating opaque identifier.
2. A nearby opted-in Stolen Guard installation scans for matching recovery beacons.
3. The detecting phone encrypts a sighting for the verified owner and uploads it when connected.
4. The relay service stores only the opaque beacon, encrypted sighting, time and abuse-control metadata.
5. A verified owner decrypts sightings through a future recovery portal.

## Mandatory safeguards

- Explicit opt-in for both advertising and community relaying.
- Rotating identifiers that cannot be used as permanent device identifiers.
- End-to-end encryption; the relay must not learn the recovered device identity or precise sighting content.
- Ownership proof before a beacon can be searched.
- Anti-stalking warnings, rate limits, anomaly detection and revocation.
- Short retention and owner-controlled deletion.
- Nearby Devices and location permissions requested only when the feature is enabled.
- Battery measurements across Samsung, Pixel, Xiaomi, Tecno and Infinix before release.

This document is a roadmap, not a claim that BLE recovery currently exists.
