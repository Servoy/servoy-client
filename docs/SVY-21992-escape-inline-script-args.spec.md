# Spec: SVY-21992 — Escape browser arguments in inline scripts before server-side eval

## 1. Goal
Stop browser-supplied `browser:<name>` argument values from being able to change the structure of an inline script that is evaluated on the server (CWE-94). String values must reach the script as the exact original string, with no way to break out of the literal. Also fix two related substitution defects (prefix clash, second-order substitution) and give missing keys defined behavior.

The user asked to investigate exactly what can go wrong and to provide a good test in which the problem is visible. The test in section 3.4 is written so that it fails on the current code and passes after the fix.

The change must be small and local so it can be backported to 2026.12, 2026.3.3 LTS, 2025.3.8 LTS and 2024.3.13 LTS.

## 2. Background
Full analysis: `docs/SVY-21992-triage.md`. Summary:

### 2.1 Current behavior
`HTMLTagsConverter.decryptInlineScript(String, JSONObject, FlattenedSolution)` (`servoy_ngclient/src/com/servoy/j2db/server/ngclient/HTMLTagsConverter.java:222-244`):
1. Decrypts the script (AES-GCM, not forgeable by the client).
2. For each name returned by `getBrowserArguments` (161-187), reads `params.opt(name)`, wraps a `String` as `'` + value + `'` with no escaping (line 233), and does `javascript.replace("browser:" + name, arg.toString())` (line 234).
3. The result goes to `formController.eval(...)` in `DataAdapterList.executeInlineScript` (`DataAdapterList.java:220-280`), which runs it in the form scope with the power of solution code.

The attacker is an authenticated session user. They cannot change the script but control the `params` values (`NGFormServiceHandler.java:170-215` passes them through unvalidated).

### 2.2 What can go wrong
Script `forms.f.m(browser:v)`, argument `v`:

