# Triage Report — SVY-21995

**Subject:** Code audit (client): authentication and request hardening

**Verdict:** PROCEED

## Reported problem
An automated GitHub code audit (run 50281284569, master at 9ce6d78) lists four independent hardening findings. The ticket has no comments, and the scanner itself did not validate two of the findings:

| # | Location | CWE | Finding as reported |
|---|----------|-----|---------------------|
| 1 | `JWTValidator.verifyJWT()` line 86 | 345 | The OIDC id_token is verified without an audience (`aud`) or issuer (`iss`) requirement. The refresh path skips the nonce. |
| 2 | `HCUtils.replaceForwardedHost()` line 122, `StatelessLoginUtils.getServerURL()` line 41 | 348 / 644 (unconfirmed) | `X-Forwarded-*`, `Forwarded` and `Host` are used to build absolute URLs without a trusted-proxy check. |
| 3 | `AbstractMediaResourceServlet.callClient()` line 156 | 470 | The service upload URL names a plugin and a property, and any `Function` on any plugin scope gets called with the upload. |
| 4 | `McpClientKey.toPoolKey()` line 66 | 706 (unconfirmed) | The pool key is `solution|user|tenant` with no escaping, so two different identities can produce the same key. |

The ticket proposes a fix for each item: add aud/iss checks, add a trusted-proxy or fixed-public-URL setting, restrict the upload to designated handlers, and escape the key or use a structured one.

None of the findings touch the accepted design decisions in AGENTS.md §5 (SecuritySupport DESede, the `loginFailedUrl` redirect, the refresh token in the Servoy JWT, rate limiting). The `handleLoginFailed` redirect in `OAuthHandler` is in the same area but was not reported, and it stays out of scope.

## Root-cause assessment

### 1. JWT audience/issuer: **real**, and it hides a second, functional bug
- `servoy_ngclient/src/com/servoy/j2db/server/ngclient/auth/JWTValidator.java:86` builds `JWT.require(algorithm).acceptIssuedAt(60).acceptNotBefore(60).build()`. Nothing checks `aud` or `iss`. No `withAudience` or `withIssuer` call exists anywhere in `servoy_ngclient/src` except where the Servoy token itself is created (`SvyTokenBuilder` issuer `"svy"`).
- **Attack in the implicit flow.** `OAuthHandler.checkToken()` (lines 191–203) accepts `id_token` as a request parameter. The only bindings are a server-side nonce and a signature check against the configured `jwks_uri`. With multi-tenant identity providers such as Google, Microsoft or Apple, every application registered at the provider gets tokens signed with the same JWKS. An attacker who runs their own app at that provider can do this:
  1. Start a Servoy login to obtain a live nonce.
  2. Have a victim sign in to the attacker's app with that nonce.
  3. Post the resulting id_token to Servoy.

  The signature and the nonce both pass, and the attacker is logged in as the victim. This is the token-substitution attack that OIDC Core §3.1.3.7 / §3.2.2.11 prevents by requiring `aud` to contain the client_id. The nonce does not stop it, because the attacker chooses the nonce in step 2. The ticket's remark that "the nonce check limits the risk" is only true for the code flow.
- **The refresh path does not "skip the nonce". It never works.** `OAuthHandler.refreshOAuthTokenIfPossible()` (line 380) is the only caller that passes `checkNonce=false`. In that case `checkOauthIdToken` leaves `auth = null` (line 130) and then calls `auth.has(...)` (line 142), which throws a `NullPointerException`. The `catch (Exception)` at line 383 logs "Could not refresh the token" and returns `false`. As a result, OAuth / OAUTH_AUTHENTICATOR remember-me refresh never succeeds, and the user falls back to a full login. This bug is not security-relevant, but any fix to item 1 has to touch this code anyway.
- `CloudStatelessAccessManager.checkPermissions()` line 204 calls `verifyJWT` directly. That id_token comes straight from the provider's token endpoint over TLS, in reply to Servoy's own refresh call, so an attacker cannot inject it. An aud check there is defence in depth only.
- **Expected audience.** The audience is `auth.clientId`. It may be a `%%key%%` placeholder that `OAuthUtils.createOauthService` resolves through `OAuthPropertyResolver`, so the check must use the resolved value. Issuer is less clear-cut: the Microsoft `common`/`organizations` endpoints return a different `iss` for each tenant, so a strict `iss` match would break multi-tenant Azure configs. The `jwks_uri` already ties the key set to one provider.

