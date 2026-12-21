# Triage Report — SVY-21992
**Subject:** Code audit (client): inline script browser arguments not escaped before server-side eval
**Verdict:** PROCEED

## Reported problem
`HTMLTagsConverter.decryptInlineScript()` replaces `browser:<name>` placeholders in a decrypted inline script with the value the browser sent in `params`. String values are wrapped in single quotes with no escaping (`servoy_ngclient/src/com/servoy/j2db/server/ngclient/HTMLTagsConverter.java:233-234`). `DataAdapterList.executeInlineScript()` then evaluates the result with `formController.eval(...)` (`servoy_ngclient/src/com/servoy/j2db/server/ngclient/DataAdapterList.java:280`). The scanner flagged this as CWE-94. The ticket also notes that the encrypted script itself cannot be forged.

## Root-cause assessment
The finding is real. The root cause is textual substitution of an untrusted value into trusted script text, with no JS string-literal encoding.

- **Not forgeable:** the script is AES-GCM encrypted with a random key (`servoy_shared/src/com/servoy/j2db/EncryptionHandler.java:42-65,102-128`). The attacker cannot change the script. The attacker does control the values of the placeholders.
- **Attacker:** an authenticated user of the session. They can send any `executeInlineScript` websocket message with a valid encrypted script token taken from their own HTML, plus arbitrary `params`.
- **Impact:** the injected code runs server-side in the form scope, with the same power as solution code (globals, `databaseManager`, plugins). This is privilege escalation from end user to server-side script execution.
- **Non-malicious impact:** any legitimate value containing `'`, `\` or a line terminator (for example the name `O'Brien`) breaks the call with a script syntax error. This is a functional bug too.

## Ticket premise check
- **Premise correct:** nothing escapes the value. The only escaping in this class is in `getBrowserArguments` (lines 161-187, `'` becomes `\'`, `"` becomes `&quot;`). It is applied only to the script text when extracting argument names, never to the browser values.
- **Not mitigated upstream:** `NGFormServiceHandler` (lines 170-215) checks form visibility and design mode, then passes `args.optString("script")` and `args.optJSONObject("params")` straight through. There is no validation of the values.
- **Reachability caveat:** an attacker needs a script token whose script contains `browser:<name>`. Only HTML with `javascript:` links that use `browser:` arguments produces one (`HTMLTagsConverter.convert` lines 74-113). A solution that uses no such HTML is not exposed.
- **Suggested fix:** "escape as a JS string literal" is sufficient and simplest. "Pass as real function arguments" would be a larger change, because scripts can be arbitrary expressions rather than only calls.
- **Line 241 logging:** it logs only the ciphertext, which is harmless. The more relevant log is `NGFormServiceHandler.java:221`, which logs the full attacker-supplied `args`. That is log-injection territory and belongs to SVY-21994.

## Approaches considered
1. **No code change needed.** Rejected. The injection is real and reachable by any authenticated user.
2. **Escape String values as a JS literal** in `decryptInlineScript`. This means escaping `\`, `'`, `"`, CR, LF, U+2028, U+2029 and NUL, and possibly `</script>` out of caution. Smallest change, and it keeps the script semantics.
3. **Make replacement single-pass and token-based.** The current loop runs `javascript.replace("browser:"+name, ...)` per argument. A prefix clash (`browser:a` against `browser:ab`) or a value containing `browser:b` gives wrong or second-order substitution. Do one pass over the original script. Combine with approach 2.
4. **Pass arguments as real function arguments / bind variables.** More robust, but a larger redesign and a change in script semantics for non-call expressions.

## Recommendation
Do approach 2 plus 3. Also type-check non-String values. `JSONObject`, `JSONArray`, numbers and booleans are inserted via `toString()`, which is JSON and therefore safe. A missing key (`arg == null`) throws an NPE that is caught and logged (line 241), so the call silently returns null. Decide whether to reject the call explicitly. Add the test described below. The ticket lists fix versions 2026.12, 2026.3.3 LTS, 2025.3.8 LTS and 2024.3.13 LTS, so the change should be backportable (a small, local change).

## Git history findings
- `f2d9804a5c` (SVY-18836) moved inline scripts to session-key encryption. This is why the script cannot be forged.
- `9e59716101` (SVY-18984) fixed "users can call any scope/global function using blobloader urls". It is the same class of issue and the precedent for tightening these paths.
- `21c332f104` (2024-12-20) added the null check on failed encryption.
- No history of an intentional decision to leave the values unescaped. The code comment at line 89 ("legacy behavior, should be trusted content") concerns the script, not the browser args.
- No conflict with the "Known design decisions" in AGENTS.md section 5.

## What can go wrong and proposed test

### Failure and attack inputs
The script is `forms.f.m(browser:v)`, with argument name `v`. The sent value is substituted as `'<value>'`.

