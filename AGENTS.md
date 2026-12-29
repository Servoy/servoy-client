# Agent Guidelines for Servoy Runtime Codebase

Welcome, AI Agent! This repository contains the core **Servoy runtime code** (including Servoy Developer, Eclipse integration, plugins, extensions, and various web/smart/headless clients). To ensure safety, consistency, and proper integration with the Eclipse workspace environment, you must adhere strictly to the following developer and automation workflows.

---

## 1. Repository Projects Analysis

This Git repository contains **7 core projects/plugins** forming the Servoy runtime. Understanding their roles and relationships is crucial for making architectural and design-compliant edits:

### 1. `servoy_base`
- **Type:** Eclipse Plugin / OSGi Bundle (`eclipse-plugin`)
- **Main Role:** Base persistence, querying, and the Solution Model APIs.
- **Key Focus:** Defines the foundational data processing structures, querying frameworks (`com.servoy.base.query`), persistent object mappings, and solution models (`com.servoy.base.solutionmodel`).
- **Crucial Detail:** Does not contain any UI or platform-specific libraries. It forms the lowest-level layer of the application.

### 2. `servoy_shared`
- **Type:** Eclipse Plugin / OSGi Bundle (`eclipse-plugin`)
- **Main Role:** Shared runtime logic, database connectivity, and JavaScript scripting engine.
- **Key Focus:** Serves as the central engine shared between different clients/servers. Implements the script execution interface using Mozilla Rhino (`org.eclipse.dltk.javascript.rhino`), core database processing (`com.servoy.j2db.dataprocessing`), serialization, i18n, and plugin APIs.
- **Crucial Detail:** Re-exports `servoy_base`. It acts as the backbone of both headless, desktop (smart), and web (NG) clients.

### 4. `servoy_headless_client`
- **Type:** Eclipse Plugin / OSGi Bundle (Manifest-first)
- **Main Role:** Headless client execution for server-side processing.
- **Key Focus:** Allows executing Servoy logic and calculations on the server without any graphical user interface. Contains servlet integrations and HTML/web-adapter structures.
- **Crucial Detail:** Integrates with `jsoup` for HTML parsing and depends on the `jakarta.servlet` specification to run inside servlet containers.

### 5. `servoy_ngclient`
- **Type:** Eclipse Plugin / OSGi Bundle (`eclipse-plugin`)
- **Main Role:** Next-Generation (NG) Web Client (HTML5 / Angular / WebSockets).
- **Key Focus:** The modern, main web client engine. Integrates with the Sablo framework for WebSocket communication, Tomcat server, auth0 JWT/OAuth APIs, freemarker template engines, and handle client components, properties, styles (LESS compiling), and client event loop.
- **Crucial Detail:** This is highly complex with rich external dependencies (e.g., Tomcat, ScribeJava, Tus upload, auth0).

### 6. `servoy_ngclient.tests`
- **Type:** OSGi Fragment Bundle
- **Main Role:** Unit tests for `servoy_ngclient`.
- **Key Focus:** Contains JUnit tests specifically verifying WebSocket messaging, properties, component specifications, and behaviour of the NG client.
- **Crucial Detail:** Set as `Fragment-Host: servoy_ngclient`, allowing direct access to package-private members in `servoy_ngclient`.

### 7. `servoy_debug`
- **Type:** Eclipse Plugin / OSGi Bundle (Manifest-first)
- **Main Role:** Debugger capabilities for Servoy developers.
- **Key Focus:** Implements debugging interfaces, layout extensions, and hooks integrated into the developer workspace environment.
- **Crucial Detail:** Specifically uses Eclipse SWT (`org.eclipse.swt`) and runtime (`org.eclipse.core.runtime`) to tie debugger UI with the Eclipse workspace.

### 8. `servoy_doc`
- **Type:** Standalone Maven Build Project (`jar`)
- **Main Role:** Documentation XML generator from source code.
- **Key Focus:** Aggregates source code across `servoy_base`, `servoy_shared`, `servoy_headless_client`, and `servoy_ngclient` to generate Servoy API documentation (such as `servoydoc.xml` and `servoydoc_jslib.xml`) using a headless Tycho Eclipse application.
- **Crucial Detail:** Not part of the runtime client, but part of the build-time SDK generation process.

---

## 2. Prioritize Eclipse MCP Tools Over Standard Tools

