# UI and recovery refinement pass

## Scope

This pass replaces the circular Guard Health gauge with a bold seven-segment progress bar, makes the recovery stop button unavailable until the owner enters a value, and presents the three recovery contacts in a horizontally scrollable contact rail. Each visible contact opens the existing Call, Text, or Copy confirmation actions.

Protection section headers use a vector chevron rather than font glyphs. Recovery-code changes require the existing **Your Key**, state when the codes were last changed, and require explicit confirmation because the old SMS commands stop working immediately after replacement. There is no arbitrary weekly lockout: an owner must be able to replace a compromised code immediately.

The More screen now offers an explicit light-appearance override, an unambiguous support message-type chooser, and a dedicated About page. The device card no longer uses the redundant `LOCAL-FIRST` eyebrow. Back navigation returns nested and main pages toward Home; pressing Back on Home and choosing Close app both present a confirmation dialog. Protection remains active after the UI closes.

## Release label

`Internal Test Only` remains visible. It must not be removed until the executable release gates, exact-artifact tests, signing, hashes, manifests, evidence records, and distribution controls are complete.

## Acceptance checks

1. Verify the seven segments animate smoothly and the label/percentage remain legible in light and dark appearance.
2. Verify Stop recovery is dimmed and disabled with an empty field, then enables after any input.
3. Swipe through owner and two alternative contacts; verify each action menu uses the correct number.
4. Verify a code change rejects an incorrect current Your Key, confirms the new Alarm Bell, and records the change date.
5. Verify Back from About returns to More, Back from any main tab returns Home, and Back from Home requests confirmation.

