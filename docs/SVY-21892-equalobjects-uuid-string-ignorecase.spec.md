# Spec: SVY-21892 — Utils.equalObjects UUID vs String comparison ignores case

## 1. Goal
`Utils.equalObjects` must treat a UUID and a String holding the same UUID as equal regardless of the casing of the String, independent of the `ignoreCase` flag. Today the UUID/String branches use a case-sensitive `toString().equals(..)`, which is inconsistent with UUID/UUID and UUID/byte[] (both casing-insensitive via `UUID.equals`) and silently ignores `ignoreCase`.

## 2. Background
### 2.1 Current behaviour
`servoy_shared/src/com/servoy/j2db/util/Utils.java`, `equalObjects(Object, Object, double, boolean)` (line ~2455):
- Lines ~2475-2488: `oldObj` is a UUID; if `obj` is a 36-char String, `oldObj.toString().equals(obj)`.
- Lines ~2489-2502: mirror branch, `obj` is a UUID, `oldObj` a 36-char String, `obj.toString().equals(oldObj)`.
- Both return before `ignoreCase` is read (it is only used in the String/String branch later).

### 2.2 Git history (from triage `docs/SVY-21892-triage.md`)
- UUID branches date from `dea1bac78` (2010) and never changed; `ignoreCase` was added later.
- SVY-21371 (`1a062b24e`, `83f6f8975`, `15a138068`) made UUID rendering casing depend on origin (generated: uppercase, `fromString`: as given, `byte[]`: uppercase), so the case-sensitive comparison now fails more visibly.
- Current behaviour is pinned by `UtilsTest.testUUIDComparedWithAStringIsCaseSensitive`.

### 2.3 Decision
Maintainer comment on the ticket: a UUID compared with a String should effectively compare the two UUIDs, so casing is irrelevant. Approved approach: always case-insensitive for UUID vs String, ignoring the flag. Callers passing `ignoreCase=true` (`RelatedFoundSet.checkForeignKeyValue`, `EditRecordList.isSame`) already intend this. The 2/3-arg overloads (`ignoreCase=false`) become more lenient for UUID vs String (intended behaviour change).

## 3. Design
### 3.1 Comparison
In both UUID/String branches replace `.equals` with a case-insensitive comparison of the 36-char String:
```java
return oldObj.toString().equalsIgnoreCase((String)obj);   // first branch
return obj.toString().equalsIgnoreCase((String)oldObj);   // second branch
```
`equalsIgnoreCase` on the canonical 36-char form is equivalent to comparing the parsed UUIDs for valid input and avoids a parse/exception for invalid strings (a non-matching or malformed string simply returns false). Keep the existing length-36 guard; other Strings fall through to `oldObj.equals(obj)` as before. Do not change the byte[] branches or the `ignoreCase` handling elsewhere.

### 3.2 Javadoc
Add javadoc to all four `equalObjects` overloads (the 2-, 3- (boolean), 3- (double) and 4-arg ones) stating: when one argument is a `UUID` and the other a 36-character `String`, the comparison always ignores case, regardless of `ignoreCase`; `ignoreCase` only affects String/String comparison (and arrays/elements thereof). Keep the existing `//null,null == true` comment.

## 4. Implementation plan
1. Edit `servoy_shared/src/com/servoy/j2db/util/Utils.java`: the two UUID/String branches per 3.1; add javadoc per 3.2. Use eclipse-coder tools; update the existing "compare UUID and String" comments to mention case-insensitivity.
2. Edit `servoy_shared.tests/src/test/java/com/servoy/j2db/util/UtilsTest.java` (lines ~630-652): rename `testUUIDComparedWithAStringIsCaseSensitive` to `testUUIDComparedWithAStringIgnoresCase`, update its javadoc (mention SVY-10002 context and SVY-21892: comparison is case-insensitive), flip line 643 and 651 to `assertTrue` (messages updated). Keep the byte[] assertions.
3. Add tests in `UtilsTest`:
   - both argument orders: `equalObjects(uuid, lower)`, `equalObjects(lower, uuid)`, `equalObjects(uuid, upper)`, `equalObjects(upper, uuid)`, with `ignoreCase` false and true (also the 3-arg double overload).
   - non-matching: a different UUID's string (36 chars, both cases, both orders) returns false; a 36-char non-UUID string returns false; a string of another length returns false.
4. Run `UtilsTest` (verify how: tests live in the `servoy_shared.tests` fragment, class suffix `*Test`; use eclipse-ide `runClassTests`, fall back to `eclipse-pde runJUnitPluginTestClass` if it needs the OSGi runtime). Run `getCompilationErrors` on both projects after edits.
5. Check Spotbugs-clean changes; no MANIFEST/pom changes needed.
6. Commit subject must contain `SVY-21892` and end with ` [ai]`.

## 5. Acceptance criteria
- [ ] `equalObjects(uuid, uuid.toString().toLowerCase())` and `(…, true)` return true, in both argument orders.
- [ ] `equalObjects(uuid, otherUuidString)` returns false in both orders, with any casing.
- [ ] Non-36-char strings and 36-char non-UUID strings do not match and do not throw.
- [ ] UUID/byte[] and String/String behaviour unchanged (String/String still honours `ignoreCase`).
- [ ] Javadoc on all four overloads documents the rule.
- [ ] Renamed/updated and new tests pass; no compile errors.

## 6. Out of scope
- Changing `UUID.toString()` casing or SVY-21371 behaviour.
- Changing callers (`RelatedFoundSet`, `EditRecordList`) or adding a dedicated UUID compare helper.
- Making the String/String branch or array handling differ.

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Ticket text says the case-sensitive default "must not change"; maintainer comment implies it should. Spec follows the maintainer (approved approach 1). | Orchestrator/maintainer | resolved (approved) |
| Exact run mechanism of `UtilsTest` (runClassTests vs plugin test) | Implementer | open |