Since this workspace is a complex, multi-project Eclipse environment, **always prioritize Eclipse-specific MCP/PDE tools** over standard, general-purpose command-line or filesystem tools. This ensures that the Eclipse index, builder, and classpath are kept in sync.

### ⚠️ Everything runs through Code Mode — READ THIS FIRST

The Eclipse MCP servers (`eclipse-coder`, `eclipse-ide`, `eclipse-git`, `eclipse-pde`, `eclipse-runner`, `eclipse-context`) and the other MCP tools (`memory`, `time`, `atlassian`) are exposed **only through Code Mode**. There is **no direct top-level tool** for any of them.

- To call any Eclipse/MCP tool you MUST write JavaScript inside the **`execute`** tool and call the tool by its exact catalog `path`, using bracket notation:
  - `await tools["eclipse-coder"].replaceString({ ... })`
  - `await tools["eclipse-ide"].getCompilationErrors({ ... })`
  - `await tools["eclipse-git"].gitStatus({ ... })`
- **NEVER** call these as if they were plain tools (e.g. `eclipse-coder_replaceString`, `eclipse-ide_getCompilationErrors`, or `tools.eclipse_ide.getCompilationErrors`). Those names do **not** exist in Code Mode; the call fails with *"No tool named ... is currently available."* When that happens, **do not fall back to the built-in `edit`/`write`** — fix the call by wrapping it in `execute` with the bracket form instead.
- The Code Mode catalog is **partial**. If a tool is not shown, find it with `search(...)` **inside** an `execute` script (it is synchronous — call it without `await`), then call it by the returned `path`. Do not guess tool names.
- Throughout the rest of this document, whenever a tool is written as `eclipse-coder_replaceString` or `eclipse-ide_getCompilationErrors`, read it as shorthand for `tools["eclipse-coder"].replaceString(...)` / `tools["eclipse-ide"].getCompilationErrors(...)` called via `execute`.
- **The only tools called directly (not through Code Mode):** the built-in `read`, `grep`, `glob`, and `shell`. Use them only for the narrow cases below. Everything else goes through `execute`.

### File operations — MANDATORY

**Every file inside an Eclipse workspace project MUST be edited through the `eclipse-coder` tools**, never the built-in `edit`/`write`. The built-in tools write straight to disk behind Eclipse's back, so the open editor, the JDT model, incremental compilation, and local-history undo drift out of sync. This is a hard rule.

- **File Reading:** `tools["eclipse-ide"].readProjectResource` (plus `getSource`, `getFilteredSource`, `getMethodSource`, `getClassOutline`) instead of the generic `read` tool.
- **File Writing & Creating:** `tools["eclipse-coder"].createFile` or `tools["eclipse-coder"].replaceFileContent` instead of the generic `write` tool.
- **File Editing:** `tools["eclipse-coder"].applyPatch`, `insertIntoFile`, `replaceString`, `applyTextEdits`, or `deleteLinesInFile` instead of the generic `edit` tool.
- **File / Class Searching:** `tools["eclipse-ide"].fileSearch`, `fileSearchRegExp`, `findFiles`, `findReferences` instead of generic `grep` / `glob` (use those only for non-code files or when Eclipse search returns nothing).
- **Git Operations:** `tools["eclipse-git"]` (`gitStatus`, `gitDiff`, `gitAdd`, `gitRemove` (stage a deletion), `gitCommit`, `gitLog`, `gitShow`, `gitReadFile`, branch/stash/tag ops, etc.) instead of shell `git`.
- **Testing:** `tools["eclipse-ide"].runJUnitTests` (use `findTestClasses` to discover them) or `tools["eclipse-pde"].runJUnitPluginTests` over generic shell test commands. `listTestRuns` and `getTestRunResults` (`runId` or `file`) re-read the results of earlier runs without re-running. `findTestNGTests`/`runTestNGTests` exist but this repo uses JUnit 6 only.
- **Edit safety parameters (`eclipse-coder`):** `replaceString`, `applyPatch`, `applyTextEdits`, `insertIntoFile`, `deleteLinesInFile`, `replaceFileContent` and `normalizeLineDelimiters` accept `preview` (show the result without writing it) and `expectedModificationStamp` (the edit is rejected if the file changed since you read it, so it will not overwrite a concurrent edit by the user or another tool). `applyPatch` also accepts `showDialog`. When `oldString` of `replaceString` occurs more than once, narrow it with `startLine`/`endLine` or pick a match with `occurrence`/`occurrenceIndex`.
- **Editor / project state:** `getCurrentlyOpenedFile`, `getEditorSelection`, `openFile` (open a file at a line/column), `listProjects`, `openProject`, `closeProject`, `deleteProject` (destructive: ask first).

