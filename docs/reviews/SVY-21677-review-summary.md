# Review Summary — SVY-21677: Developer getting unresponsive because of Servoy AI

**Risk: LOW** (re-reviewed after the second commit). The first commit missed the nested loop that the ticket's stack runs through. The second commit fixes it, and its tests fail on the old code and pass on the new.

**Reviewed scope:** servoy-client, branch `release`.
- `19e6951db` fixes `WebComponent.setJson` (first review round).
- `4d000cd4f` back-fills `svyUUID` and snapshots the array length in `WebCustomType.initCustomTypes` (second round). It adds two `NestedArrayBranch` tests to `WebComponentSetJsonMissingUuidTest`.

## What the first round found
The ticket's stack runs `WebComponent.initCustomTypes` → `WebCustomType.<init>:183` → `WebCustomType.initCustomTypes:434` → `<init>:120`. The top-level elements already had a UUID. The nested loop did not, so each pass inserted a new element into the array and the loop never ended. The first commit only changed `WebComponent.setJson`, so the reported hang was still reachable.

## Second round (`4d000cd4f`)
- `WebCustomType.initCustomTypes` (`WebCustomType.java:428-448`) now snapshots the array length and stamps a random `svyUUID` into elements that lack one, before `createNewInstance`. The constructor's lookup (`:126`) then finds the element and no longer inserts a new one.
- Every array loop that calls `createNewInstance` now back-fills: `WebComponent.java:311`, `:536` and `WebCustomType.java:443`. The object-branch calls (`WebComponent.java:286`, `:519`, `WebCustomType.java:424`) can pass a null UUID, but they reuse the existing JSON object, so they cannot grow an array.

## Tests run (this session, plain JUnit console launcher on the Eclipse-built `bin` classes)
- `WebComponentSetJsonMissingUuidTest`: 6 of 6 pass, including the two new nested tests.
- Whole `com.servoy.j2db.persistence` test package: 87 of 87 pass.
- The new nested tests were run against the pre-fix `WebCustomType` (`4d000cd4f^`). Both timed out after 5000 ms (the unbounded loop), and the other 4 passed. They fail without the fix and pass with it.
- Not run: the tests as Tycho plugin tests, a full build, or Spotbugs.

## Manual test plan

**Verifying the fix**
1. Open a Developer build and apply a patch (MCP `applyPatch`) that writes a custom-type array nested inside a custom-type element, with no `svyUUID` on the inner elements (for example tabpanel `tabs`, or a grid's column groups). Expected: no CPU spin, and the patch finishes.
2. If available, replay the original agent trace from SVY-21675 against a Developer build. Expected: no spinning ForkJoinPool worker and no parked `applyPatch` calls.

**Regression checks**
1. Open and save a solution whose forms already carry `svyUUID`. Expected: output unchanged.
2. Run `WebCustomTypeAddChildTest`, `WebCustomTypeOutOfRangeIndexTest`, `WebComponentCloneTest` and `WebComponentCloneMapIsolationTest` as plugin tests (they are part of the 87 that passed in the plain run).
3. Clone a form whose component has custom-type properties without `svyUUID`. Expected: no NPE.

## Possible improvements / follow-ups
- The back-fill changes the caller's JSON without a change notification, so a `.frm` stays UUID-less on disk until something else saves it. This matches the existing cold path and is unlikely to matter.
- File the `servoy-eclipse` ticket so the MCP patch path always writes `svyUUID` (open question in the spec). Without it, the producer still writes UUID-less JSON.
- Open question: which component produced the dump on SVY-21675 (AG Grid or tabpanel `tabs`)? The nested case is now covered either way.

Release-target check: MATCH (Fix Version 2026.12 resolves to `origin/release`, which contains both commits).
