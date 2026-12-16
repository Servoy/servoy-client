# Review Summary — SVY-21677: Developer getting unresponsive because of Servoy AI

**Risk: HIGH.** The ticket's own stack runs through the nested `WebCustomType.initCustomTypes` loop (`servoy_shared/.../persistence/WebCustomType.java:430-438`), which the commit does not touch, so the reported hang is probably still reachable.

**Reviewed scope:** servoy-client, branch `release` (also on `origin/master`), commit `19e6951db` "SVY-21677 fix unbounded WebCustomType loop on custom-type array without svyUUID [ai]" (4 files, +773/-2; production change only in `WebComponent.setJson`).

## Manual test plan

**Verifying the fix**
1. Build a persist-mapped custom-type array property (for example tabpanel `tabs`) whose elements have no `svyUUID`. Call `WebComponent.setJson` twice on the same component. Expected: it terminates, the array length is unchanged, and every element has a `svyUUID`.
2. Repeat with a custom-type array that contains an inner custom-type array whose elements have no `svyUUID`. Expected: it terminates. The review expects this to hang on the current code.
3. If available, replay the original agent trace from SVY-21675 against a Developer build. Expected: no CPU spin and no parked `applyPatch` calls.

**Regression checks**
1. Open and save a solution whose forms already carry `svyUUID`. Expected: output unchanged.
2. Run `WebCustomTypeAddChildTest`, `WebCustomTypeOutOfRangeIndexTest`, `WebComponentCloneTest`, `WebComponentCloneMapIsolationTest` and the new `WebComponentSetJsonMissingUuidTest` (fragment tests in `servoy_ngclient.tests`, run as plugin tests).
3. Clone a form with a component whose custom-type properties lack `svyUUID`. Expected: no NPE.

## Possible improvements / follow-ups
- Apply the same back-fill and length snapshot to the nested loop in `WebCustomType.initCustomTypes`, or confirm it is out of scope for this ticket. Add a nested-array case to the new test.
- Confirm the new test fails on the pre-fix code (the spec requires it; the commit does not say it was checked).
- File the `servoy-eclipse` ticket so the MCP patch path always writes `svyUUID` (open question in the spec).
- Open question: which component produced the dump on SVY-21675, AG Grid or the tabpanel `tabs`, and does it have a nested custom-type array?
- The back-fill mutates the caller's JSON without a change notification, so the `.frm` stays UUID-less on disk until something else saves it. This matches the existing cold path and is rated Low.

Release-target check: MATCH (Fix Version 2026.12 resolves to `origin/release`, which contains the commit).

Not verified: no test, build or Spotbugs was run, and the nested-array finding was not proven with a test.