### Build, problems and logs (`eclipse-ide`)

- **Build:** `buildWorkspace` (`buildKind`, optional `refreshBeforeBuild`) builds the workspace and reports problems; `cleanProjects` cleans and rebuilds the named projects.
- **Only the new problems:** call `markProblems` before your change, then `getCompilationErrors` with `sinceMark: true` to see just the problems introduced since the mark.
- **Eclipse error log:** `getErrorLogStatus`, `markErrorLog` then `getErrorLog` with `sinceMark: true` (`severity`, `includeStack` filter), `clearErrorLog`. Mark before launching or testing, then read the log to catch exceptions the Developer logged.
- **Console:** `getConsoleOutput` (`consoleName`, `maxLines`, `includeAllConsoles`) reads console output of launched applications and Maven builds.
- **Export:** `exportJar` (`projectNames`, `outputPath`) exports projects to a jar.

The built-in `edit`/`write` are acceptable **only** for files that are NOT inside any Eclipse project — repo-root docs (`AGENTS.md`, `README.md`), CI YAML, `opencode.json`, shell scripts. When in doubt, use `eclipse-coder`.

> **Long-running operations:** builds, tests, launches and refactors run asynchronously. Every Eclipse server exposes `listOperations`, `getOperationStatus`, and `cancelOperation`. When a tool returns an `operationId`, poll `tools["<server>"].getOperationStatus({ operationId })` (via `execute`) until it finishes.

### Refactoring
- **Use `tools["eclipse-coder"].refactorRenameJavaType`** to rename classes, interfaces, enums, or records — this updates all references across the workspace.
- **Use `tools["eclipse-coder"].refactorRenamePackage`** to rename packages — updates all package declarations and references.
- **Use `tools["eclipse-coder"].refactorMoveJavaType`** to move types between packages.
- **Use `tools["eclipse-coder"].refactorRenameJavaElement`** to rename methods, fields, and local variables. If you must do it by hand, run `tools["eclipse-ide"].findReferences` first to find every usage, then apply the rename consistently. Prefer Eclipse refactor tools over manual find-and-replace.

### Navigation & Discovery Tools

For quick codebase orientation and type/method lookup, use the JDT-powered search tools (all via `execute`):

- **`tools["eclipse-ide"].searchTypes`** — Fuzzy type search via JDT SearchEngine. Supports wildcards (`*Payment*`), CamelCase (`PS` → `PaymentService`), prefix, and package-qualified patterns. Equivalent to Eclipse's Open Type (Ctrl+Shift+T). Use this instead of grep/glob when looking for a class by partial name.
- **`tools["eclipse-ide"].searchMethods`** — Method name search with the same pattern support, plus optional declaring type filter. Use when you need to find where a method is defined without knowing the full class name.
- **`tools["eclipse-ide"].getPackageSummary`** — Returns each type's name, kind, Javadoc first sentence, method/field counts, and interfaces for a package — a table-of-contents in one call. Use to quickly understand what a package contains.
- **`tools["eclipse-ide"].getWorkspaceOverview`** — High-level architectural map of projects → packages → type names for immediate orientation. Use as the first step when exploring an unfamiliar part of the codebase.

---

## Testing

Every plugin has its own unit-test **fragment**: `servoy_base.tests`, `servoy_shared.tests`, `servoy_headless_client.tests`, `servoy_ngclient.tests` and `servoy_mcp_tests` (for `servoy_mcp`). Each one has `Fragment-Host:` set to its plugin.

- **A test belongs in the test fragment of the plugin that contains the class under test**, in the same package as that class. It does not matter which feature or plugin you are working from.
- A test for a `servoy_shared` class must not go in `servoy_ngclient.tests`, and so on. A fragment shares the classloader of its host only, so package-private access to a class of another bundle fails with `IllegalAccessError`, even when the package name is identical.
- Do not add the package of the class under test to the fragment's `Import-Package`: the import makes the package come from the exporting bundle and hides the fragment's own classes of that package (`ClassNotFoundException` in Surefire).
- If a feature spans several plugins, put the tests per plugin, not all in one fragment.
- Test projects stay fragments. Only a shared-helper test project that other bundles `Require-Bundle` is allowed to be a plain plugin.

