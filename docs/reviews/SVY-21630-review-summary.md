# Review Summary — SVY-21630: MCP server: bound the client pool and wire a shutdown drain

**Risk: LOW.** The only finding with real weight is conditional: the tool scan runs before authentication and, when the pool is saturated, can wait up to the 10 s timeout and hold servlet threads (`McpSolutionServer.java:151-181`, `McpToolRegistry.java:113-125`). It needs `maxTotalClients` set and no authentication in front of `/mcp/*`.

The earlier MODERATE rating rested on the per-key default moving from the effective 8 to 100 and on licence use. Both were dropped: the ticket asked for a cap of about 100 per key, and pooled headless clients take licences through the standard Servoy licence algorithm, so a burst cannot exceed the available licences (confirmed by the reviewer).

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
1. With default settings, run concurrent tool calls beyond the available licences and check the error text the caller gets when a licence is refused.
2. `maxTotalClients=1` held by a long call, several anonymous requests to `/mcp/<solution>` on a fresh start: record response times.
3. In Developer, edit a script method in an MCP solution and check the next tool call re-scans without errors.
4. Build `j2db_server` together with servoy-client containing `8da91326b`.

Automated: `McpRuntimePoolTest`, `McpRuntimeSettingsTest`, `McpProtocolIntegrationTest` (not run during the review; the author checked pool2 behaviour against 2.4.2 and 2.12.0, target is 2.13.1).

## Possible improvements / follow-ups
- The tool scan waits for a pool slot before the request is authenticated. Consider failing fast for the scan, or confirm that something upstream authenticates `/mcp/*`.
- Check how a refused licence reaches the MCP caller (probably the generic "tool failed, see server log" result rather than the pool-busy message).
- Admin page descriptions should say the values apply only after a restart.
- The old javadoc said the pool was unlimited on purpose; the author chose a 10 s wait with `blockWhenExhausted=true` and added `maxTotal` (default -1) without idle eviction, instead of the fail-fast plus WARN the ticket described.
- `drain()` closes the static runtime synchronously inside servlet destroy; check stop time and that no second context shares `McpRuntime`.
- The server commit compiles only against servoy-client with `8da91326b`; merge both repos together.
- Documentation drift: `AGENTS.md` omits `servoy_mcp`; the triage mentions tests in `servoy_mcp_tests`, but they are in `servoy_mcp/src/test/java`.

## Verification status
Confirmed in the diff: the old pool config was built but never passed to the pool, so the pool ran on commons-pool2 defaults. Not run: tests, compile, Spotbugs, a live server. The scan-path finding comes from the synthesis subagent's reading of the code and was not re-read by the reviewer. No proof tests were written.
