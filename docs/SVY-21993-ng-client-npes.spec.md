# Spec: SVY-21993 — Code audit (client): NG client NPEs and wrong id_token comparison

## 1. Goal
Fix three latent robustness bugs in `servoy_ngclient` (approved approach 1 of `docs/SVY-21993-triage.md`):
1. NPE / continued execution with a null `Function f` in `EventExecutor` when the script method is not found.
2. Wrong `id_token` comparison (`String` vs `String[]`) in `AngularIndexPageWriter`.
3. NPE in `FoundsetTreeTypeSabloValue` for an `UPDATECHECKBOX` message whose foundset has no tree binding (and a null `record` in the else branch).

All paths below are under `servoy_ngclient/src/com/servoy/j2db/server/ngclient/`.

## 2. Background
- All three are real but narrow. See the triage report for the root-cause assessment.
- Item 1: only a failed event, but any path with `f == null` is broken (not just find mode).
- Item 2: regression from commit `ebcb176513` (2026-06-06, lts_2026 line). The querystring is only output when `servoy.ngclient.output.querystring.for.url.rewrite=true` (default false).
- Item 3: old (2023). Impact is a failed request from an authenticated client.
- No item touches the "Known design decisions" in `AGENTS.md` section 5.
- Fix versions: 2026.12, 2026.3.3 LTS, 2025.3.8 LTS, 2024.3.13 LTS (item 2 only exists on the lts_2026 line and newer; confirm on backport).

### Git history
- `EventExecutor` line 156: `87f2290597` (2020, find-mode check). The `else { Debug.warn }` branch: `91fae91ca5` (2020), message changed in `e899d29d89` (2025-08-20). The missing return dates from 2020.
- `AngularIndexPageWriter` lines 102-108: `ebcb176513` (2026-06-06).
- `FoundsetTreeTypeSabloValue` lines 222-233: `7cd1407d12` (2023-03-03), `4449d1c7a1` (2023-02-07).

## 3. Design

### 3.1 EventExecutor (`component/EventExecutor.java`, ~lines 150-156)
Current: when the script method is not found (or `eventUUID` is not a valid method id), `f` stays null. The `else` branch (lines 150-154) only logs a warning. Line 156 then dereferences `f` when the form is in find mode.
Change: after the `Debug.warn(...)` in the else branch add `return null;`, mirroring the sibling branch at line 147. Because the invalid-method-id case also leaves `f` null, add a defensive guard before line 156: `if (f == null) return null;` (log a warning only if the else branch did not already log, to avoid duplicate logs; the simplest form is to put the `return null` in the else branch and add a silent guard for the invalid-id path with its own `Debug.warn`). Verify the structure of the enclosing `if (FormElement.isValidMethodID(eventUUID))` before editing (lines before 120 were not re-read by this spec).

### 3.2 AngularIndexPageWriter (`AngularIndexPageWriter.java`, lines 102-108)
Current: `httpSession.getAttribute(ID_TOKEN).equals(parameterMap.get(ID_TOKEN))` compares the session attribute (a `String`, set from `showLogin.getToken()` in `AngularIndexPageFilter` lines 122/141 and `CloudStatelessAccessManager` line 530) with a `String[]`. Always false.
Change: keep the condition structure (strip `id_token` when there is no method parameter, or when the request token equals the session token). Replace the comparison with an array-aware one:
- Extract a package-private static helper, e.g. `static boolean isSessionIdToken(HttpSession session, Map<String, String[]> parameterMap)`, returning true when `session != null`, the session attribute is non-null, `parameterMap.get(ID_TOKEN)` is non-null and non-empty, and the session attribute `.equals(values[0])` (use `Arrays.asList(values).contains(sessionToken)` if multiple values should match; `values[0]` is sufficient since the filter reads a single token).
- Use `Objects.toString`/`instanceof String` safe comparison so a non-String attribute does not throw.
- Do not restructure the rest of the id_token logic (approach 2 is out of scope).

### 3.3 FoundsetTreeTypeSabloValue (`property/FoundsetTreeTypeSabloValue.java`, lines 222-257)
- After `bindings.get(foundset.getDataSource())` (line 225) add: if `binding == null`, skip (do nothing; this is inside nested ifs, so fold it into the condition, e.g. `if (binding != null && foundset.getSize() > 0)`).
- In the else branch (line 238 onward) guard against a null `record`: the else branch is taken when `record == null` too, then `record.getPK()` throws. Change to `else if (record != null)` (keeping the existing behavior for non-null records).

## 4. Implementation plan
1. `EventExecutor.java`: add `return null;` after the "Couldn't find the ScriptMethod" warning; add a null guard for `f` before the find-mode check at line 156 (covers invalid method id).
2. `AngularIndexPageWriter.java`: add the package-private static helper `isSessionIdToken(...)`, and use it in `generateStartupData` in place of lines 104-105. Add `java.util.Arrays`/`Objects` imports only if used.
3. `FoundsetTreeTypeSabloValue.java`: add the `binding != null` guard and the `record != null` guard in the else branch.
4. No new tests are committed on this lts_2026 branch. `FoundsetTreeTypeSabloValueTest` (on master, `servoy_ngclient.tests/.../property/`) is considered sufficient for item 3. Additional tests (e.g. for the `isSessionIdToken` helper: equal token, different token, null session/attribute, missing parameter, empty array) are written and pushed on master later, when lts_2026 is merged to master. Tests are not part of this commit.
5. Run `getCompilationErrors` and the quick-fix loop; run the new test via `runJUnitPluginTests`. Check Spotbugs top-two severities on the changed files.
6. Commit subject: `SVY-21993 fix NG client NPEs and id_token comparison [ai]`.

## 5. Acceptance criteria
- [ ] With a null script method (and with an invalid method id), `EventExecutor` logs a warning and returns null, with or without find mode; no NPE.
- [ ] `AngularIndexPageWriter` strips `id_token` from the generated querystring parameters when the request token equals the session token, also when `m`/`method` is present.
- [ ] `id_token` is still stripped when no method parameter is present (existing behavior).
- [ ] A different or missing token with a method parameter keeps `id_token` (existing behavior, unchanged).
- [ ] `UPDATECHECKBOX` for a foundset without a binding is ignored without exception.
- [ ] `UPDATECHECKBOX` with a null record in the else branch does not throw.
- [ ] No compilation errors; no new blocking Spotbugs findings. (Unit tests are deferred to master, see 4.4.)

## 6. Out of scope
- Restructuring the id_token logic (e.g. always stripping the token).
- Changes to `SecuritySupport`, `OAuthHandler`, refresh token handling, or rate limiting.
- Restricting `fsm.findFoundset(id)` to the tree's own foundsets.
- Backport work itself (listed under fix versions, handled separately).

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Does `ebcb176513` exist on the 2025.3 and 2024.3 branches, or only lts_2026 and newer (is item 2 relevant there)? | Developer | Open, check during backport |
| Is `Debug.warn` or `Debug.error` preferred for the invalid-method-id case in EventExecutor? | Developer | Resolved: use `Debug.warn` |
| Can `FoundsetTreeTypeSabloValue` item 3 be unit tested cheaply? | Developer | Assumed no; no test planned |
