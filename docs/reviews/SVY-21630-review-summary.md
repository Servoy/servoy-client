# Review Summary — SVY-21630: MCP server: bound the client pool and wire a shutdown drain

**Risk: MODERATE.** The default per-key client cap is effectively 100 where the pool actually ran with 8 before (`McpRuntime.java:186-191`), and each pooled client holds a licence. Behaviour on licence exhaustion was not checked.

**Scope reviewed:** servoy-client `8da91326b`, server `0e6a2f36d` (both on `release`). Fix Version 2026.12 (unreleased): release-target check MATCH.

## Manual test plan

**Verifying the fix**
1. Set `servoy.mcpClientPool.maxClientsPerSolUsrTenant=2` and `servoy.mcpClientPool.waitForAvailableClientTimeout=3`, restart (read at class load), and check the four rows on `/servoy-admin` with their defaults.
2. Call a slow tool 3 times in parallel with one token: two run, the third returns the pool-busy tool error after about 3 s, with no user or tenant in the text.
3. Check a fast tool for the same key, and a second user's token (must not be blocked).
4. Set `maxTotalClients=2` and repeat across two users.
5. Set a non-numeric value, restart, and check for one WARN and the default being used.
6. Stop or undeploy with idle pooled clients: clients shut down in the log, stop not noticeably delayed.
7. Call `tools/list` while the scan key is blocked and check for HTTP 503 with `Retry-After`.

**Regression checks**
1. Default settings, 20 concurrent calls for one user with fewer than 20 licences: record clients opened, whether NG/rest_ws logins still work, and the error text.
2. `maxTotalClients=1` held by a long call, several anonymous requests to `/mcp/<solution>` on a fresh start: record response times.
3. In Developer, edit a script method in an MCP solution and check the next tool call re-scans without errors.
4. Build `j2db_server` together with servoy-client containing `8da91326b`.

Automated: `McpRuntimePoolTest`, `McpRuntimeSettingsTest`, `McpProtocolIntegrationTest` (not run during the review; the author checked pool2 behaviour against 2.4.2 and 2.12.0, target is 2.13.1).

## Possible improvements / follow-ups
- Consider a lower default per-key cap, or a non-default `maxTotalClients`; licence exhaustion in client creation has no specific handling.
- The tool scan runs before authentication and, with the pool saturated (needs `maxTotalClients` set), can hold servlet threads for the wait timeout behind two monitors. Consider failing fast for the scan.
- Admin page descriptions should say the values apply only after a restart.
- The old javadoc said the pool was unlimited on purpose; the ticket asked for fail-fast plus WARN at about 100. The author chose a 10 s wait and added `maxTotal` (default -1) without idle eviction. No recorded human decision.
- `drain()` closes the static runtime synchronously inside servlet destroy; check stop time and that no second context shares `McpRuntime`.
- Documentation drift: `AGENTS.md` omits `servoy_mcp`; the triage mentions tests in `servoy_mcp_tests`, but they are in `servoy_mcp/src/test/java`.

No proof tests were written.
