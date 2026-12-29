# Triage Report — SVY-21994

**Subject:** Code audit (client): sensitive data and log injection in logging

**Verdict:** PROCEED

## Reported problem
A GitHub code audit lists five logging findings in `servoy_ngclient`. Two are CWE-532 (sensitive data in logs) and confirmed by the scanner. Three are marked "unconfirmed". The ticket proposes masking or removing the values, lowering the level, or neutralising CR/LF.

## Root-cause assessment
All five locations were read in the current tree. The code matches the ticket.

1. `auth/AuthenticatorManager.java:128`: `log.info("Calling authenticator {} ... with parameters {}", ..., json)`. This logs the whole login JSON at INFO. The same `json` is then sent to the authenticator solution as `Credentials`. It can hold username and password, OAuth codes and tokens. **Real, and the most serious.** Blame: 71f8fc1864 (2026-03-03).
2. `AbstractMediaResourceServlet.java:119-120`: `Debug.warn` includes `httpSession.getId()` and the raw `JSESSIONID` cookie value. **Real.** Session ids in logs allow session hijacking by anyone who can read the logs. Blame: ebcb176513 (an "end-of-line normalization" commit, so the lines are older). The session id was added by SVY-13343 (14d333115) to correlate sessions. Nothing here needs the value itself.
3. `auth/StatelessLoginUtils.java:94`: on mismatch, `log.atWarn()` logs `cookie.getValue()` and the request `csrf_token`. **Real.** The CSRF cookie is not HttpOnly-secret in a strict sense, but logging both values defeats the check. An attacker who reads logs can forge a matching pair. Blame: 43faede73b (2026-08-07). The value is only used for diagnosis, so it can be dropped without losing information. The mismatch message alone is enough.
4. `MessageLogger.java:88` (`messageReceived`) and `:94` (`endPointStarted`): the raw received message and the request parameter map are logged. `messageSend` caps at 400 characters but `messageReceived` does not. Messages are written with `messageLogger.error(...)`, so they are logged whenever the logger is created. `NGClientWebsocketSession.getMessageLogger` (line ~651) creates it only when message logging is on. This is a debug facility, so the CWE-532 part is expected behaviour. The CWE-117 part is real but minor: a message containing CR/LF can forge log lines. The parameter map can include the session or client ids.
5. `StatelessLoginHandler.java:180` and `:209`: `username` goes into the WARN message unescaped. The username is user supplied, so CR/LF can forge log entries. **Real.** AGENTS.md section 5 requires these lines to keep username and IP. The fix must neutralise the value and must not remove it.

## Ticket premise check
- The problem is real in this project's code. The proposed directions fit, with these adjustments.
- Item 5 must not remove the username or IP. Escape CR/LF instead (replace `\r`, `\n` with `_` or the escaped form, and optionally cap the length).
- The fix for item 5 does not conflict with the rate-limiting decision in AGENTS.md. It does not add throttling.
- Item 4 should only add CR/LF neutralisation and a length cap on `messageReceived`. Logging the content when the feature is enabled is its purpose. Mask or drop the parameter map values that identify a session.
- Item 1: log only the authenticator and solution names, plus the key names of `json`. Do not log values.
- No scanner finding on SecuritySupport, OAuthHandler, refresh tokens or rate limiting is involved.

## Approaches considered
1. Targeted fixes per location, with a small shared sanitiser for CR/LF (use an existing helper in `com.servoy.j2db.util` if present, else add one) — pros: small, low risk, covers all five. Cons: a new helper to place and test.
   - 1: log key names only.
   - 2: log client number and URI only, no session id or cookie.
   - 3: log "CSRF token mismatch" without values.
   - 4: sanitise and cap `messageReceived`. Drop or mask the parameter values.
   - 5: sanitise `username`.
2. Fix only the two confirmed items (1 and 2) — pros: smallest diff. Cons: leaves the CSRF value leak (item 3), which is as real as the confirmed ones, and the log-forging issues.
3. Change the logging configuration (log4j pattern with CR/LF encoding, e.g. `%encode{%msg}{CRLF}`) — pros: fixes CWE-117 everywhere in one place. Cons: does not fix items 1-3, depends on customer-controlled config, and cannot be enforced from this repo.
4. No code change — pros: nothing breaks. Cons: credentials and session ids stay in INFO/WARN logs by default. Not acceptable for item 1.

## Recommendation
PROCEED with approach 1. Tests belong in `servoy_ngclient.tests`, in the same packages. Only the sanitiser helper is directly testable. Cover it with unit tests for CR/LF handling and the length cap. If the helper goes into `servoy_shared`, its test belongs in `servoy_shared.tests`. Item 1 is the priority. The fix versions on the ticket include the LTS lines (2024.3.13, 2025.3.8, 2026.3.3), so keep the change small enough to backport.

## Git history findings
- AuthenticatorManager:128 — 71f8fc1864, 2026-03-03, emera.
- StatelessLoginUtils:94 — 43faede73b, 2026-08-07, emera.
- AbstractMediaResourceServlet:119-120 — ebcb176513 (line-ending normalization commit, hides the original author). Session id logging relates to SVY-13343 (14d333115).
- MessageLogger — last real change is the jakarta migration (68e2823c9, SVY-19812). The logging lines are older.
- No prior spec in `docs/` for this key.
