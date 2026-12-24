# Triage Report — SVY-21993

**Subject:** Code audit (client): NG client NPEs and wrong id_token comparison

**Verdict:** PROCEED

## Reported problem
A code audit lists three robustness bugs in `servoy_ngclient` (all paths below are under `servoy_ngclient/src/com/servoy/j2db/server/ngclient/`):
1. `component/EventExecutor.java`: an NPE on `f` when the ScriptMethod for an event is not found.
2. `AngularIndexPageWriter.java`: the `id_token` comparison is `String.equals(String[])`, so it is always false.
3. `property/FoundsetTreeTypeSabloValue.java`: an NPE when the client sends an `UPDATECHECKBOX` value for a foundset that has no tree binding.

Severity is Minor. Fix versions are 2026.12, 2026.3.3 LTS, 2025.3.8 LTS and 2024.3.13 LTS.

## Root-cause assessment
All three are real, but each is narrower than the ticket describes.

1. **EventExecutor, lines 150-156 (the lines the ticket cites are shifted slightly).**
   - When `FormElement.isValidMethodID(eventUUID)` is true and `getScriptMethod` returns null, the code only logs a warning (lines 152-153).
   - Line 156 then runs `formController.isInFindMode() && !Utils.getAsBoolean(f.get(...))`, and `f` is still null.
   - The NPE happens only when the form is in find mode, because `&&` short-circuits otherwise.
   - Without find mode, the code continues with `f == null`. It then presumably fails or misbehaves later when `f` is invoked. I did not read past line 190.
   - The same happens when `eventUUID` is not a valid method ID, because `f` is never assigned.
   - Fix: add a null check on `f` before line 156. After the warning, return null, as the sibling branch does at line 147.
2. **AngularIndexPageWriter, lines 103-108.**
   - `httpSession.getAttribute(ID_TOKEN).equals(parameterMap.get(ID_TOKEN))` compares the session attribute with a `String[]`. The attribute is presumably a `String`. I did not check its type, but the ticket and the code shape both agree on this.
   - The `||` condition therefore reduces to "no method parameter present".
   - If a method parameter (`PARAM_KEY_METHOD` or `m`) is present, `id_token` is never stripped.
   - It is then written into `window.svyData.querystring`, but only when `servoy.ngclient.output.querystring.for.url.rewrite=true` (default false, line 110).
   - The leak is bounded to the token the user's own browser just sent. It is still unintended, and it ends up in an inline script.
   - Fix: compare against the first element, for example `Arrays.asList(values).contains(sessionToken)` or `values[0]`, with a null and length check.
3. **FoundsetTreeTypeSabloValue, lines 222-233.**
   - `bindings.get(foundset.getDataSource())` can return null. It is dereferenced at line 232 (`binding.checkboxvaluedataprovider`), and again at lines 240-253.
   - `fsm.findFoundset(id)` resolves any foundset of the client, not only this tree's foundsets.
   - A client message with a foundset id outside the tree's bindings, such as a crafted message or a stale id, therefore causes an NPE.
   - The NPE is only a failed request. The client is already authenticated and owns those foundsets, so there is no cross-user impact. The CWE-639 label overstates it.
   - Related: `record` can be null in the else branch (line 244 and following, `record.getPK()`) when `recordIndex` is valid but `getRecord` returns null. The `record != null` check at line 232 only guards the first branch. Guard it in the same change.
   - Fix: `if (binding == null) return/skip` right after line 225.

## Ticket premise check
- The problems are in this project's code, and the proposed fixes (return after the warning, compare properly, skip foundsets without a binding) are correct and minimal.
- Nothing in the ticket conflicts with the "Known design decisions" in `AGENTS.md` section 5. None of them touches `SecuritySupport`, `OAuthHandler`, the refresh token, or rate limiting.
- Impact is overstated for items 2 and 3. Item 2 needs a non-default setting. Item 3 needs an authenticated user's own client to send a bad id.
- Item 1 is not only a find-mode NPE. Any path with a null `f` is broken.

## Approaches considered
1. **Apply the three targeted fixes** (null check and return in EventExecutor, array-aware comparison in AngularIndexPageWriter, null-binding guard in the tree) — pros: small and low-risk, matches the ticket. Cons: needs a backport to three LTS branches.
2. **Also restructure the id_token logic** (always strip the token from the querystring) — pros: removes the ambiguity. Cons: changes behavior the 2026-06-06 commit deliberately set up, and the intent is unclear, so it is out of scope.
3. **No code change** — pros: none of the three is exploitable beyond a failed request or an opt-in setting. Cons: these are plain latent bugs with trivial fixes, so there is no good reason to leave them.

## Recommendation
Approach 1. Add a regression test for the AngularIndexPageWriter comparison if the method can be exercised in `servoy_ngclient.tests`. Keep the id_token intent: strip the token when it equals the session token.

## Git history findings
- `EventExecutor` line 156 comes from `87f2290597` (2020, find-mode check). The `else { Debug.warn }` branch was added in `91fae91ca5` (2020) and its message was changed in `e899d29d89` (2025-08-20). The missing return has existed since 2020.
- `AngularIndexPageWriter` lines 102-108 come from `ebcb176513` (Johan Compagner, 2026-06-06). It is a recent change in the lts_2026 line, so the `String` vs `String[]` bug is a regression from that commit, not old behavior.
- `FoundsetTreeTypeSabloValue` lines 222-233 come from `7cd1407d12` (2023-03-03) and `4449d1c7a1` (2023-02-07). The null-binding issue is old.
- No existing triage or spec doc covers these items. The related SVY-21992 report (`13cea7918b`) concerns a different file.

## Questions for the reporter (NEEDS_INPUT only)
None.
