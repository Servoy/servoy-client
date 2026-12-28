# Spec: SVY-21995 — Code audit (client): authentication and request hardening

## 1. Goal

An automated code audit (GitHub run 50281284569, master at 9ce6d78) reported four hardening findings in the client runtime. This case fixes three of them in code. For the fourth (audit finding 2, item 4 below) the fix belongs in Servoy Cloud, and this case only creates the Cloud case for it.

1. **OIDC id_token audience.** An id_token from the identity provider is accepted without checking that it was issued for Servoy's client (`aud`). In the implicit flow this allows token substitution with multi-tenant providers. The same code path also contains a functional bug: OAuth refresh always fails with a `NullPointerException`.
2. **Service upload target.** The `svy_services` upload URL can call any `Function` on any plugin scope. It must be limited to the same functions the browser-to-server API channel allows.
3. **MCP pool key collision.** Two different identities can produce the same MCP client pool key, so one user can get a pooled client that was opened for another user.

4. **Server URL sent to Servoy Cloud.** The `serverUrl` that Servoy sends to Servoy Cloud is built from the request's `Host` header. Servoy Cloud uses it in e-mail links, for example the password-reset link, so a forged `Host` header can send a victim's reset token to an attacker's host. **No change in servoy-client** (decision at spec review): `getServerURL` stays as it is. The fix is that the Cloud builds e-mail links only from URLs registered for the application. This case creates that Cloud case (§3.4).

`HCUtils.replaceForwardedHost`, also named in audit finding 2, gets no code change (§6).

## 2. Background

### 2.1 OIDC id_token verification (item 1)

Files: `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/`

- `JWTValidator.verifyJWT(DecodedJWT, String jwks_uri)` (line 71) fetches the key from the `jwks_uri` and builds `JWT.require(algorithm).acceptIssuedAt(60).acceptNotBefore(60).build()` (line 86). It checks signature, `exp`, `iat` and `nbf`. It checks neither `aud` nor `iss`. A static test hook `setJWTVerifier(BiPredicate<DecodedJWT,String>)` replaces the whole method body; `OAuthHandlerTest` uses it in six tests with `(jwt, jwksUri) -> true`.
- `JWTValidator.checkOauthIdToken(result, solution, authenticator, decodedJWT, request, response, refreshToken, checkNonce)` (line 125):
  - With `checkNonce=true` it gets the OAuth config (`auth`) by removing the token's nonce from the servlet-context nonce cache (`checkNonce`, line 198).
  - With `checkNonce=false` `auth` stays `null` (line 130) and `auth.has(...)` at line 142 throws a `NullPointerException`.
