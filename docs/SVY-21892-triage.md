# Triage Report — SVY-21892

**Subject:** Utils.equalObjects ignores the ignoreCase flag when comparing a UUID with a String

**Verdict:** PROCEED

## Reported problem
`Utils.equalObjects(Object, Object, double, boolean ignoreCase)` (`servoy_shared/src/com/servoy/j2db/util/Utils.java:2455`) returns `false` for `equalObjects(uuid, uuid.toString().toLowerCase(), true)`. The two UUID branches (`Utils.java:2475-2488` and `2489-2502`) compare `toString().equals(String)` and return before `ignoreCase` is read. The String/String branch (`Utils.java:2610-2613`) does honour the flag, so the same call behaves differently depending on whether one side is a UUID. The problem is real and reproducible by reading the code.

## Root-cause assessment
- Confirmed by reading the code: both UUID/String branches use `String.equals`, and `ignoreCase` is only consulted at line 2610, after those branches have already returned.
- Casing of a UUID string is a rendering concern. `UUID.toString()` (`UUID.java:339-347`) uses a `lowerCase` flag: generated UUIDs render uppercase, `fromString` keeps the casing it was given, and `UUID.equals` (`UUID.java:391-399`) compares only the msb/lsb bits, so it ignores casing. The UUID/byte[] branch therefore already ignores casing, while the UUID/String branch is case-sensitive. That is an inconsistency inside the UUID branch itself.
- Existing callers that pass `ignoreCase=true`:
  - `RelatedFoundSet.checkForeignKeyValue` (`RelatedFoundSet.java:799`, `806`): foreign key vs where-arg matching.
  - `EditRecordList.isSame` (`EditRecordList.java:1325`): `equalObjects(pkObject, value, 0, true)`, guarded by `UUID_COLUMN` and commented "same uuids are the same even if not the same object". The intent there is clearly to treat the same UUID as equal, so a casing-only difference should match.
  - Tests in `UtilsTest` (lines 59-61 and 142) do not involve UUID/String.
  - No production caller found that passes `true` and relies on UUID/String being case-sensitive. The 2-arg and 3-arg overloads (`ignoreCase=false` path) are the ones used by record-change detection.
- Comment on the ticket (Johan Compagner, 2026-12-07): "it should kind of try to make a uuid of that string and then compare the 2 uuids", i.e. a UUID compared with a String should always ignore case, regardless of the flag.

## Ticket premise check
The ticket proposes three options and says "the case-sensitive default is correct and must not change". The maintainer comment contradicts that last point. It says UUID vs String should always be case-insensitive, because the same UUID in different casing is the same value (consistent with `UUID.equals` and the UUID/byte[] branch). That is a fourth option, "always ignore case for UUID vs String", which is neither option 1 (honour the flag) nor option 2 (document it). The bug as described (flag silently ignored) is a symptom. The real inconsistency is that UUID/String is case-sensitive while UUID/UUID and UUID/byte[] are not.

## Approaches considered
1. Always compare UUID vs String case-insensitively, ignoring the flag (maintainer's direction). Use `equalsIgnoreCase` on the 36-char string, or parse via `UUID.fromString` and compare UUIDs, and return false on `IllegalArgumentException`. Pros: consistent with `UUID.equals` and the byte[] branch, no caller needs to know about the flag, matches the intent of `EditRecordList.isSame`. Cons: changes the default (`ignoreCase=false`) behaviour: `equalObjects(uuid, lowerCaseString)` goes from false to true, which contradicts the ticket text; affects every caller of the 2/3-arg overloads (record-change detection). Needs `UtilsTest.testUUIDComparedWithAStringIsCaseSensitive` updated (lines 643 and 651).
2. Honour the flag only (ticket option 1): `ignoreCase ? equalsIgnoreCase : equals`. Pros: smallest runtime change, default untouched. Cons: keeps the inconsistency with UUID/UUID and UUID/byte[], and contradicts the maintainer comment. `RelatedFoundSet` and `EditRecordList` (both pass `true`) become looser anyway.
3. Document only (ticket option 2) / dedicated helper (option 3). Pros: no behaviour change. Cons: leaves a trap in the API; does not match the maintainer's view.
4. No code change needed. Pros: zero risk. Cons: the inconsistency and the silently ignored flag remain; the maintainer's comment says the flag being ignored is acceptable only because the comparison should always ignore case, which the code does not do.

## Recommendation
PROCEED with approach 1, following the maintainer comment: in both UUID branches, a String of length 36 is compared case-insensitively (UUID vs String), independent of `ignoreCase`. Add a javadoc line to the `equalObjects` overloads stating that UUID vs String comparisons always ignore case. Update `UtilsTest.testUUIDComparedWithAStringIsCaseSensitive` (rename, and flip the assertions at lines 643 and 651 to `assertTrue`), and add tests for both argument orders plus a non-matching UUID string.

One point for the human decision: the ticket text says the case-sensitive default "must not change", but the maintainer comment implies it should. If the ticket author's constraint wins, fall back to approach 2. The orchestrator should confirm this before the spec phase.

## Git history findings
- The UUID branches come from `dea1bac78` (Jan Blok, 2010-06-05) and have not changed since; the `ignoreCase` parameter was added later and the UUID branches were never updated.
- Recent casing work on `UUID.java` is SVY-21371: `1a062b24e` (2026-09-23), `83f6f8975` (2026-11-27), `15a138068` (2026-11-30). Those made UUID rendering casing depend on origin (generated: uppercase, `fromString`: as given, `byte[]`: uppercase again). That is why a UUID vs String comparison can now fail purely on casing.
- No prior spec for SVY-21892 in `docs/`. The current behaviour is pinned by `UtilsTest.testUUIDComparedWithAStringIsCaseSensitive` (`servoy_shared.tests/src/test/java/com/servoy/j2db/util/UtilsTest.java:636-652`).
