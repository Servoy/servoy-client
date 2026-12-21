# Review Summary — SVY-21905: Column values overwritten when lookup's global relation's variable changes

**Risk: MODERATE.** The fix intentionally stops lookups from refreshing when a global or scope variable of their relation changes. Customer solutions that relied on that refresh will behave differently, with no signal, on the 2026.3.3 LTS patch line.

Reviewed: `servoy-client` commit `62b33e080c` (on master, `origin/release`, `origin/lts_2026`).

Release target: MATCH. Fix Versions 2026.12 (`origin/release`) and 2026.3.3 LTS (`origin/lts_2026`, tag `2026.3.3`) contain the commit. Jira still lists 2026.3.3 LTS as unreleased although the tag exists.

## Manual test plan

**Verifying the fix**
1. Open the `testLookup.servoy` sample from the ticket in the NG client and select an order with `shipcity` filled.
2. Change the global through the dropdown. `shipcity` must stay unchanged and the record must not enter edit mode.
3. Change the record column `custid`. The column-based lookup (`custcity`) must re-run.

**Regression checks**
1. Create a new record. Lookups must still be filled on creation.
2. Call `foundset.relookup()` and `controller.relookup()`. The values must update.
3. Related foundsets and components bound to the relation must still refresh when the global changes.
4. On `release` or `lts_2026`, in the smart client and headless client, repeat the fix scenario and a nested lookup (`relA.relB.col`) with a column change.
5. A lookup whose relation uses only globals must fill on creation and not change afterwards.

Automated: `DataAdapterListLookupTest` in `servoy_ngclient.tests` (not run during the review).

## Possible improvements / follow-ups
- Confirm the product decision for the LTS behaviour change and add a release note (both still open in the spec).
- The shared path (`RelookupAdapter`, shared `DataAdapterList`, only on release and lts_2026) has no automated test. Nested lookups are untested.
- Check that a UI-driven global change fires the same event as `getGlobalScope(...).put(...)` used in the new test.
- The spec lists the `RelookupAdapter` guard as implemented in one section and as an open question in another.
- On master the shared files were deleted by `ccea5d0c24` (SVY-21958). Later merges of release/lts changes to those files into master will conflict.
