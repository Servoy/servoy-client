# Spec: SVY-21997 — Code audit (client): low priority - legacy crypto and dev/test code

## 1. Goal

Resolve each of the six low-priority audit findings with the smallest safe change: document legacy code that stays, fix the two real (non-security) defects, update the jQuery used by the NG1 Karma tests to the one NG1 ships, and prepare a Jira closing comment for the accepted items. No behavior change for production code paths.

## 2. Background

See `docs/SVY-21997-triage.md`. None of the findings is a production vulnerability. Decisions already approved:

| # | Finding | Decision |
|---|---------|----------|
| 1 | `CryptUtils.createCipher` (MD5 key, AES/ECB) | Keep. Extend the comment: legacy, kept to import pre-GCM (non-"SENC") encrypted `.servoy` exports. |
| 2 | `Utils.calculateMD5HashBase64/Base16` | Rename parameter `password` to `input`, add Javadoc that MD5 is not for credentials. No behavior change. |
| 3 | `servoy_ngclient/client_tests/lib/jquery.js` (jQuery 1.11.0) | Keep `client_tests`: Karma still runs in the `servoy_ngclient` Maven build (`pom.xml` execution `javascript_tests`, `npm run ${test.script}`, `package.json` script `test`), and sablo has the same setup. Update `lib/jquery.js` to the jQuery that NG1 ships (`servoy_ngclient/war/js/jquery-3.6.0.js`). Tests only, never in a customer build. |
| 4 | Profiler XML not escaped | Escape attribute values in `ProfileData.toXML` and `DataCallProfileData.toXML`, with tests. |
| 5 | Dummy auth default in `DeveloperPreferences` | No behavior change. Short code comment if useful, plus Jira comment text. |
| 6 | SecuritySupport, Settings, OAuthHandler | Known design decisions (AGENTS.md section 5). No change. Jira comment text only. |

## 3. Design

### 3.1 CryptUtils legacy comment (item 1)

File `servoy_shared/src/com/servoy/j2db/util/CryptUtils.java`.
- `createCipher` (line 187) is already `@Deprecated` with Javadoc saying it only supports legacy decryption. `decryptLegacy` (line 221) has a one-line comment.
- Extend the `createCipher` Javadoc and the `decryptLegacy` comment to state: this is intentionally kept so that `.servoy` solution exports encrypted before the AES-GCM format (no "SENC" header) can still be imported (`fileDecryption`, used by `ImportSolutionWizard` in servoy-eclipse). It must not be used for new encryption. Removal means old encrypted exports can no longer be imported, so that is a product decision.
- Keep the existing `@Deprecated`, signature, and the `CryptUtilsTest` legacy test (line 84). Do not remove existing comments.

### 3.2 MD5 helpers (item 2)

File `servoy_shared/src/com/servoy/j2db/util/Utils.java`.
- `calculateMD5HashBase64(String password)` at line 1940: rename the parameter to `input` (also in the `md.digest(...)` call at line 1946).
- Add Javadoc to `calculateMD5HashBase64` and `calculateMD5HashBase16` (line 2028): MD5 is cryptographically broken; the methods are for non-security hashing (ids, pk hashes, the public `JSUtils` MD5 API) and must not be used to hash or store credentials. Output must stay unchanged.
- Callers are unaffected (parameter rename only). Callers: `ViewRecord`, `MenuItemRecord`, `ComponentFactory`, `FoundsetLinkedTypeSabloValue`, `JSUtils`.

### 3.3 Profiler XML escaping (item 4)

