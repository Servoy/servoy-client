# Project Context — Servoy Runtime (servoy-client)

This project is the **Servoy Runtime** — the core engine code including persistence,
shared runtime logic, NG web client, headless client, and debugger support.
It is built as a multi-project Eclipse workspace consisting of 7 OSGi plugin bundles.

## SDD variant

This repo uses the **sdd-java-eclipse-next** shared skill (Java / Eclipse-OSGi pipeline, current Java test rules).

## Technology stack

| Aspect | Value |
|--------|-------|
| Java version | 21 |
| Build system | Maven with Eclipse Tycho 5.0.3 (eclipse-plugin packaging) |
| Version | 2027.3.0-SNAPSHOT (master line) |
| Module system | OSGi (each project is a bundle with MANIFEST.MF) |
| UI framework | Sablo/WebSocket (NG client) |
| Web framework | Angular (NG client frontend), Tomcat (embedded server) |

## Project structure

| Module | Purpose |
|--------|---------|
| `servoy_base` | Base persistence, querying, and Solution Model APIs |
| `servoy_shared` | Shared runtime logic, database connectivity, Rhino scripting engine |
| `servoy_headless_client` | Headless/server-side execution, servlet integration |
| `servoy_ngclient` | NG Web Client (HTML5/Angular/WebSockets via Sablo) |
| `servoy_base.tests` | Unit tests for servoy_base (`Fragment-Host: servoy_base`) |
| `servoy_shared.tests` | Unit tests for servoy_shared (`Fragment-Host: servoy_shared`) |
| `servoy_headless_client.tests` | Unit tests for servoy_headless_client (`Fragment-Host: servoy_headless_client`) |
| `servoy_ngclient.tests` | Unit tests for servoy_ngclient (`Fragment-Host: servoy_ngclient`) |
| `servoy_mcp_tests` | Tests for servoy_mcp (`Fragment-Host: servoy_mcp`) |
| `servoy_debug` | Debugger capabilities for Servoy Developer |
| `servoy_doc` | Documentation XML generator (standalone Maven build) |

## Key architectural layers

- `servoy_base` → lowest layer, no UI, no platform-specific code
- `servoy_shared` → re-exports `servoy_base`, central engine for all clients
- `servoy_headless_client` / `servoy_ngclient` → client implementations built on `servoy_shared`
- `servoy_debug` → developer tooling, depends on Eclipse SWT

## Eclipse plugin development essentials

When writing code for this project, you are writing **OSGi bundles**:

### Dependencies
- Declare in `META-INF/MANIFEST.MF` under `Require-Bundle` or `Import-Package`
- Use `eclipse-pde_getActiveTarget` to check what target is currently active
- If a dependency is already in the target platform, just add it to MANIFEST.MF

### Packages & visibility
- Export public API packages in MANIFEST.MF `Export-Package`
- Keep internal packages unexported
- Never reference another plugin's internal packages

## Code conventions

- Follow existing patterns in neighboring files — consistency over personal preference
- Use try-with-resources for all `Closeable` resources
- Use `volatile` or proper synchronization for shared mutable state
- Log via `Debug` class or SLF4J (check what the module uses)
- No `System.out.println` — use proper logging
- Prefer existing utility classes (check `com.servoy.j2db.util`)
- Servoy has its own `com.servoy.j2db.util.UUID` — do NOT use `java.util.UUID` where the codebase expects the Servoy type

## Testing