| Input value | Resulting text | Effect |
|---|---|---|
| `x'); pwned(); ('` | `forms.f.m('x'); pwned(); ('')` | Injection, `pwned()` runs server-side |
| `'+pwned()+'` | `forms.f.m(''+pwned()+'')` | Injection via expression |
| `\` | `forms.f.m('\')` | Unterminated literal, syntax error |
| `\'); pwned(); //` | `forms.f.m('\'); pwned(); //')` | Backslash not neutralised, breakout variant |
| `O'Brien` | `forms.f.m('O'Brien')` | Legitimate value breaks the call |
| raw CR or LF | newline inside single-quoted literal | Syntax error |
| U+2028, U+2029 | Rhino treats them as line terminators | Syntax error (also defeats an escape of only `\n`/`\r`) |
| `</script>` | none at this sink | No-regression case only |
| `browser:w` as value of `v`, script also uses `w` | later loop iteration replaces inside the inserted value | Second-order substitution |
| names `a` and `ab` | `replace("browser:a", ...)` also hits `browser:ab` | Wrong text such as `'x'b` |
| missing key | `arg == null`, NPE at line 234 | Caught at 239, returns null, logs ciphertext |
| number, boolean, JSONObject, JSONArray | `toString()` inserted raw | JSON-safe, not exploitable |

### 2.3 Git history
- `f2d9804a5c` (SVY-18836) moved inline scripts to session-key encryption, so the script is not forgeable but values are still free.
- `9e59716101` (SVY-18984) is the precedent for tightening this class of issue.
- `21c332f104` added the null check on failed encryption.
- No history of an intentional decision to leave values unescaped. The comment at line 89 ("legacy behavior...") is about the script. No conflict with AGENTS.md section 5.
- Light `git blame -L 222,244` confirmation is to be done by the coder before editing.

## 3. Design

### 3.1 Escape String values as a JS string literal
For `String` values, emit `'` + escape(value) + `'` where escape replaces:

| Char | Replacement |
|---|---|
| `\` | `\\` (must be done first or in the same char loop) |
| `'` | `\'` |
| `"` | `\"` |
| CR | `\r` |
| LF | `\n` |
| U+2028 | `\u2028` |
| U+2029 | `\u2029` |
| NUL | `\u0000` |

Implement as one `StringBuilder` loop over the characters (single pass, so there is no ordering problem). Add as a `private static String escapeJSString(String)` in `HTMLTagsConverter`. Do not add a new public utility, to keep the backport small. Optionally also escape `<` as `\u003c` (not required: the sink is server-side eval, not HTML).

Non-`String` values (`Number`, `Boolean`, `JSONObject`, `JSONArray`, `JSONObject.NULL`) keep `toString()`. Their output is JSON, and JSON strings inside are already escaped by org.json.

### 3.2 Single-pass, token-based replacement
Replace the per-argument `javascript.replace` loop with one scan over the original script:
- Get the names with the existing `getBrowserArguments(javascript)`, and sort them by length descending (longest match wins, which fixes `a` vs `ab`).
- Walk the original script. At each index where `BROWSER_PARAM` starts, find the longest name that matches directly after it, append the replacement for that name, and skip past the token. Otherwise append the character.
- Replacement text is never rescanned, so a value such as `browser:w` stays literal.
- Keep `getBrowserArguments` unchanged. Note that it discovers names on the quote-escaped copy of the script, while the scan runs on the original script. The names are the same for any script that worked before, so behavior is unchanged for existing scripts.

### 3.3 Missing keys
If `params.opt(name)` is `null` (key absent): log `Debug.error("Missing browser argument '" + name + "' for inline script")` (do not log the ciphertext) and return `null` from `decryptInlineScript`. This is the same observable result as today (null returned), but explicit and without an NPE. `JSONObject.NULL` is a present key and renders as `null`.

The coder must check that `DataAdapterList.executeInlineScript` (line 222 onward) already copes with a `null` return (it did before, via the catch branch). Do not change it unless it does not.

### 3.4 Test design
- **Class:** `com.servoy.j2db.server.ngclient.HTMLTagsConverterInlineScriptTest`
- **File:** `servoy_ngclient.tests/src/test/java/com/servoy/j2db/server/ngclient/HTMLTagsConverterInlineScriptTest.java`
- **Runner:** plain JUnit 5, no `AbstractSolutionTest`, no running client. `TestFormController.eval` is a stub, so do not use `formController.eval`.
- **Setup:** `FlattenedSolution fs = new FlattenedSolution();` (verify `getEncryptionHandler()` at `FlattenedSolution.java:569` creates the handler lazily). Build a token with `fs.getEncryptionHandler().encryptScript(script)` and call `HTMLTagsConverter.decryptInlineScript(token, params, fs)`.
- **Behavior assertions (tier 2, preferred, fix-agnostic):** evaluate the decrypted script in a local Rhino `Context` and scope (`initStandardObjects()`; check whether the import is `org.mozilla.javascript` or the dltk-shipped copy used by `ScriptEngine`). The scope defines `pwned()` (sets a flag) and `forms.f.m(a)` (records `a`). Assert `pwned` was never called and `m` received exactly the original string, character for character.
- **Parameterised inputs (`@ParameterizedTest` with `@MethodSource`):** every row of the table in 2.2 for a single argument `v`: `x'); pwned(); ('`, `'+pwned()+'`, `\`, `\'); pwned(); //`, `O'Brien`, CR, LF, `line1\nline2`, `\u2028`, `\u2029`, NUL, `"`, `</script>`, `//`, `/*`, empty string, plain text.
- **Expected today:** the flag is set for the two injection inputs; evaluation throws a syntax error for `\`, `a'b`, CR/LF, U+2028 and U+2029. Expected after the fix: all pass.
- **Additional cases:**
  - Prefix clash: script `forms.f.m(browser:a, browser:ab)` with distinct values, each argument receives its own value.
  - Second-order substitution: script with `browser:v` and `browser:w`, `v = "browser:w"`; `m` receives the literal string `browser:w`.
  - Missing key: `params` without the key returns `null` (no exception).
  - Non-string values: number, boolean, `JSONObject.NULL`, `JSONObject`, `JSONArray` evaluate without error and without calling `pwned`; a `JSONObject` containing a string with `'); pwned(); ('` does not trigger `pwned`.
- **Optional tier 1:** one test with an exact text assertion for `O'Brien` (`forms.f.m('O\'Brien')`). Keep it to one case so the test does not lock in every detail of the escaping.

## 4. Implementation plan
Edit through the `eclipse-coder` tools (via `execute`).
1. In `servoy_ngclient/src/com/servoy/j2db/server/ngclient/HTMLTagsConverter.java`, add `private static String escapeJSString(String)` (3.1).
2. Rewrite the body of `decryptInlineScript` (lines 226-237) to the single-pass token replacement (3.2), String values via `escapeJSString`, other values via `toString()`, missing key handled per 3.3. Keep the outer try/catch and the method signature. Keep existing explanatory comments.
3. Add `HTMLTagsConverterInlineScriptTest` (3.4) in `servoy_ngclient.tests`. Add any needed `Require-Bundle`/`Import-Package` entries to the fragment `MANIFEST.MF` (lines must stay within 72 bytes) only if the Rhino import is missing.
4. Run `getCompilationErrors` and apply quick fixes. Confirm no new Spotbugs high-severity issues in the changed code.
5. Run the test with `runJUnitTests` (or `runJUnitPluginTests` if the fragment requires OSGi). Confirm it fails on the old code (stash the fix, or check the injection rows) and passes with the fix.
6. Commit subject: `SVY-21992 escape browser arguments in inline scripts [ai]`.

## 5. Acceptance criteria
- [ ] A String value with `'`, `"`, `\`, CR, LF, U+2028, U+2029 or NUL reaches the evaluated script as exactly the original string.
- [ ] Injection inputs (`x'); pwned(); ('`, `'+pwned()+'`, `\'); pwned(); //`) do not execute `pwned()`.
- [ ] `O'Brien` works.
- [ ] Names `a` and `ab` in one script each get their own value.
- [ ] A value containing `browser:w` is not substituted a second time.
- [ ] A missing key returns `null` with a logged error that does not contain the ciphertext.
- [ ] Number, boolean, `JSONObject.NULL`, `JSONObject` and `JSONArray` values still work and are not exploitable.
- [ ] `HTMLTagsConverterInlineScriptTest` exists, fails on the pre-fix code for the injection and syntax-error rows, and passes after the fix.
- [ ] The change is confined to `decryptInlineScript` plus one private helper, and the test class (backportable).
- [ ] No compilation errors, no new high-severity Spotbugs findings.

## 6. Out of scope
- Passing arguments as real function arguments or bind variables (larger redesign).
- Logging of the full attacker-supplied `args` at `NGFormServiceHandler.java:221` (SVY-21994).
- Changing script encryption, `getBrowserArguments` logic, or `searchEndVariable` (which returns 0 on an unterminated argument and can throw in `substring`; pre-existing).
- In-process rate limiting or other AGENTS.md section 5 items.

## 7. Open questions
| Question | Owner | Status |
|---|---|---|
| Should a missing key reject with an explicit error to the client, or keep returning `null` (silent no-op)? Spec assumes `null` plus a logged error. | Reviewer | Open (assumed) |
| Does `DataAdapterList.executeInlineScript` handle a `null` decrypted script safely on every backport branch? | Coder | To verify |
| Which Rhino `Context` package is available to the test fragment? | Coder | To verify |
| Escape `<` as `\u003c` as extra caution? Assumed no. | Reviewer | Open (assumed) |
