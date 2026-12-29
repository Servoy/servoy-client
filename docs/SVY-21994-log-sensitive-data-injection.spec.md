# Spec: SVY-21994 — Code audit (client): sensitive data and log injection in logging

## 1. Goal
Stop `servoy_ngclient` from writing credentials, session ids and CSRF values to the logs, and stop user-supplied text (CR/LF) from forging log lines. The change must stay small so it can be backported to the LTS lines (2024.3.13, 2025.3.8, 2026.3.3).

## 2. Background
A GitHub code audit reported five logging findings. The triage (`docs/SVY-21994-triage.md`) confirmed all five and approved approach 1: targeted fixes per location plus one small shared sanitiser.

| # | Location | Problem | Fix |
|---|----------|---------|-----|
| 1 | `auth/AuthenticatorManager.java:128` | Logs the whole login JSON at INFO (can hold username, password, OAuth codes, tokens). CWE-532 | Log authenticator name, solution name and the key names of the JSON only |
| 2 | `AbstractMediaResourceServlet.java:119-120` | Logs `httpSession.getId()` and the raw `JSESSIONID` cookie. CWE-532 | Log client number and URI only |
| 3 | `auth/StatelessLoginUtils.java:94` | Logs cookie and request CSRF values on mismatch | Log "CSRF token mismatch" without values |
| 4 | `MessageLogger.java` `messageReceived`, `endPointStarted` | Received message is not length-capped or CR/LF-cleaned. Parameter map may hold session/client ids. CWE-117 | Sanitise and cap the message. Do not print parameter values |
| 5 | `StatelessLoginHandler.java:180`, `:209` | `username` is user supplied and logged raw. CWE-117 | Keep username and IP, neutralise control characters and cap length |

Constraint from AGENTS.md section 5: the `stateless.login` WARN lines must keep username and IP. No throttling or counters are added.

## 3. Design

### 3.1 Sanitiser helper
Existing code: `servoy_shared/src/com/servoy/j2db/util/serialize/JSONClassAllowList.java` has `private static String sanitizeForLog(String)`. It caps at 300 characters and replaces `\p{Cntrl}` with `?`. No public helper exists in `com.servoy.j2db.util` (`LogUtils` only maps log level names; `Utils` has none).

Decision: add a public static method to the existing `com.servoy.j2db.util.LogUtils` (already in the exported package `com.servoy.j2db.util`; `servoy_ngclient` has `Require-Bundle: servoy_shared`, so no MANIFEST change is needed):

```java
public static String sanitizeForLog(String value, int maxLength)
```
- `null` returns `"null"`.
- Every `Character.isISOControl` character (this covers `\r`, `\n`, `\t`) becomes `?`. Use a char loop rather than a regex to avoid per-call regex cost.
- When longer than `maxLength`, cut to `maxLength` and append `...`.
- A one-argument overload `sanitizeForLog(String)` uses a default of 300, which matches the existing private method.

`JSONClassAllowList.sanitizeForLog` is left unchanged (minimal diff, easier backport). A later cleanup may make it delegate.

Placing it in `servoy_shared` puts the unit test in `servoy_shared.tests`.

### 3.2 Per-location changes
1. `AuthenticatorManager:128`: `log.info("Calling authenticator {} for solution {}, with parameter keys {}", authenticator.getName(), mainSolution.getName(), json.keySet())`. Check that `json` is a `JSONObject` with `keySet()`. Sanitise the key names through the helper if they come from the client (the login JSON is client supplied), for example by mapping over the keys.
2. `AbstractMediaResourceServlet:103-120`: remove the cookie loop and the `jsessionId` variable. New message: `"Could not find client with id " + clientnr + " for media request " + sanitize(request.getRequestURI())`. Drop the now unused `Cookie` import only if no other use remains. Optionally state whether an HTTP session exists (`httpSession != null`), never its id.
3. `StatelessLoginUtils:94`: log the mismatch with only the first 4 characters of the cookie value and of the field value, each through `LogUtils.sanitizeForLog(value, 4)` (changed at review: the prefixes keep the warning useful for diagnosis without writing the full values, which would defeat the check).
4. `MessageLogger`:
   - `messageReceived`: `logMessage("R|" + sanitizeForLog(message, 400))`, same cap as `messageSend`.
   - `messageSend`: also pass through the sanitiser (the content is server generated JSON, but the cap logic can be unified).
   - `endPointStarted`: log only the parameter names (`websocketSession.getRequestParameterMap().keySet()`), not the values.
   - The username in `logMessage` is also client-derived: sanitise it.
