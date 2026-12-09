# Onboarding diagnostics and support operations

## Setup disclosure

The final onboarding page explains two separate connectivity purposes:

- Security update checks continue whenever internet is available.
- Analytics and Crashlytics remain optional and are enabled only when the user turns on **Allow anonymous diagnostics**.

The switch starts off. It is visually marked as recommended, and the decision is saved before onboarding completes. Skipping the introductory pages moves directly to this disclosure instead of bypassing it. The same choice remains reversible under More.

## Support submissions

The support modal accepts a category (`suggestion`, `issue` or `question`), an optional reply address and a message of 10–2,000 characters. It also records the Firebase installation ID, app version, manufacturer/model and server timestamp. Users are explicitly warned not to submit codes, SMS content or sensitive contact details.

Submissions write to the Firestore collection `support_submissions`. Client access is create-only; client reads, edits and deletions are denied. Deploy `firestore.rules` before testing.

The Firebase Console Firestore data viewer is the initial private operations dashboard. Do not expose a public or unauthenticated web dashboard. A dedicated dashboard requires authenticated Skeletal Labs administrator accounts, least-privilege server-side reads and audit logging.

## Production hardening

Direct unauthenticated Firestore creation is suitable only for Internal Test builds. Before external distribution, enable and enforce Firebase App Check for Firestore, verify Play Integrity compatibility for the chosen distribution route, test rate limiting/abuse handling and document retention/deletion periods.

Debug builds use Firebase's App Check debug provider. Debug tokens are device/build credentials: register them only in Firebase Console, never place them in source, documentation, screenshots or release artifacts. Release builds use the Play Integrity provider and require the approved release-signing SHA-256 to be registered in Firebase. For exclusively outside-Play distribution, configure App Check so `PLAY_RECOGNIZED` and `LICENSED` are not required while device integrity remains required.

Firestore baseline App Check enforcement was enabled and verified on the Samsung SM-A055F Internal Test device: a support write completed through the registered debug provider after enforcement, with no App Check or Firestore rejection. Replay protection remains disabled. This evidence applies only to the debug build and does not approve a release artifact.