Files `servoy_debug/src/com/servoy/j2db/debug/ProfileData.java` (`toXML`, line 287) and `DataCallProfileData.java` (`toXML`, line 111).
- Attribute values currently appended raw: ProfileData `functionName`, `innerFunction`, `getOwnTime()`, `time`, `getArgs()`, `sourceName`, `parentSourceCall`; DataCallProfileData `name`, `datasource`, `getTime()`, `query`, `argumentString`, `transaction_id`.
- Escape the String values (at minimum `functionName`, `getArgs()`, `sourceName`, `parentSourceCall`, `name`, `datasource`, `query`, `argumentString`, `transaction_id`). Numeric and boolean values need no escaping.
- Utility choice: `XMLUtils.toPCDATA` (servoy_shared) escapes only `&`, `<`, `>` and not `"`, so it is not sufficient for attribute values. `HtmlUtils.escapeMarkup(String s, boolean escapeSpaces, boolean convertToHtmlUnicodeEscapes)` (servoy_shared, `com.servoy.j2db.util`) returns `null` for a `null` input (so `StringBuilder.append` still prints `null`, as today) and escapes `"` as `&quot;` plus `&`, `<`, `>` (see `UtilsTest` line 413). Use it with `escapeSpaces=false` and `convertToHtmlUnicodeEscapes=false`, after verifying in its source that these flags emit no HTML-only entities (for example `&nbsp;`). If it does not fit, add a small private helper in `ProfileData` (package-private static so `DataCallProfileData` can reuse it) escaping `& < > " '` and returning `"null"`-compatible output for null, to preserve the current output for null values.
- `servoy_debug` already requires `servoy_shared`, so no MANIFEST change is needed.
- Keep the output format otherwise identical (attribute order, spacing).

### 3.4 Tests for 3.3

`servoy_debug.tests` exists (fragment project, `src/test/java/com/servoy/j2db/debug/`), with `ProfileDataTest` (calls `toXML` at lines 142, 156) and `DataCallProfileDataTest` (lines 27, 37). Add tests there, same package as the class under test.
- `DataCallProfileDataTest`: query containing `"`, `<`, `>`, `&` produces escaped attribute text and is no longer raw; output parses as well-formed XML (parse with `DocumentBuilderFactory`, assert the attribute value round-trips to the original string).
- `ProfileDataTest`: same for `functionName`, `args`, `source`; a nested child with special characters; the whole document parses.
- Existing tests must still pass (they use plain values, so their expected output is unchanged).

### 3.5 Update the jQuery in `servoy_ngclient/client_tests` (item 3)

Decision (user): the Karma suite still runs in the `servoy_ngclient` Maven build (`pom.xml` execution `javascript_tests`: `npm run ${test.script}`; `package.json` script `test`: `karma start ./client_tests/karma.conf.js --browsers ChromeHeadless`). Sablo (`D:\git\servoy_master\sablo\sablo\client_tests`) has the same setup. Removing Karma would mean removing those legacy tests entirely, which is not wanted now. The directory stays; it is test-only and never in a customer build.

- Replace `servoy_ngclient/client_tests/lib/jquery.js` (jQuery 1.11.0) with the jQuery that NG1 ships: `servoy_ngclient/war/js/jquery-3.6.0.js` (copy the unminified file, keep the name `jquery.js` so `karma.conf.js` line 13 `'lib/jquery.js'` needs no change).
- Run the Karma suite before and after (`npm run test` in `servoy_ngclient`, or the Maven build) and compare. If the suite breaks only because of jQuery 3 incompatibility (jQuery 1.x to 3.x API removals), check whether `war/js/jquery-migrate-3.3.2.js` (shipped with NG1 next to jQuery) fixes it and add it to `karma.conf.js` `files` after `lib/jquery.js`. If the tests cannot be made to pass without non-trivial changes, stop and report to the user instead of changing tests.
- Do not touch `pom.xml`, `package.json` scripts, or `CLAUDE.md`.
- Add a short comment where it fits (for example in `client_tests/README.TXT`, if it exists): these tests cover the deprecated NG1 client, which ships only for developers to compare with TiNG; the jQuery in `lib/` is a copy of `war/js/jquery-3.6.0.js` and must be kept in sync.

### 3.6 Dummy auth and design decisions (items 5, 6)

- `DeveloperPreferences.DUMMY_AUTHENTICATION_DEFAULT`: no behavior change. Add a short comment next to the constant only if none exists: default is true because the preference applies to Servoy Developer only (never a production server) and keeps local development login-free. Do not remove existing comments.
- Items 6: no code change.
- Proposed Jira closing comment (do not post; the user posts it):

