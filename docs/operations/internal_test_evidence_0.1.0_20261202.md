# Stolen Guard 0.1.0 internal-test evidence — 2 December 2026

## Candidate 1 — rejected

- Artifact: `internal-test/0.1.0-20261202/stolen-guard-internal-test.apk`
- SHA-256: `AE7CF52FD4B07817C19BBF43FFB6ED675F908F7ECDB2FD3F6B4D66EFAA9CF3AD`
- Size: 10,181,097 bytes
- Unit tests: passed before build
- Android lint: passed before build
- Installed unchanged on Samsung SM-A055F, Android 14: yes
- Result: **Rejected. Do not distribute.** Exact-artifact smoke testing found an unwanted platform action bar caused by the API-29 theme override.

Candidate 1 remains immutable as failure evidence. It must not be replaced or promoted.

## Candidate 2 — rejected

- Artifact: `internal-test/0.1.0-20261202-r2/stolen-guard-internal-test.apk`
- SHA-256: `C78A125B6EE00686AA998FE2B5E244A2C122861076F6E8AFAC69CBF7B0BF68E8`
- Unit tests: passed
- Android lint: passed
- Installed unchanged on Samsung SM-A055F, Android 14: yes
- Startup crash check: passed
- No-action-bar UI regression check: passed
- Preserved onboarding progress after update: passed
- Missing practice launch and Owner PIN stop: passed
- Result: **Rejected. Do not distribute.** The recovery interface retained superseded credential names, and Add Guardian had no active click handler.

Candidate 2 remains immutable as failure evidence. It must not be replaced or promoted.

## Candidate 3 — pending device verification

- Artifact: `internal-test/0.1.0-20261202-r3/stolen-guard-internal-test.apk`
- SHA-256: `6DDFFBDA0E10D380169D0CF161FB8D300E18D949667D1A2CB95A7757BD389427`
- Size: 10,181,097 bytes
- Unit tests: passed
- Android lint: passed
- APK assembly: passed
- Guardian correction: Add Guardian now opens the existing editor; initial rendering and Edit/Pause/Enable/Remove remain wired
- Credential terminology: app UI now consistently uses Recovery Code and Owner PIN
- Device installation: pending; the test phone disconnected before ADB installation
- Status: **Internal Test Only. Do not distribute yet.**

Remaining gates include installing this exact hash, verifying the Guardian editor, Missing and Stolen drills, real `MISSING ####` and `STOLEN ####` SMS activation, lock-screen visibility, alarm/torch behaviour, Owner PIN stop, and a post-test fatal-crash check.

## Candidate 4 — pending device verification

- Artifact: `internal-test/0.1.0-20261202-r4/stolen-guard-internal-test.apk`
- SHA-256: `AC84AA12F852011D84692450690E419B956BD9D46D103905CDC7022FAD3A5F21`
- Size: 10,181,097 bytes
- Unit tests: passed
- Android lint: passed
- APK assembly: passed
- Includes candidate 3 corrections plus the visible Support message-type dropdown chevron
- Status: **Internal Test Only. Do not distribute yet.**

Candidate 4 supersedes candidate 3 for continued testing. It must be installed and tested unchanged; the remaining functional and real-SMS gates are unchanged.

## Candidate 5 — active internal-test candidate

- Artifact: `internal-test/0.1.0-20261202-r5/stolen-guard-internal-test.apk`
- SHA-256: `595B99A67033B4FFE8023585F4A5E053ED5F3F409803598AD82FEF4B1DE3450A`
- Unit tests: passed
- Android lint: passed
- APK assembly: passed
- Installed unchanged on Samsung SM-A055F, Android 14: yes
- Add Guardian editor: passed on device (Name, Phone number, Relationship, Cancel, Save)
- Support message-type chevron: visually passed on device
- Support multiline hint wrapping and padding: visually passed on device
- Protection credential heading: verified as Recovery Code & Owner PIN
- Immediate post-install fatal-crash check: passed
- Status: **Internal Test Only. Do not distribute yet.**

Candidate 5 supersedes candidates 3 and 4 for continued testing. Remaining gates include both practice modes, real `MISSING ####` and `STOLEN ####` SMS activation, lock-screen visibility, alarm/torch behaviour, Owner PIN stop, and a final post-test crash check.

### User-reported functional test result

On 2 December 2026, the device owner reported that the practice flows and real SMS recovery activation were exercised successfully. This is recorded as user-observed evidence, not as an independently automated assertion. A later security refinement removes all dial, text, and copy actions from the locked recovery contact cards, so a new candidate and focused regression test are required before approval.

## Candidate 6 — active internal-test candidate

- Artifact: `internal-test/0.1.0-20261202-r6/stolen-guard-internal-test.apk`
- SHA-256: `F9390E026049287F7600AB8326608DBB4C57C3101EF45A23CCB27BA7FB890EF7`
- Unit tests: passed
- Android lint: passed
- APK assembly: passed
- Installed unchanged on Samsung SM-A055F, Android 14: yes
- Locked recovery contact behavior: dial, text, copy, action dialog, and Contact Owner button removed from source and layout
- Finder guidance: explicitly instructs use of another phone
- Focused STOLEN-screen regression after contact-action removal: passed, as reported by the device owner
- Final Android fatal-crash log check: passed; no `AndroidRuntime` fatal entry was returned
- Status: **Approved as the current Internal Test Only candidate. Not approved for public or production release.**

Candidate 6 supersedes candidate 5. The device owner confirmed completion of the focused regression test after the contact-action security change. The installed artifact remained connected for the final fatal-crash check. Any later source change requires a new immutable candidate, checksum, installation, and regression record.