5. `StatelessLoginHandler:180` and `:209`: use `LogUtils.sanitizeForLog(username, 100)` in the message. Line 195 (`Checking permissions for user`) has the same issue and gets the same fix since it is the same variable (one-line change). The `ip` is kept as is.

### 3.3 Git history
- AuthenticatorManager:128 comes from 71f8fc1864 (2026-03-03).
- StatelessLoginUtils:94 comes from 43faede73b (2026-08-07).
- AbstractMediaResourceServlet:119-120 are hidden behind the line-ending commit ebcb176513. The session id was added for SVY-13343 (14d333115) to correlate sessions. The client number and URI still allow correlation.
- MessageLogger: last real change is the jakarta migration 68e2823c9 (SVY-19812). The logging lines are older.
- The code is stable, so the backport conflicts are expected to be small. `StatelessLoginUtils` and `AuthenticatorManager` may not exist on the oldest LTS lines. Skip those hunks there.

### 3.4 Testing
- `LogUtils.sanitizeForLog` is public, so it is tested directly in `servoy_shared.tests`, package `com.servoy.j2db.util` (path `servoy_shared.tests/src/test/java/com/servoy/j2db/util/LogUtilsTest.java`, matching the existing `src/test/java` layout).
- The ngclient changes are log message edits with no new logic, other than `MessageLogger`. `MessageLogger` formatting can be tested in `servoy_ngclient.tests` (package `com.servoy.j2db.server.ngclient`) only if the logger output is capturable without much setup. Otherwise rely on the helper tests plus review. Do not use reflection.

## 4. Implementation plan
1. `servoy_shared/src/com/servoy/j2db/util/LogUtils.java`: add `sanitizeForLog(String, int)` and `sanitizeForLog(String)` with Javadoc.
2. `servoy_shared.tests/src/test/java/com/servoy/j2db/util/LogUtilsTest.java`: tests for `null`, plain text unchanged, `\r\n` replaced (forged line cannot appear), other control characters, exact-length boundary, over-length cut with `...`, and a custom cap.
3. `AuthenticatorManager.java:128`: log key names only.
4. `AbstractMediaResourceServlet.java:101-121`: remove session id and cookie logging.
5. `StatelessLoginUtils.java:94`: log without values.
6. `MessageLogger.java`: sanitise and cap `messageReceived`, sanitise `messageSend`, log parameter names only in `endPointStarted`, sanitise the user name in `logMessage`.
7. `StatelessLoginHandler.java:180`, `:195`, `:209`: sanitise `username`.
8. Run `getCompilationErrors` on `servoy_shared` and `servoy_ngclient`, then `runJUnitTests` for `servoy_shared.tests` (`LogUtilsTest`). Check Spotbugs on the touched classes.
9. Commit with subject `SVY-21994 remove sensitive data and neutralise CR/LF in client logging [ai]`.

## 5. Acceptance criteria
- [ ] The INFO line in `AuthenticatorManager` contains no values from the login JSON, only key names.
- [ ] No log line in `AbstractMediaResourceServlet` contains a session id or `JSESSIONID` value.
- [ ] The CSRF mismatch warning contains at most the first 4 characters of the cookie value and of the field value, never the full values.
- [ ] `messageReceived` output is capped at 400 characters and contains no CR/LF from the message.
- [ ] `endPointStarted` logs no request parameter values.
- [ ] The two `stateless.login` WARN lines still contain username and IP. A username with `\r\n` produces a single log line.
- [ ] `LogUtilsTest` passes. `servoy_shared` and `servoy_ngclient` compile without errors.
- [ ] No new Spotbugs findings of the two highest severities.
- [ ] No MANIFEST.MF change was needed.

## 6. Out of scope
- Changing the log4j pattern or configuration.
- Rate limiting or attempt counters (AGENTS.md section 5).
- Changes to SecuritySupport, OAuthHandler, or refresh-token handling.
- Making `JSONClassAllowList` use the new helper.
- A wider audit of other log statements in the repo.

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Do `AuthenticatorManager` and `StatelessLoginUtils` exist on the LTS branches? | Developer at backport | Answered: `AuthenticatorManager` exists from lts_2025 on. Fix master first, backport later. |
| Is `MessageLogger` testable without a running server, or is the helper test enough? | Developer | Answered: helper test only |
| Should `Checking permissions for user` (line 195) be included? | Product owner | Answered: yes, it logs the same user-supplied `username` |
