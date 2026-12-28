# Triage Report — SVY-21997

**Subject:** Code audit (client): low priority - legacy crypto and dev/test code

**Verdict:** PROCEED

## Reported problem

A GitHub code audit (run 50281284569, master 9ce6d78) raised six low-priority items. The ticket asks to decide per item: fix, document, or close.

1. `CryptUtils.createCipher()` (MD5-derived AES key, ECB).
2. `Utils.calculateMD5HashBase64()` / `calculateMD5HashBase16()` (the parameter is named `password`).
3. `servoy_ngclient/client_tests/lib/jquery.js` (old jQuery, prototype pollution).
4. `ProfileData.toXML` / `DataCallProfileData.toXML` do not escape attribute values.
5. `DeveloperPreferences` dummy authentication defaults to true.
6. SecuritySupport, Settings and OAuthHandler: already declared known design decisions.

## Root-cause assessment

None of these is a production vulnerability. Each item is a finding in legacy, developer-only or non-credential code.

1. **createCipher.** The method is already `@Deprecated`. Its only caller is `CryptUtils.decryptLegacy`, which `fileDecryption` uses for files without the "SENC" header (the pre-GCM format). The only external consumer of `fileDecryption` is `ImportSolutionWizard` in servoy-eclipse (Developer solution import). Removing the legacy path means old encrypted `.servoy` exports can no longer be imported. The `CryptUtilsTest` legacy test (line 84) covers it and would have to go too. The code comment already says it "should be removed once all such files have been re-encrypted".
2. **MD5 hashing.** The callers are:
   - `ViewRecord` and `MenuItemRecord`: pk hash.
   - `ComponentFactory`: element id (Base16).
   - `FoundsetLinkedTypeSabloValue`: id (Base16).
   - `JSUtils` MD5 API: public API, so the output cannot change.
   - Nothing hashes credentials. The only problem is the misleading parameter name `password` at `Utils.java:1940`. Changing the algorithm would change ids and public API output, so don't.
3. **jquery.js.**
   - It is jQuery v1.11.0, added in 2014 (373cfe5e99, SVY-5654).
   - It is used only by the Karma setup in `servoy_ngclient/client_tests` (`karma.conf.js` `files`).
   - `package.json` has the `test*` scripts that run it.
   - `pom.xml` copies sablo into `client_tests/sablo/`.
   - It is not in a runtime bundle, and the Jenkins/CI config has no reference to `client_tests`. Nothing outside the bundle refers to it, apart from `CLAUDE.md` and `package.json`.
   - Your context says the NG1 client is shipped only to Developer for comparison with TiNG, never to customer production.
   - The Karma tests (`client_tests/test`, `sablo/**/*.spec`, `.test.js`) test legacy NG1 sablo JS, so they probably cover dead or deprecated code. Whether anyone still runs them is unknown.
4. **Profiler toXML.** It is a debugger-only class in `servoy_debug`. The only callers of `toXML` outside tests are the profiler classes themselves. Unescaped `query`, `args`, `functionName` and `source` can produce malformed XML, for example when a query contains `"`, `<` or `&`. That is a correctness bug in the exported profile XML, with no security impact. The fix is small: escape attribute values (a shared XML escape utility if one exists, otherwise a small private helper).
5. **Dummy auth default.** `DeveloperPreferences.DUMMY_AUTHENTICATION_DEFAULT` is Developer only and is covered by `DeveloperPreferencesTest`. This is intentional for the developer workflow, so no change is needed.
6. **Known design decisions.** Not actioned, per AGENTS.md section 5.

## Ticket premise check

- The ticket's own "Decide per item" framing is correct. It proposes no fix that I'd reject. The stated severities (low, test-only, dev-only) hold up.
- Johan's comment on the ticket says `createCipher` is already deprecated and could be removed on master. That is only safe together with removing legacy decryption (see item 1), so it is a feature removal and not a cleanup.
- Item 3 is false for production. `client_tests` is not shipped to a runtime.
- Item 5 is a false positive, and item 6 was already dismissed.

## Approaches considered

1. **Per-item decisions (recommended):**
   - `createCipher`:
     - Option A: keep, and add a comment explaining it is kept for pre-GCM `.servoy` imports (the existing Javadoc already says most of this).
     - Option B (per Johan): remove `createCipher` and `decryptLegacy` on master, drop the legacy test, and have `fileDecryption` return null/error for non-SENC files. This drops import of old encrypted exports.
   - MD5: rename the `password` parameter to `input`, and add Javadoc that MD5 is not for credentials. No behavior change.
   - `client_tests`: either remove the whole directory (see approach 2), or update `lib/jquery.js` to the jQuery version NG1 ships.
   - Profiler XML: escape attribute values, with a unit test in `servoy_debug.tests`.
   - Dummy auth and the known design decisions: close with a comment (documentation only).
   - Pros: every finding is resolved or documented, with small changes. Cons: several small commits; the `createCipher` choice and the `client_tests` choice need a decision first.
2. **Remove `servoy_ngclient/client_tests` entirely.** Also remove the `test*` scripts and the sablo copy step from `package.json` and `pom.xml`, and the `CLAUDE.md` mention. Pros: the jQuery finding disappears, and legacy test code goes with it. Cons: NG1 JS tests are lost, and I could not tell whether anyone runs them.
3. **Update jquery.js only.** Pros: it is small. Cons: it risks breaking the old NG1 Karma tests, which are of questionable value, and it keeps dead code.
4. **No code change.** Close every item as accepted and write down the reasons. Pros: no regression risk. Cons: the misleading `password` name and the malformed-XML bug stay, and the scanner will keep flagging them.

## Recommendation

Proceed with approach 1. Concretely:

- Rename the MD5 parameter and document the method.
- Escape profiler XML attribute values, with tests.
- Remove `client_tests` after one quick check that nobody runs the Karma suite (CI has no reference). Fall back to keeping it with an upgraded jQuery if someone does.
- For `createCipher`, decide between A and B. Option A is safer. Option B matches Johan's remark, but it breaks decryption of old exports, so the decision belongs to a human.
- Close the dummy-auth and design-decision items with a comment.

## Git history findings

- `jquery.js` came in with commit 373cfe5e99 (Feb 2014, SVY-5654), which moved angular.js and jquery.js to `client_tests/lib` "since only client_tests uses it for now". The last commits touching `client_tests` are unrelated housekeeping (SVY-21548, end-of-line normalization), so the folder is untouched in practice.
- No CI/Jenkins file references `client_tests`. Only `package.json`, `pom.xml` and `CLAUDE.md` do.
- `CryptUtils` already has the deprecation and the removal note in its Javadoc, and a regression test for legacy decryption (`CryptUtilsTest` line 84).