- **Which test project (mandatory):** a test always goes in the `.tests` fragment of the plugin
  that **contains the class under test**, in the same package as that class. The fragment host
  decides, not the plugin you happen to be working in:
  `servoy_base` class -> `servoy_base.tests`, `servoy_shared` class -> `servoy_shared.tests`,
  `servoy_headless_client` class -> `servoy_headless_client.tests`, `servoy_ngclient` class ->
  `servoy_ngclient.tests`, `servoy_mcp` class -> `servoy_mcp_tests`. Never put a test for a
  `servoy_shared` class in `servoy_ngclient.tests` just because the feature touches the NG client:
  a fragment shares the classloader of its host only, so a package-private member of another
  bundle fails there with `IllegalAccessError` (or the test class is not found at all when the
  package is also in the fragment's `Import-Package`). If a feature spans several plugins, split
  the tests per plugin. Test projects must stay fragments (`Fragment-Host:` the plugin under test).
- **Unit tests only.** This repo has no `<plugin>.integration.tests` projects and no integration
  support project: every test is a unit test in the fragment of its plugin (mock what the test does
  not exercise, e.g. `IApplication`, `IDataServer`). Do not create an integration project here; a
  test that needs a running Servoy Developer does not belong in this repo — stop and ask.
- A test class is found by its `@Test` / `@ParameterizedTest` annotations, not by its name. Run with
  `eclipse-ide_runJUnitTests` (`projectName` + `packageName`/`className`), or Maven:
  `mvn clean verify -pl <test project> -am`. The tests run in every build.
- Maven wiring: the test configuration is written once in the root `pom.xml`, `<build><plugins>`:
  `tycho-surefire-plugin` with `providerHint` `junit6`, `useUIHarness` false (an OSGi runtime
  without the workbench) and `includes` `**/*.java`. The test projects are `eclipse-test-plugin`
  fragments and run as bundles in that runtime, so there is no signed-jar problem and no
  `test.host` / `target/classes` replacement. A new test project copies `servoy_shared.tests/pom.xml`
  (no `<build>` section). Two existing poms add one thing each, on purpose — they are not
  unconverted projects: `servoy_ngclient.tests` adds `com.servoy.eclipse.extension.compatibility`
  to the test runtime, `servoy_mcp_tests` wires SLF4J to log4j2 through SpiFly (its log-assertion
  tests need it). Copy neither as a template.
- Reflection only as the last resort: test through the public API (follow the private member's
  callers up to the first public method); otherwise make the member package-private (visibility
  only, no logic change) and call it from the test in the same package. Exception: a
  `Serializable` class without a declared `serialVersionUID` — its computed id includes the
  non-private methods and fields, so keep the member private and read it by reflection in the
  test, with that reason in a comment (example: `FindState.jsFunctionCache` in
  `dataprocessing/FoundSetJsFunctionIsolationTest`).
- Shared test helpers: `servoy_shared.tests` has `testutils.InMemRepository` (an in-memory
  repository for solutions) and `dataprocessing.InMemFoundSetFixture` (a real `FoundSetManager` on
  in-memory data with a mocked application); `servoy_ngclient.tests` has `property.TestRepository`,
  `property.AbstractSolutionTest` and `property.Log4JToConsoleTest`.
- `servoy_ngclient.tests` is a `Fragment-Host: servoy_ngclient` fragment: package-private access only to
  classes of `servoy_ngclient`, and only from exactly the same package (not to `servoy_shared` classes).
- See `AGENTS.md` `## Testing` for the catalogue of existing feature test classes.

## Creating persistence objects in tests

`Solution`, `Form`, `Relation`, `RelationItem`, `ScriptVariable`, `ValueList` have
package-private/protected constructors in `servoy_shared`. Never `new` them or reach them through
reflection: create them with the public factories, as the existing tests do
(`servoy_ngclient.tests`: `property/AbstractSolutionTest`, `auth/AuthenticatorManagerInstanceTest`;
`servoy_shared.tests`: `persistence/RelationUuidArrayKeyTypeTest`, `testutils/InMemRepository`).

```java
// Solution: TestRepository (servoy_ngclient.tests, package ...ngclient.property; its constructor is protected)
TestRepository tr = new TestRepository() { };
Solution solution = (Solution)tr.createRootObject(
    tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
solution.setChangeHandler(new ChangeHandler(tr));

// Children: the Solution's own factory methods
IValidateName validator = (name, skip, ctx, sqlRelated) -> { };
Form form = solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 400));
Relation relation = solution.createNewRelation(validator, "a_to_b", "mem:a", "mem:b", IQueryConstants.LEFT_OUTER_JOIN);
ScriptVariable var = solution.createNewScriptVariable(validator, "globals", "x", IColumnTypes.TEXT);
ValueList vl = solution.createNewValueList(validator, "myList");

// Any other child type: through the change handler
RelationItem item = (RelationItem)solution.getChangeHandler().createNewObject(relation, IRepository.RELATION_ITEMS);
```

`UUID` is `com.servoy.j2db.util.UUID`.

## Known design decisions (DO NOT CHANGE)

Read `AGENTS.md` section 5 for critical design decisions that must not be modified:
- SecuritySupport DESede with hardcoded passphrase (`background.gif`) — intentional obfuscation
- OAuthHandler `sendRedirect(loginFailedUrl)` — NOT an open redirect (false positive)
- Refresh token embedded in Servoy JWT — intentional stateless design trade-off
- Rate limiting is an infrastructure concern, not application-layer

## AGENTS.md

Always read `AGENTS.md` at the start of your work — it contains the full tool usage policy,
workflow requirements, post-edit checklist, and the `[ai]` commit-subject convention (with
the Jira case number) that you must follow.

## Gotchas

- **MANIFEST.MF formatting:** Strict 72-byte line-length limits. Use eclipse-coder tools to
  edit, or let `eclipse-coder_formatFile` handle it. A broken MANIFEST.MF = bundle won't load.
- **Plugin pom.xml is NOT for dependencies:** The `pom.xml` in a Tycho plugin project is only
  for build configuration. Runtime dependencies come from MANIFEST.MF + target platform.
- **Require-Bundle vs Import-Package:** Prefer `Require-Bundle` for Servoy internal bundles.
  Use `Import-Package` for third-party libraries.
- **build.properties matters:** New folders must be in `bin.includes` or they won't be in the JAR.
- **No JUnit in production MANIFEST:** Test dependencies belong only in test project bundles.