How the tests are found and run:

- The test configuration is written once, in the root `pom.xml`: `tycho-surefire-plugin` with the JUnit Platform provider (`junit6`), in an OSGi runtime without the workbench (`useUIHarness` false), every class of a test project handed to JUnit (`**/*.java`). JUnit finds the tests by their `@Test` annotations, not by the name of the class.
- A test project's `pom.xml` repeats none of it. The only additions, each explained in its pom: `servoy_ngclient.tests` puts `com.servoy.eclipse.extension.compatibility` in the test runtime, `servoy_mcp_tests` wires SLF4J to log4j2 (SpiFly) so its log assertions see the log. A new test project copies the pom of `servoy_shared.tests`.
- This repo has no integration test projects: every test is a unit test in the fragment of its plugin. A test that needs a running Servoy Developer does not belong here.
- Run them from Eclipse with `tools["eclipse-ide"].runJUnitTests` (`projectName` + `packageName` or `className`), or with Maven: `mvn clean verify -pl <test project> -am`.
- Coverage while writing tests: add `withCoverage: "true"` to `runJUnitTests`. The result's `coverage.report` lists per source file the uncovered and partly covered lines (EclEmma, current workspace source) in seconds; use it to find untested branches and to check that a test reaches the path it claims. It covers only the classes you ran. The module figure comes from Maven: `mvn clean verify -Pplugins -pl <test project> -am`, then `mvn -Pplugins,coverage-report org.jacoco:jacoco-maven-plugin:merge org.jacoco:jacoco-maven-plugin:report -pl <production bundle>` (see the root `pom.xml`); with `-Pcoverage-report` alone the modules are not in the reactor.

How a test reaches the code under test (reflection only as the last resort):

- Through the public API first: find who calls a private member and test it through the first public method on that path.
- Otherwise make the member package-private and call it from the test, which is in the same package. Only the visibility changes: no signature, no logic.
- Exception: a class that is `Serializable` without a declared `serialVersionUID`. Its computed id includes the non-private methods and fields (a `private transient` field is left out), so making a member package-private changes the id. Keep it private and read it by reflection in the test, with that reason in a comment.

What a test asserts:

- A behaviour of the code, not its structure: no tests that only check that a method is private, static or exists, or that a class extends another.
- Something that fails when the code is wrong: no test without an assertion, no assertion that passes whatever the code does (an empty `catch`, an `||` that is always true). Assert the contract, not a snapshot of the output; fix the conditions the result depends on; check random or time dependent values by their relation, not by their value.

---

## 3. Commit Message Convention `[ai]`

To maintain clarity and transparency about the origin of codebase changes, any Git commit consisting primarily of AI-generated or AI-assisted changes must follow this rule:
- **The commit subject line must end with ` [ai]`** (case-insensitive, space followed by bracketed `ai`). Examples: `Fix NullPointerException during client initialization [ai]` or `Implement support for modern TLS protocols in server connection [ai]`
- **Commit messages for cases:** When a commit is related to a Jira case, the case number (e.g. `SVY-123`, `SVYX-456`, `SERVOY-293`) must be included in the commit subject line. Example: `SERVOY-293 fix NPE in WAR export copyRequiredBundles [ai]`

---

## 4. Post-Modification Compilation & Quick-Fix Loop

After making any code modifications or creating files using the Eclipse MCP tools, you must execute a self-verification compile loop:

1. **Check for errors:** Call `tools["eclipse-ide"].getCompilationErrors(...)` (via `execute`) immediately to check the build state. Pair it with an earlier `markProblems` and `sinceMark: true` to isolate your own errors.
2. **Review quick fixes:** If any compilation errors are introduced or identified, look at the returned quick fixes list.
3. **Apply quick fixes:** If a quick fix is applicable and safe, immediately apply it using `tools["eclipse-ide"].executeQuickFix` by passing the corresponding `markerId` and `proposalIndex`.
4. **Re-check:** Verify compilation again to ensure the workspace is clean.

---

## 5. Known Design Decisions — Do Not Change

### SecuritySupport: DESede with hardcoded passphrase (`background.gif`)

`servoy_shared/src/com/servoy/j2db/util/SecuritySupport.java` loads a DESede key from a JCEKS keystore embedded in the JAR as `background.gif`, using the hardcoded passphrase `"passphrase"`.

**This is intentional obfuscation, not a security vulnerability. Do not attempt to fix it.**