- Callers:
  - `OAuthHandler.checkToken()` (line 134). It handles the code flow (the id_token comes from the provider's token endpoint, protected by the client secret / PKCE) and the implicit flow (`id_token` is a request parameter, line 193). It calls `checkOauthIdToken(..., true)` at line 203.
  - `OAuthHandler.refreshOAuthTokenIfPossible()` (line 362). It reads the OAuth config from the solution custom property `StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES` (line 371), refreshes the token, and calls `checkOauthIdToken(..., false)` at line 380. The NPE is caught at line 383 ("Could not refresh the token"), so refresh never succeeds and the user always falls back to a full login.
  - `CloudStatelessAccessManager.checkPermissions()` (line 171) calls `verifyJWT` directly at line 204 for the Servoy Cloud OAuth refresh. The config is `getOAuthConfigFromTheCloud(...)`.
- The configured client id is `auth.clientId` (`OAuthUtils.OAuthParameters.clientId`). A solution can store a placeholder there instead of the real value, for example `"clientId": "%%google.clientId%%"`; the real value is a server property (`servoy.properties` / admin panel).
  - `OAuthUtils.createOauthService(JSONObject, Map, String)` (line 296) fills in the placeholders with `OAuthPropertyResolver.resolve(auth, settings)`. `resolve` returns a **copy**; the resolved copy only goes into the scribejava `ServiceBuilder`. The caller's object keeps the placeholder.
  - The nonce cache stores the original object before that happens (`generateNonce`, line 229/377, and `cache.put(state, auth)`, line 276). `refreshOAuthTokenIfPossible` reads the config straight from the solution custom properties (line 371).
  - So every `auth` that reaches `checkOauthIdToken` may still hold `%%google.clientId%%`, while the token's `aud` holds the real id (for example `1234.apps.googleusercontent.com`). A plain `auth.getString("clientId")` comparison would reject every login of a solution that uses placeholders.
- `OAuthParameters` (OAuthUtils line 120) has no `issuer` entry.

**Threat (agreed with the author of the stateless-login code):**

- In the code flow the client secret protects the token exchange, so substitution is not possible there.
- In the implicit flow the signature is made with the identity provider's asymmetric key (RS*/ES* via `jwks_uri`). A multi-tenant IdP (Google, Microsoft, Apple) uses the same key for all its clients, and an attacker can obtain a valid nonce by starting a Servoy login. So the only claim that binds the token to Servoy's client is `aud`.
- Exploiting this requires a multi-tenant IdP and a phished sign-in to the attacker's own app. Severity is moderate.

**Refresh bug proof.** `servoy_ngclient.tests/src/test/java/com/servoy/j2db/server/ngclient/auth/JWTValidatorRefreshProofTest.java` is untracked in the working tree. Its test `refreshedIdToken_checkNonceFalse_isVerifiedWithoutNpe` fails today with `NullPointerException: Cannot invoke "org.json.JSONObject.has(String)" because "auth" is null` at `JWTValidator.java:142`. Its control test `control_loginIdToken_checkNonceTrue_reachesVerification` passes.

### 2.2 Service upload (item 2)

- `servoy_ngclient/src/com/servoy/j2db/server/ngclient/AbstractMediaResourceServlet.java`, `callClient(...)` lines 149–169. For the URL `resources/upload/<clientnr>/svy_services/<plugin>/<property>` (`formName == SERVICE_UPLOAD`), the code gets `plugins.<elementName>` from the solution scope and, if `plugin.get(propertyName)` is a Rhino `Function`, calls it with `new JSUpload(item, fieldsMap)`. Nothing else is checked. `MediaResourcesServlet.doPost` and `TusServlet` reach this code. Both require a valid websocket session for the client number.
- For a Java client plugin, `plugin.get(name)` returns a `NativeJavaMethod`, so any plugin method can be called with one `JSUpload` argument.
- For an NG service, `WebServiceScriptable.get()` (`servoy_ngclient/src/com/servoy/j2db/server/ngclient/scripting/WebServiceScriptable.java` lines 286–319) returns both public `api` and `internalApi` functions.
- The browser-to-server channel `NGClient` `callServerSideApi` (`NGClient.java` lines 1589–1618) accepts only `service instanceof WebServiceScriptable` and only `serviceSpec.getInternalApiFunction(methodName) != null`. The upload path is wider than this channel.
- Legitimate callers: `generateServiceUploadUrl(serviceName, apiFunctionName)` in `servoy_ngclient/war/js/servoy.ts:406` and in servoy-eclipse `application.service.ts:462` (Titanium). They are documented in gitbook `extension-dev/component_services/directives_and_filters.md`. No caller in the local repos targets a Java plugin. No `generateServiceUploadUrl` use was found in `servoy-extensions` or `ngdesktop-service`.

### 2.3 MCP pool key (item 3)

- `servoy_mcp/src/com/servoy/mcp/McpClientKey.java`: `toPoolKey()` (line 64) returns `solutionName + "|" + userUid + "|" + tenant`. `equals`/`hashCode`/`toString` use it. `solutionNameFromPoolKey(poolKey)` (line 72) returns the part before the first `|`. Solution names cannot contain `|`.
- `servoy_mcp/src/com/servoy/mcp/McpIdentity.java`: `tenantKey()` (line 219) sorts the tenants (nulls first) and joins them with an unescaped `,`. `toClientKey(solutionName)` (line 210) builds the key. Its Javadoc promises that "two different users never" share a client.
- `servoy_mcp/src/com/servoy/mcp/McpRuntime.java` uses `toPoolKey()` at lines 339 and 370 and `solutionNameFromPoolKey` at lines 198 and 415.
- Collisions:
  - user `a|b` + tenant `""` and user `a` + tenant `b|` both give `sol|a|b|`;
  - tenants `["x,y"]` and `["x","y"]` both give `x,y`.
- Impact: `McpToolExecutor.applyIdentity` (`servoy_mcp/src/com/servoy/mcp/McpToolExecutor.java` lines 118–133) overwrites the user uid, name and groups on every borrow. It calls `setTenantValue` only when the tenant array is non-empty. So a user without tenants can inherit the previous user's tenant filter and solution state.
- Tests: `servoy_mcp_tests/src/test/java/com/servoy/mcp/McpClientKeyTest.java` and `McpIdentityTest.java`.

### 2.4 Server URL sent to Servoy Cloud (item 4)

- `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/StatelessLoginUtils.java`, `getServerURL(HttpServletRequest)` (line 38), builds `scheme://serverName[:port]` + `HTMLWriter.getPath(req)` from `req.getScheme()`, `req.getServerName()` and `req.getServerPort()`. Without a Tomcat `proxyName` or `RemoteIpValve`, `getServerName()` is the request's `Host` header. `HTMLWriter.getPath` (HTMLWriter line 63) already reads a server setting, `servoy.context.path`, and falls back to the request context path.
- It has two callers:
  - `CloudStatelessAccessManager.executeCloudPostRequest` (line 372) sends `postParameters.put("serverUrl", request != null ? StatelessLoginUtils.getServerURL(request) : "https://")` with every Cloud POST (login, forgot password, register, logout, and so on).
  - `OAuthUtils.createOauthService(HttpServletRequest, ...)` (line 278) uses it as the base of the OAuth `redirect_uri`.
- **Confirmed by the author of the stateless-login code: Servoy Cloud uses `serverUrl` in e-mail links, for example the password-reset link.** That makes this attack possible:
  1. The attacker sends a forgot-password request for the victim's e-mail address with `Host: evil.example`.
  2. Servoy sends `serverUrl = https://evil.example/...` to the Cloud.
  3. The Cloud e-mails the victim a reset link to the attacker's host.
  4. The victim clicks it and the reset token reaches the attacker.
- The attack works when a request with a foreign `Host` reaches Tomcat: direct access to the server, or a proxy that passes `Host` through or has a catch-all virtual host. A reverse proxy that routes strictly by host blocks it.
- The OAuth `redirect_uri` is not exploitable this way, because the identity provider only accepts registered redirect URIs.
- `HCUtils.replaceForwardedHost` has no caller in this repo. Its only caller, the admin redirect in the `server` repo (`ConfigServlet`), already has the `servoy.X-Forwarded-Host` / `servoy.X-Forwarded-Proto` settings.

## 3. Design

### 3.1 Item 1: audience (and optional issuer) check on every provider id_token

**3.1.1 One claim check used by all three verification sites.**

Add to `JWTValidator` a package-visible or public static method, for example:

```java
static boolean checkAudienceAndIssuer(DecodedJWT decodedJWT, JSONObject auth)
```

It does the following:

1. Resolve the expected client id in the check itself (decision at spec review: do not change what the nonce cache or the solution config holds). Add a helper in `OAuthUtils`, for example `static String resolveClientId(JSONObject auth)`. It fills in the placeholder of that one value with `OAuthPropertyResolver.resolvePlaceholders(auth.optString(clientId), settings)`, with the same settings source (`ApplicationServerRegistry.get().getServerAccess().getSettings()`) and the same try/catch fallback as `createOauthService` (on failure it uses the raw value). If the result is empty or still contains an unresolved `%%…%%` placeholder, log an error on the `stateless.login` logger and return `false`. `aud` is always required.
2. `aud`: pass only when `decodedJWT.getAudience()` is non-null and contains the resolved client id (exact string match). Otherwise log `"The id_token was not issued for this client (aud mismatch)."` and return `false`. Do not log the token. The audience values may be logged at debug level.
3. `iss`: only when `auth` has a non-empty `issuer` key (resolved the same way). Then `decodedJWT.getIssuer()` must equal it exactly, or log and return `false`. Without an `issuer` key, `iss` is not checked. The reason is that Microsoft `common`/`organizations` endpoints use a different `iss` per tenant, and `jwks_uri` already ties the keys to one provider.

Add `issuer` to `OAuthUtils.OAuthParameters`. Then check that `createOauthService` does not pass the key on as an additional authorization parameter: the `switch` `default` branch skips known parameters, so adding the enum entry is enough. Verify this with a test.

**3.1.2 Where the claim check runs.**

The claim check runs **outside** the `setJWTVerifier` test hook, so the existing tests that stub the signature check still exercise `aud`/`iss`. Order: claims first (cheap, no network), then the signature check via `verifyJWT`.

Change `verifyJWT` to take the config:

```java
public static boolean verifyJWT(DecodedJWT decodedJWT, JSONObject auth) throws MalformedURLException
```

- It reads `jwks_uri` from `auth`. If `jwks_uri` is missing, it logs "The jwks_uri is missing." and returns `false`.
- It calls `checkAudienceAndIssuer` first, then the hook or the real signature verification.
- The hook signature `BiPredicate<DecodedJWT,String>` (token, jwks_uri) stays as is.
- Remove the old 2-arg public `verifyJWT(DecodedJWT, String)` so that no caller can verify a provider token without the audience check. No callers exist in `servoy-eclipse` or `server`. The package `com.servoy.j2db.server.ngclient.auth` is exported, so mention the removal in the commit message.

**3.1.3 `checkOauthIdToken` gets the config for the refresh path.**

Add a `JSONObject oauthConfig` parameter (the config the caller already has):

- `checkNonce == true`: unchanged. `auth` comes from the nonce cache (`checkNonce(...)`); `oauthConfig` is ignored (callers pass `null`).
- `checkNonce == false`: `auth = oauthConfig`. If it is `null`, log an error and return `false` (no NPE).
- Then call `verifyJWT(decodedJWT, auth)`. Both paths therefore get the same aud/iss check.
- Remove the `// TODO check` comment. A refreshed id_token has no nonce, and the refresh token exchange itself (client secret) protects the refresh path.

`OAuthHandler.refreshOAuthTokenIfPossible()` passes the `auth` it read at line 371 as `oauthConfig`. Login via `checkToken()` passes `null`.

Expected runtime effect: OAuth / OAUTH_AUTHENTICATOR refresh (remember-me) now succeeds, so users are asked to log in again less often. This is a behaviour change and needs a manual test against a real provider (§5).

**3.1.4 Cloud refresh (defence in depth).**

`CloudStatelessAccessManager.checkPermissions()` line 204 changes to `JWTValidator.verifyJWT(decodedJWT, oauth)`, where `oauth` is the config from `getOAuthConfigFromTheCloud` (it carries `clientId`; see `CloudStatelessAccessManagerTest` line 1681). If the cloud config has no `clientId`, the refresh is rejected like any other missing-audience case. Today `createOauthService` already fails without a client id, so this does not reduce what works now. Confirm this in a test.

**3.1.5 Cloud login via the nonce path.**

For `SERVOY_CLOUD` the nonce-cache config is the cloud OAuth config, which also contains `clientId`. It gets the same check with no extra code.

### 3.2 Item 2: restrict the `svy_services` upload target

In `AbstractMediaResourceServlet.callClient`, the `SERVICE_UPLOAD` branch:

1. Get `plugins.<elementName>` as today.
2. Accept it only if it is `instanceof WebServiceScriptable`. Otherwise log a warning (`Debug.warn`, same style as `callServerSideApi`) such as `"Upload to svy_services rejected: '" + elementName + "' is not an NG service."` and return without calling anything.
3. Get `WebObjectSpecification spec = service.getServiceSpecification()`. Accept only if `spec != null && spec.getInternalApiFunction(propertyName) != null`. Otherwise log `"Upload to svy_services rejected: '" + propertyName + "' is not an internalApi function of service '" + elementName + "'."` and return. Public `api` functions and unknown names are rejected.
4. Call the function as today: `plugin.get(propertyName, plugin)`, which for an internalApi function returns the `BaseFunction` wrapper around the scope function, called with `new JSUpload(item, fieldsMap)` inside `Context.enter()/exit()`. Do not switch to `executeScopeFunction`: that method converts the arguments as sablo values, and `JSUpload` must reach the handler unchanged.

The uploaded file item is cleaned up after a rejection exactly as it is today when the plugin or function is not found. No new cleanup code is needed unless the existing flow depends on the function being called; verify this while implementing.

The HTTP response stays as it is for the other "not found" cases in this branch. The event dispatcher runs the call asynchronously, so the servlet's response does not depend on the outcome.

Messages concatenate request-derived names (`elementName`, `propertyName`) into log lines. Strip CR/LF from them before logging (log injection, SpotBugs `CRLF_INJECTION_LOGS`).

### 3.3 Item 3: collision-free MCP pool key

**`McpClientKey`:**

- Add a private static `encode(String)` that percent-encodes `%` as `%25` and `|` as `%7C`, in that order (`%` first).
- `toPoolKey()` returns `solutionName + "|" + encode(userUid) + "|" + encode(tenant)`. The solution name is not encoded: it cannot contain `|`, and `solutionNameFromPoolKey` keeps working unchanged.
- `getUserUid()` and `getTenant()` keep returning the raw values.
- For values without `%` or `|` the key text is unchanged. Existing pooled keys and the expectations in `McpClientKeyTest` (`"mcp_sample|alice-uid|acme"`, `"mcp_sample||"`) stay valid.

**`McpIdentity.tenantKey()`:**

- Encode each tenant value before joining with `,`: `%` → `%25`, `,` → `%2C`.
- Render an empty-string element as `%01` (added after code review), so `[""]` no longer gives the same key as no tenants.
- Render a `null` element as `%00`. Neither encoded text nor real input can produce it, so it no longer collides with the literal string `"null"`.
- Keep the current sort, so order-independence is unchanged. Sorting raw values and then encoding gives the same grouping for equal sets.
- Return `null` for no tenants, as today.
- The encoded tenant key is encoded again by `McpClientKey` (`%` → `%25`). Double encoding is injective, so this is fine.

Update the `McpIdentity.toClientKey` Javadoc only if the wording no longer matches. The guarantee "two different users never" share a client now holds.

### 3.4 Item 4: Servoy Cloud case (no client change)

Decision at spec review: no code change in servoy-client. `StatelessLoginUtils.getServerURL` and `CloudStatelessAccessManager.executeCloudPostRequest` stay as they are. For the OAuth `redirect_uri`, the identity provider only accepts registered redirect URIs, so a forged `Host` only causes an error. The `serverUrl` sent to the Cloud is only a risk because the Cloud trusts it for e-mail links, so the fix goes there.

**Servoy Cloud case: created as SVY-22020** (linked "Relates" to SVY-21995). It also asks the Cloud team whether the Cloud knows the valid URLs per application; if not, a runtime setting follows in a separate case. Content:

- **Title:** `Servoy Cloud: do not build e-mail links from the client-supplied serverUrl (Host-header poisoning)`
- **Type:** Bug. **Operational categorization:** Maintenance - Security & Compliance (recommended; confirm with the user when creating it).
- **Content:**
  - Problem: the runtime sends `serverUrl` with every Cloud POST. Its host part comes from the HTTP `Host` header of the end user's request. The Cloud puts it in e-mail links such as the password-reset link, so a forged `Host` header sends a victim's reset token to the attacker's host.
  - Requested fix: build e-mail links only from URLs registered for the application in the Cloud, or reject a `serverUrl` whose origin is not in the application's allow-list.
  - Context: found in the SVY-21995 code audit. The runtime keeps sending `serverUrl` (also used for logout and other Cloud calls), so the Cloud must validate it.
- **Link** the new case to SVY-21995 with "Relates".
- Show the case text to the user and get confirmation before creating it (servoy-jira skill).

### 3.5 Git history

From the triage report:

- `JWTValidator.verifyJWT` line 86 and the `checkNonce` block (lines 128–142, including `// TODO check`) come from `38c6b3983` (emera, 2025-01-17, "SVY-19791 stateless login - support refreshing the token when using SERVOY_CLOUD with oauth"). They were later reworked in `1ce018840` (SVY-20792) and `0f9b3cf0b` (SVY-21254, LoginResult). The missing audience check and the `auth == null` refresh path have existed since `38c6b3983`. They are not a regression, and no commit says they are intentional.
- The service upload branch (`svy_services`, `generateServiceUploadUrl`) comes from `0a80671a7` (Johan Compagner, 2019-08-02, "SVY-13996 spike: … ngdesktop file plugin"), a spike. It was moved into `AbstractMediaResourceServlet` by `dc0d581de` (SVYX-296, tus upload, 2021). No access restriction was ever designed.
- `McpClientKey` comes from `9f650f6ca` ("SVY-21326 MCP server for Servoy solutions [ai]"). It never had escaping.
- `StatelessLoginUtils.getServerURL` was last changed by `43faede73` (SVY-21856) without touching the URL logic. It has always built the URL from the request; no public-URL setting ever existed. `HCUtils.replaceForwardedHost` has no caller in this repo.

## 4. Implementation plan

Edit all files inside Eclipse projects through the `eclipse-coder` tools (AGENTS.md §2). Run `getCompilationErrors` after each change.

1. `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/OAuthUtils.java`
   - Add `issuer` to `OAuthParameters`.
   - Add `resolveClientId(JSONObject auth)` and a matching `resolveIssuer(JSONObject auth)` (or one `resolveOptString(auth, key)`), using `OAuthPropertyResolver.resolvePlaceholders` on that single value, with the same settings source and fallback as `createOauthService`. The objects in the nonce cache and the solution config are not changed.
2. `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/JWTValidator.java`
   - Add `checkAudienceAndIssuer(DecodedJWT, JSONObject)` (§3.1.1).
   - Replace `verifyJWT(DecodedJWT, String)` with `verifyJWT(DecodedJWT, JSONObject auth)`: jwks_uri from `auth`, claims check, then hook or real signature verification (§3.1.2).
   - Add the `JSONObject oauthConfig` parameter to `checkOauthIdToken`, use it when `checkNonce == false`, and add the null guard. Remove `// TODO check` (§3.1.3).
3. `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/OAuthHandler.java`
   - Line 203: pass `null` as `oauthConfig`.
   - Line 380: pass `auth`.
4. `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/CloudStatelessAccessManager.java` line 204: call `verifyJWT(decodedJWT, oauth)`.
5. `servoy_ngclient/src/com/servoy/j2db/server/ngclient/AbstractMediaResourceServlet.java`: restrict the `SERVICE_UPLOAD` branch (§3.2). Add the import `com.servoy.j2db.server.ngclient.scripting.WebServiceScriptable` (same bundle, no MANIFEST change).
6. `servoy_mcp/src/com/servoy/mcp/McpClientKey.java`: `encode` and the new `toPoolKey()` (§3.3).
7. `servoy_mcp/src/com/servoy/mcp/McpIdentity.java`: encode the tenant values in `tenantKey()` (§3.3).
8. Tests in `servoy_ngclient.tests`, package `com.servoy.j2db.server.ngclient.auth`:
   - **Keep `JWTValidatorRefreshProofTest` as a regression test.** The test-generation phase may rename it (for example `JWTValidatorTest`) or fold it into a proper test class, but must not delete its two scenarios. Adapt it to the new signature: the refresh scenario passes an OAuth config with `jwks_uri` and `clientId` as `oauthConfig`, and the provider token gets `withAudience(clientId)`. It must pass after the fix: no NPE, and the verifier hook is reached.
   - New `JWTValidator` cases:
     - `aud` missing → rejected;
     - `aud` is a different client → rejected;
     - `aud` matches → hook reached;
     - `aud` is an array containing the client id → accepted;
     - `clientId` is a `%%key%%` resolved from settings → the match uses the resolved value;
     - `clientId` missing or unresolved → rejected;
     - `issuer` configured and matching → accepted; configured and different → rejected; not configured → any `iss` accepted;
     - `checkNonce=false` with `oauthConfig == null` → `false`, no exception.
   - `OAuthHandlerTest`: every existing test that builds a provider id_token and stubs `setJWTVerifier` must add `.withAudience(<clientId of its config>)`, because the claim check is not behind the hook (tests around lines 455, 579, 686, 952, 1288). Add one end-to-end test: a refresh through `OAuthHandler.checkUser` → `refreshOAuthTokenIfPossible` is authenticated (mock the provider refresh the way the existing tests mock the token endpoint). Add one test: an implicit-flow id_token with a foreign `aud` is rejected.
   - `CloudStatelessAccessManagerTest`: the cloud refresh with a foreign `aud` returns `false`; with a matching `aud` it continues to the cloud call.
   - `OAuthUtils` / `createOauthService`: an `issuer` key in the config is not sent as an additional authorization parameter.
9. Tests in `servoy_ngclient.tests`, package `com.servoy.j2db.server.ngclient`: an upload test (extend `MediaResourcesServletTest` or add a test of `callClient`) that covers:
   - an internalApi function of a `WebServiceScriptable` is called with a `JSUpload`;
   - a public `api` function is not called;
   - an unknown name is not called;
   - a Java plugin scope object (not a `WebServiceScriptable`) is not called;
   - the regular form/component upload branch is unaffected.
10. Tests in `servoy_mcp_tests`, package `com.servoy.mcp`:
    - `McpClientKeyTest`: user `a|b` + tenant `""` ≠ user `a` + tenant `b|`; a `%` in a value does not collide with its encoded form (for example user `a%7Cb` vs `a|b`); `solutionNameFromPoolKey` returns the solution for keys with `|` in the user or tenant; existing expectations unchanged.
    - `McpIdentityTest`: tenants `["x,y"]` ≠ `["x","y"]`; `[null]` ≠ `["null"]`; same tenants in a different order → equal keys (existing behaviour kept).
11. Servoy Cloud case (item 4, no code): create the case of §3.4 with the servoy-jira skill, after showing its text to the user and getting confirmation, and link it to SVY-21995 ("Relates"). The orchestrator does this at the Phase 6 commit gate; the coding phase does not.
12. Run the affected test classes with `eclipse-ide_runJUnitTests`, or `mvn clean verify -pl servoy_ngclient.tests,servoy_mcp_tests -am`.
13. Commit with subject `SVY-21995 <summary> [ai]` (AGENTS.md §3). The changes are user-visible (aud now enforced, refresh now works, upload restricted), so add the Jira `release_notes` label and a `Release notes <version>:` comment once the fix is committed in a release (servoy-jira skill).

## 5. Acceptance criteria

- [ ] An id_token whose `aud` does not contain the resolved `clientId` is rejected in all three paths: implicit-flow login, code-flow login, and OAuth refresh. The Servoy Cloud refresh rejects it too.
- [ ] An id_token without `aud`, or a config without a resolvable `clientId`, is rejected with an error on the `stateless.login` logger.
- [ ] A `%%key%%` `clientId` is resolved through `OAuthPropertyResolver` before the comparison.
- [ ] `iss` is checked only when the OAuth config has an `issuer` key, and then must match exactly. Configs without `issuer` behave as before apart from the `aud` check.
- [ ] `JWTValidatorRefreshProofTest` (or its renamed/folded successor) is in the repo, both its scenarios pass, and `checkOauthIdToken(..., checkNonce=false, ...)` no longer throws a `NullPointerException`.
- [ ] OAuth / OAUTH_AUTHENTICATOR refresh succeeds end to end in a unit test, and in a manual test against one real provider (for example Google) with `access_type=offline`.
- [ ] The `aud`/`iss` check is not bypassed by `JWTValidator.setJWTVerifier`.
- [ ] A `svy_services` upload calls only an `internalApi` function of an NG service (`WebServiceScriptable`). Public `api` functions, unknown names and Java plugin methods are not called, and a warning is logged.
- [ ] The existing upload consumers keep working: `generateServiceUploadUrl` targets that are `internalApi` functions, and form/component uploads.
- [ ] Distinct `(userUid, tenant)` pairs, including values with `|`, `%` or `,` and `null` tenant elements, give distinct `McpClientKey`s. `solutionNameFromPoolKey` still returns the solution name. Keys without special characters are unchanged.
- [ ] `StatelessLoginUtils.getServerURL` and `CloudStatelessAccessManager.executeCloudPostRequest` are unchanged.
- [ ] A Servoy Cloud case for building e-mail links only from registered URLs is created and linked to SVY-21995 (after user confirmation).
- [ ] No new compilation errors and no new SpotBugs findings of the two highest severity levels in the changed code. All tests in `servoy_ngclient.tests` and `servoy_mcp_tests` pass.

## 6. Out of scope

- `HCUtils.replaceForwardedHost` (part of audit finding 2). It has no caller in this repo. Its only caller, the admin redirect in the `server` repo, already has the `servoy.X-Forwarded-Host` / `servoy.X-Forwarded-Proto` settings and only redirects the requester's own request.
- A trusted-proxy list or parsing of `X-Forwarded-*` / `Forwarded` headers in Servoy. Tomcat `RemoteIpValve` covers that.
- Any change to `StatelessLoginUtils.getServerURL` or a public-URL setting in servoy-client (decision at spec review). The OAuth `redirect_uri` is protected by the identity provider's registered redirect URIs.
- The Servoy Cloud fix itself (allow-list of registered URLs for e-mail links). It is done in the separate Cloud case (§3.4).
- `OAuthHandler.handleLoginFailed` redirect (AGENTS.md §5, not an open redirect).
- The refresh token in the Servoy JWT, rate limiting, and SecuritySupport (AGENTS.md §5).
- An `azp` check for tokens with several audiences. Auth0's `withAudience` accepts a token whose `aud` array contains the client id.
- A designated upload-handler registry, or opening public `api` functions as upload targets.
- Changes to `McpToolExecutor.applyIdentity` (for example clearing the tenant filter when the tenant array is empty). With collision-free keys a client is never shared across identities, so this is not needed for this case.
- SVY-21992 (linked, unrelated audit item).

## 7. Open questions

| Question | Owner | Status |
|----------|-------|--------|
| Item 1: is `aud` always required and equal to the resolved `clientId` (default used here), or should a config be able to opt out, for example for a custom provider whose `aud` differs from `clientId`? | user (spec review) | **decided: always required** |
| Item 1: is `iss` checked only when the config has an explicit `issuer` key (default used here), or never, or always? Always would break Microsoft `common`/`organizations` multi-tenant configs. | user (spec review) | **decided: only with an explicit `issuer` key** |
| Item 1: the `checkNonce=false` path gets the OAuth config passed in (the one `refreshOAuthTokenIfPossible` already has), so refresh works and gets the same aud check. This changes runtime behaviour (fewer forced re-logins). Accepted? | user (spec review) | **decided: accepted** |
| Item 1: the Servoy Cloud refresh in `CloudStatelessAccessManager` gets the aud check as defence in depth, using the `clientId` from `getOAuthConfigFromTheCloud`. Accepted? | user (spec review) | **decided: yes** |
| Item 1: removing the public 2-arg `verifyJWT(DecodedJWT, String)` from the exported package (no callers in servoy-eclipse / server). Accepted, or keep it deprecated? | user (spec review) | **decided: remove** |
| Item 2 (upload): only an NG service (`WebServiceScriptable`) and only an `internalApi` function, the same rule as `NGClient.callServerSideApi`. Public `api` functions, Java plugins and unknown names are logged and rejected. Accepted, given that a third-party NG service might use a public `api` function as upload target (none found in the local repos)? | user (spec review) | **decided: internalApi only** |
| Item 3 (MCP): encode `|`/`%` in the user and tenant segments of the pool key, and `,`/`%`/null in `tenantKey()`. `solutionNameFromPoolKey` keeps working. Accepted? | user (spec review) | **decided: yes** |
| Fix versions on the case are 2026.12, 2026.3.3 LTS, 2025.3.8 LTS and 2024.3.13 LTS. `servoy_mcp` may not exist on the older LTS lines, so item 3 may only apply where it exists. Confirm which branches get which items. | user | **decided: start on master; backports to the LTS lines are decided afterwards** |
| Servoy Cloud: does the cloud use `serverUrl` in e-mail links? | author of the stateless-login code | **answered: yes, for example the password-reset link** → Cloud case to create (§3.4) |
| Item 4: client-side setting for the public URL? | user (spec review) | **decided: no client change, Cloud case only** |