### 2. Forwarded headers / Host: **not a code defect in this repo**, a deployment concern
- `HCUtils.replaceForwardedHost` has no caller in servoy-client. Its only caller in the local repos is `server/j2db_server/.../ConfigServlet.java:5497`, which redirects the admin request to its own URL. That code even sets the headers from the settings `servoy.X-Forwarded-Host` and `servoy.X-Forwarded-Proto` (lines 5492–5495), so a fixed public host setting already exists. A spoofed header there only redirects the attacker's own request. That is self-inflicted unless a cache in front stores the response.
- `StatelessLoginUtils.getServerURL()` uses `req.getServerName()`, which comes from the Host header. It feeds two things:
  - The OAuth `redirect_uri` (`OAuthUtils:278`). The identity provider checks it against the registered redirect URIs, so a spoofed Host only produces a provider error.
  - The `serverUrl` sent to Servoy Cloud (`CloudStatelessAccessManager:372`). This is the only plausible risk. If the cloud builds e-mail links (for example a password reset) from `serverUrl`, Host-header poisoning could send those links to an attacker's host. Whether the cloud does that is not visible from this repo.
- The standard fix is at the infrastructure layer: Tomcat `proxyName`/`proxyPort` on the Connector, `RemoteIpValve` with `internalProxies`, or a reverse proxy that overwrites `Host`. This matches the AGENTS.md position on rate limiting. A new "public URL" setting would be a feature, not a fix.

### 3. Service upload calls any plugin function: **real**
- `AbstractMediaResourceServlet.callClient()` lines 149–169 run for `resources/upload/<clientnr>/svy_services/<plugin>/<property>` from `MediaResourcesServlet.doPost` and `TusServlet`. The code looks up `plugins.<plugin>.<property>` and calls it with a `JSUpload` if it is a Rhino `Function`. Nothing else is checked.
- The request needs a valid websocket session for that HTTP session and client number (`MediaResourcesServlet:408–415`). The attacker is therefore an authenticated user of their own client. What they gain is the ability to call server-side code that the solution never exposed to the browser:
  - For a Java plugin, `plugin.get(name)` returns a `NativeJavaMethod`, which is a `Function`, so any client-plugin method can be called with one `JSUpload` argument. Rhino coerces the argument for `String` or `Object` parameters, so this is more than a theoretical gap.
  - For an NG service (`WebServiceScriptable.get()` lines 286–319), both the public `api` functions and the `internalApi` functions are returned. The regular browser-to-server channel, `NGClient` `callServerSideApi` (lines 1589–1618), allows **only** `getInternalApiFunction`. The upload path is therefore wider than the channel that was designed for it.
- Legitimate callers: `generateServiceUploadUrl(serviceName, apiFunctionName)` in `servoy_ngclient/war/js/servoy.ts:406` and in `servoy-eclipse` `application.service.ts:462` (Titanium), documented in gitbook `extension-dev/component_services/directives_and_filters.md`. The parameter names say *service*. No caller in the local repos targets a Java plugin.

### 4. MCP pool key collision: **real, low severity, cheap to fix**
- `servoy_mcp/src/com/servoy/mcp/McpClientKey.java:66` concatenates `solution|userUid|tenant`. `equals`/`hashCode` (lines 84–96) and the pool (`McpRuntime:339, 370`) use that string. Two collisions are possible:
  - User `a|b` with tenant `""` and user `a` with tenant `b|` both give `sol|a|b|`.
  - `McpIdentity.tenantKey()` (line 226) joins the sorted tenants with an unescaped `,`, so tenants `["x,y"]` and `["x","y"]` also collide.