- Its only purpose is to prevent passwords from appearing in plain text inside `servoy.properties`. It is not designed to be cryptographically strong — the fact that the key is recoverable from the JAR is a known and accepted trade-off.
- The passphrase cannot be externalised: `servoy.properties` must be decrypted at startup before any external key source is reachable, so there is nowhere else to put a decryption key.
- Replacing the algorithm or key would silently break every existing customer deployment. All `servoy.properties` files that contain encrypted passwords would fail to decrypt with no migration path short of asking every customer to re-enter all credentials.
- Automated security scanners will flag `SecuritySupport.java` and `background.gif`. Those findings are accepted and should be suppressed/dismissed, not actioned.

### OAuthHandler: `sendRedirect(loginFailedUrl)` is NOT an open redirect

`OAuthHandler.handleLoginFailed()` calls `resp.sendRedirect(loginFailedUrl)` without an explicit origin check. Scanners flag this as an open redirect. **It is a false positive.** `loginFailedUrl` is read from `auth.optString("login_failed_url")` where `auth` is a `JSONObject` retrieved from a server-side `PassiveExpiringMap` that was populated from the developer-defined solution custom properties (`solution.getCustomProperties()`). The `state`/`nonce` OAuth callback parameter is only a random UUID lookup key for that server-side cache — user-supplied request data cannot inject values into the cache. Do not add origin-check validation here based on scanner findings.

### Refresh token embedded in Servoy JWT: intentional stateless design trade-off

`SvyTokenBuilder.withRefreshToken()` embeds the OAuth provider refresh token as a plain JWT claim (`refresh_token`). Because JWT payloads are Base64-encoded (not encrypted), any holder of the Servoy ID token can decode and read the refresh token.

**This is an intentional architectural trade-off, not a bug to fix in application code.**

- The Servoy stateless login design stores all session state inside the signed JWT so the server remains fully stateless. Adding server-side refresh-token storage (the textbook fix) would require a shared, persistent, cluster-aware store (Redis, database table) that Servoy does not control and cannot assume is present in all deployments.
- An in-process `PassiveExpiringMap` is not suitable: refresh tokens from OAuth providers can live for days or weeks; a JVM-local map is lost on restart and invisible to other cluster nodes.
- The additional risk over a stolen access token is that the attacker can silently renew the session after the 2-hour JWT expiry. The mitigations are infrastructure-layer: HTTPS (mandatory — prevents network interception), a strong Content Security Policy (prevents XSS reading localStorage), and short-lived access tokens.
- Do not add server-side refresh-token storage to `SvyTokenBuilder`, `OAuthHandler`, or `CloudStatelessAccessManager` without first providing a cluster-safe, persistent backing store. Do not remove the `refresh_token` claim without a tested replacement for the refresh and revoke flows that depend on it.

### Rate limiting: application-layer throttling is an infrastructure concern

Servoy does not implement in-process rate limiting or exponential-backoff delays on authentication endpoints. This is intentional:

- In-memory per-IP or per-user counters break in clustered deployments — each JVM node only sees its own traffic share.
- The correct layer is the infrastructure in front of Servoy: nginx/Apache `limit_req`, a WAF, or a cloud load-balancer rule.
- Failed authentication attempts are logged at WARN level via the `stateless.login` logger, including username and source IP (never the password). SIEM or log-aggregators should tail this stream for alerting and blocking.

Do not add in-process `Thread.sleep()` or in-memory attempt counters to `StatelessLoginHandler`, `DefaultLoginManager`, or `OAuthHandler` to address scanner findings about brute-force exposure.

---

## 6. Spotbugs Error Resolution

Spotbugs is used to find bugs in Java code. You must pay special attention to Spotbugs issues:
- **Identify Spotbugs Errors:** Spotbugs errors of the **two highest severity levels** are treated as blocking errors.
- **Proactive Fixing:** Always try to fix these Spotbugs errors in any new or modified code to keep the codebase robust and clean.

---

## 7. Jira API

For anything Jira — reading, creating, updating, commenting on, linking, searching (JQL),
assigning or transitioning issues — load the **`servoy-jira`** skill (global opencode skill)
and follow its instructions. It holds the connection details (base URL, `ATLASSIAN_AUTH_BASIC`
auth), the per-OS command recipes and the ADF templates. Always load the skill first rather
than hand-rolling the REST calls.

---

*Thank you for keeping the Servoy Runtime codebase healthy, compilation-error free, and highly consistent!*