> Reviewed all six items. None is a production vulnerability.
> 1. `createCipher` is deprecated and only used to decrypt old (pre-AES-GCM) `.servoy` exports. Kept on purpose, comment extended. Removing it would break import of old encrypted exports.
> 2. MD5 helpers are used for ids and pk hashes and the public JSUtils MD5 API, never for credentials. Parameter renamed from `password` to `input`, Javadoc added. Output unchanged.
> 3. `client_tests/lib/jquery.js` belongs to the legacy NG1 Karma tests, which are not part of any runtime or customer build. It was updated to the jQuery 3.6.0 that NG1 ships.
> 4. Profiler XML export now escapes attribute values (correctness bug, developer-only). Tests added.
> 5. Dummy authentication default only applies in Servoy Developer. Intentional, no change.
> 6. SecuritySupport, Settings and OAuthHandler are documented known design decisions (see AGENTS.md). No change.

## 4. Implementation plan

Separate commits, each subject ending ` [ai]` and containing `SVY-21997`.

1. `CryptUtils.java`: extend `createCipher` Javadoc and `decryptLegacy` comment (3.1). Comment-only.
2. `Utils.java`: rename parameter, add Javadoc on both MD5 methods (3.2).
3. `ProfileData.java`, `DataCallProfileData.java`: escape attribute values (3.3). Add tests in `ProfileDataTest` and `DataCallProfileDataTest` (3.4). Run `runJUnitTests` for project `servoy_debug.tests`, package `com.servoy.j2db.debug`.
4. `DeveloperPreferences.java`: optional comment (3.6).
5. `client_tests/lib/jquery.js`: replace with `war/js/jquery-3.6.0.js`, run the Karma suite before and after, add jquery-migrate only if needed, add the README comment (3.5).
6. After each Java change: `getCompilationErrors`, fix any problems. Run `CryptUtilsTest` and `UtilsTest` in `servoy_shared.tests` after steps 1-2. For step 5 confirm `mvn` build of `servoy_ngclient` still resolves (no missing sablo copy dependency).

## 5. Acceptance criteria

- [ ] `createCipher`/`decryptLegacy` comments state they are kept to import pre-GCM `.servoy` exports; no behavior change, `CryptUtilsTest` passes.
- [ ] `calculateMD5HashBase64` parameter is `input`; both MD5 methods have Javadoc that MD5 is not for credentials; `UtilsTest` MD5 tests pass unchanged.
- [ ] `ProfileData.toXML` and `DataCallProfileData.toXML` escape `& < > "` in string attribute values; output for values without special characters is identical to before.
- [ ] New tests in `servoy_debug.tests` fail without the fix and pass with it, and include a well-formedness check by XML parsing.
- [ ] `servoy_ngclient/client_tests/lib/jquery.js` equals `war/js/jquery-3.6.0.js`, and the Karma suite gives the same result as before (or the user was told why not).
- [ ] No compilation errors; `servoy_ngclient` Maven build config still valid.
- [ ] The Jira closing comment text is provided to the user and not posted.
- [ ] Known design decisions (SecuritySupport, OAuthHandler, etc.) are untouched.

## 6. Out of scope

- Removing `createCipher`/`decryptLegacy` or the legacy decryption format.
- Replacing MD5 in ids, pk hashes or the JSUtils API.
- Changing the dummy authentication default.
- Anything in SecuritySupport, Settings, OAuthHandler, JWT refresh token, or rate limiting.
- Posting to Jira.

## 7. Open questions

| Question | Owner | Status |
|----------|-------|--------|
| Is `client_tests` still used? | User | Resolved: yes, Karma runs in the Maven build; keep it and update jQuery |
| Does `HtmlUtils.escapeMarkup` handle null and avoid HTML-only entities, or is a small local helper needed? | Coder | Open (check in source before using) |
| `servoy_debug` has a tests fragment (`servoy_debug.tests`), so tests go there. No placement issue. | n/a | Resolved |
| Option B (remove legacy decrypt per Johan's remark) | User | Decided: not now (option A) |