- A colliding key gives one user a pooled client that a different user had. `McpToolExecutor.applyIdentity` does overwrite the user uid, user name, groups and tenant filter on every borrow, which limits the damage. However, it only calls `setTenantValue` when the tenant array is non-empty (lines 125–133). A user without tenants can therefore inherit the previous user's tenant filter, and any solution state (globals, cached foundsets) carries over. The class Javadoc says "two different users never do" share a client, and the code does not yet guarantee that.
- Exploiting this requires the solution's authenticator to return a `userUid` or tenant value that an attacker controls and that contains `|` or `,`. That is unusual but possible, for example with self-chosen user names. Solution names cannot contain `|`, so `solutionNameFromPoolKey` stays correct if the user and tenant segments are encoded.

## Ticket premise check
- **Item 1:** The premise holds and is understated. The aud check is the real control. The "refresh skips the nonce" concern is moot, because that path NPEs before it verifies anything. Making `iss` mandatory, as proposed, is risky for multi-tenant Microsoft configs. Recommend aud required, and iss checked only where the config states an expected issuer.
- **Item 2:** The premise is weak for this repo. Neither method can be exploited as-is from servoy-client: the only `replaceForwardedHost` caller is self-redirect code in `server`, and the OAuth redirect_uri is checked by the provider. The cloud `serverUrl` question belongs to the Servoy Cloud team, and Host-header trust is a reverse-proxy/Tomcat configuration matter.
- **Item 3:** The premise holds. "Restrict to designated upload handlers" is best done by matching the existing `callServerSideApi` rule (NG services, `internalApi` only) rather than by inventing a new handler registry.
- **Item 4:** The premise holds. The fix is local to `McpClientKey` and `McpIdentity.tenantKey`.

## Approaches considered
1. **Fix items 1, 3 and 4, and leave item 2 as no action. (Recommended)**
   - Item 1:
     - Pass the expected audience into `verifyJWT` (`withAudience(resolvedClientId)`), from both `checkOauthIdToken` and the Cloud refresh.
     - In `checkOauthIdToken`, use the solution's OAuth config when `checkNonce` is false, which removes the NPE so that refresh works and is verified.
     - Optional: `withIssuer` when the config has an `issuer` key.
   - Item 3: in the `svy_services` branch, accept only a `WebServiceScriptable` and only a function the service spec lists in `internalApi`. Log and ignore anything else.
   - Item 4: encode the user and tenant segments (for example percent-encode `|` and `%`, or length-prefix each part), and encode the tenant values in `tenantKey()`. Keep `solutionNameFromPoolKey` working.
   - Pros: closes the two real attack paths (token substitution and wide plugin invocation) and the key collision. Makes OAuth refresh work for the first time. Each change is small and testable with the existing tests (`OAuthHandlerTest`, `CloudStatelessAccessManagerTest`, `McpClientKeyTest`).
   - Cons: an aud check rejects tokens from configs whose `clientId` differs from the token's `aud`, for example a misconfigured custom provider. Making refresh work changes runtime behaviour (fewer forced re-logins) and needs testing against a real provider. Item 3 may break a third-party NG service that uses a *public* `api` function as an upload target; none were found in the local repos.
2. **Fix item 1 only.**
   - Pros: smallest change, and it targets the most serious finding.
   - Cons: leaves the item 3 privilege gap and the item 4 collision, both of which are cheap to close.
3. **All four items, including a new trusted-proxy / public-URL setting for item 2.**
   - Pros: answers every finding.
   - Cons: item 2 then becomes a new configuration feature spanning `servoy-client` and `server`. That duplicates what Tomcat `proxyName` / `RemoteIpValve` and the existing `servoy.X-Forwarded-Host` / `servoy.X-Forwarded-Proto` settings already provide, for a risk that cannot be shown from this repo.