| Input value | Resulting script text | Effect |
|---|---|---|
| `x'); pwned(); ('` | `forms.f.m('x'); pwned(); ('')` | Code injection: `pwned()` runs server-side. |
| `'+pwned()+'` | `forms.f.m(''+pwned()+'')` | Injection through an expression. |
| `\` | `forms.f.m('\')` | Backslash eats the closing quote, giving an unterminated literal and a syntax error. |
| `\'); pwned(); //` | `forms.f.m('\'); pwned(); //')` | The attacker's backslash is not neutralised; combined with the `'` this is a variant breakout. |
| `a'b` (for example `O'Brien`) | `forms.f.m('a'b')` | A legitimate value breaks the call (functional bug). |
| `line1\nline2` (raw LF or CR) | newline inside a single-quoted literal | Rhino syntax error (unterminated string). |
| `a\u2028b`, `a\u2029b` | line terminators inside the literal | Rhino treats them as line terminators, so a syntax error. This also covers the case where a fix escapes only `\n`/`\r`. |
| `</script>` | no effect at this sink | The sink is server-side `eval`, not HTML. Include it only as a no-regression case. |
| `//`, `/*` after a breakout | comments out the rest of the script | Helps an attacker neutralise trailing code. |
| `browser:w` as the value of `v`, with two arguments `v` and `w` | second-order substitution | The later loop iteration replaces `browser:w` inside the value that was already inserted. |
| Two argument names where one is a prefix of the other (`a`, `ab`) | `browser:a` also matches inside `browser:ab` | The result is wrong text such as `'x'b`. |
| missing key (`params` lacks `v`) | `arg == null`, so NPE at line 234 | Caught at line 239. The call returns null and logs the full ciphertext. |
| JSON number, boolean, null, object or array | `toString()` inserted raw | JSON-safe. A string inside a JSON object is JSON-escaped, so it is not exploitable. |

### Code path from browser to eval
1. The browser sends the `executeInlineScript` service call with `script` (ciphertext) and `params`. Handler: `servoy_ngclient/src/com/servoy/j2db/server/ngclient/NGFormServiceHandler.java:170-212`. Only the `hash:` prefix is special-cased (line 191). Otherwise `params` goes through as a `JSONObject` (and as a `JSONArray` that is null when `params` is an object).
2. `DataAdapterList.executeInlineScript` (`DataAdapterList.java:220-222`) calls `HTMLTagsConverter.decryptInlineScript`.
3. `decryptInlineScript` (`HTMLTagsConverter.java:222-244`) decrypts the script, takes the names from `getBrowserArguments` (161-187), reads `params.opt(name)` (232), wraps a String as `'...'` (233) and calls `javascript.replace("browser:"+name, arg.toString())` (234).
4. Back in `DataAdapterList.java:223`, the function-call branch needs `appendingArgs != null && decryptedScript.endsWith("()")`. With an object `params`, `appendingArgs` is null, so execution falls to line 280.
5. `formController.eval(decryptedScript)` (`DataAdapterList.java:280`) calls `BasicFormController.eval` (`servoy_shared/src/com/servoy/j2db/BasicFormController.java:2005-2010`), which calls `ScriptEngine.eval(formScope, ...)`. The script runs in the form scope. It is skipped only in find mode.

### Existing escaping or validation
None applies to the values. The `'` and `"` handling in `getBrowserArguments` (line 165) affects argument-name discovery only. `NGFormServiceHandler` checks form visibility and design mode only.

### Proposed test
- **Class:** `com.servoy.j2db.server.ngclient.HTMLTagsConverterInlineScriptTest`
- **Location:** `servoy_ngclient.tests/src/test/java/com/servoy/j2db/server/ngclient/HTMLTagsConverterInlineScriptTest.java`
- **Runner:** plain JUnit 5 (Jupiter, already in the fragment's `Require-Bundle`). No `AbstractSolutionTest` or running client is needed. The fragment host gives access to the package.
- **Setup:** `FlattenedSolution fs = new FlattenedSolution();`. Check that `getEncryptionHandler()` (`FlattenedSolution.java:569`) lazily creates the handler. Use `fs.getEncryptionHandler().encryptScript("forms.f.m(browser:v)")` to build the token, then call the public static `HTMLTagsConverter.decryptInlineScript(token, new JSONObject().put("v", value), fs)`.
- **Tier 1, text assertion (fails now):** parameterised (`@ParameterizedTest` with `@MethodSource` or `@ValueSource`) over the values in the table above. This tier is stricter and depends on the chosen escaping format.
- **Tier 2, fix-agnostic behavior assertion (preferred):**
  1. Create a Rhino `Context` and scope with `initStandardObjects()`.
  2. Define `pwned()` that sets a flag, and `m(a)` that records `a`.
  3. Evaluate the decrypted script with `ctx.evaluateString(scope, script, "t", 1, null)`. The import is the Rhino `Context` that `ScriptEngine` uses (check whether it is `org.mozilla.javascript` or the dltk-shipped copy).
  4. Assert `pwned` was not called, and that `m` received exactly the original string, character for character. This holds for every input in the table, including `O'Brien`, `\`, CR/LF and U+2028/2029.
- **Expected vs actual:**
  - Expected after the fix: the script evaluates, `pwned` is never called, and `m` receives the exact original string.
  - Actual today: for `x'); pwned(); ('` and `'+pwned()+'` the flag is set (injection). For `\`, `a'b`, CR/LF, U+2028 and U+2029 evaluation throws a syntax error and `m` is never called.
- **Additional cases:**
  - Prefix clash: names `a` and `ab` in one script must each receive their own value.
  - Value `browser:w` must not be re-substituted.
  - A missing key must have defined behavior (explicit rejection or documented null).
  - Number, boolean, JSON-null, `JSONObject` and `JSONArray` values keep working and are not exploitable.
- **Note:** do not use `formController.eval` in the test. `TestFormController.eval` (`servoy_ngclient.tests/.../property/TestFormController.java:332`) is a stub, so testing `decryptInlineScript` plus a local Rhino scope is the realistic, dependency-light option.