4. **No code change.**
   - Pros: no regression risk.
   - Cons: leaves a confirmed id_token substitution path in the implicit OAuth flow, an upload endpoint wider than the API channel it mirrors, and a pool key that breaks its own documented guarantee. Not defensible for items 1 and 3.

## Recommendation
**PROCEED with approach 1.**

Each item and the action it gets:

| # | Classification | Action |
|---|----------------|--------|
| 1 | Real | Fix. Add an `aud` check against the resolved `clientId`; check `iss` only when the config has an `issuer` key; fix the `checkNonce=false` NPE in `checkOauthIdToken` so that refresh works and gets the same aud check. |
| 2 | **Updated after triage:** real for the Cloud `serverUrl`. The author confirmed that Servoy Cloud builds e-mail links (password reset) from it, so a forged `Host` header can steal reset tokens. Decision: no change in servoy-client; a separate Servoy Cloud case fixes it (see the spec, §3.4). | No client change. Document Tomcat `proxyName`/`RemoteIpValve` and the existing `servoy.X-Forwarded-Host`/`-Proto` settings. Ask the Servoy Cloud team whether `serverUrl` ends up in e-mails, and open a separate case only if it does. |
| 3 | Real | Fix. Limit the `svy_services` branch to `WebServiceScriptable` + `internalApi`, the same rule as `callServerSideApi`. |
| 4 | Real, low severity | Fix. Encode the key parts in `McpClientKey`, and the tenant values in `McpIdentity.tenantKey()`. |

Decisions for the human before the spec:
- Item 3: should service *public* `api` functions stay allowed as upload targets for backward compatibility, or is `internalApi`-only acceptable? `internalApi`-only is recommended, to match `callServerSideApi`.
- Item 1: is an `iss` check wanted at all, given the Microsoft multi-tenant variation, or is aud alone enough? Aud alone plus an optional `issuer` config key is recommended.

Tests go in `servoy_ngclient.tests` (`auth/JWTValidator*`, `OAuthHandlerTest`, an upload-servlet test) and `servoy_mcp_tests` (`McpClientKeyTest`), following AGENTS.md.

## Git history findings
- `JWTValidator.verifyJWT` line 86 and the `checkNonce` block (lines 128–142, including `// TODO check`) come from `38c6b3983`, emera, 2025-01-17, "SVY-19791 stateless login - support refreshing the token when using SERVOY_CLOUD with oauth". The method signature was later reworked in `1ce018840` (SVY-20792) and `0f9b3cf0b` (SVY-21254, LoginResult). The audience omission and the `auth == null` path when `checkNonce=false` have been there since `38c6b3983`. They are not a regression, and no commit explains them as intentional.
- The service upload branch: `svy_services` and `generateServiceUploadUrl` came from `0a80671a7`, Johan Compagner, 2019-08-02, "SVY-13996 spike: investigate how a ngdesktop file plugin could work…", which started as a spike. The code was moved into `AbstractMediaResourceServlet` by `dc0d581de` (SVYX-296, tus upload, 2021). No access restriction was ever designed in.
- `McpClientKey` came from `9f650f6ca`, "SVY-21326 MCP server for Servoy solutions [ai]", which is recent and has no escaping.
- `StatelessLoginUtils.getServerURL` was last changed by `43faede73` (SVY-21856, CSRF on cloud forms), which did not touch the URL logic. `HCUtils.replaceForwardedHost` has no caller in this repo; the `server` repo's `ConfigServlet` uses it together with the `servoy.X-Forwarded-Host` / `servoy.X-Forwarded-Proto` settings.
- Linked: SVY-21992 (a separate audit item about inline script browser arguments) is unrelated to these code paths.
