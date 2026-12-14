# Triage Report — SVY-21960

**Subject:** Raise unit test coverage of servoy_debug and servoy_headless_client to 70%

**Verdict:** PROCEED

## Reported problem
This is a test-coverage task, not a defect. The Jenkins JaCoCo baseline in the ticket:
- servoy_debug: 0% lines and branches, 1,824 lines. About 1,280 more covered lines are needed for 70%.
- servoy_headless_client: 17.2% lines, 19.9% branches, 1,063 lines. About 560 more covered lines are needed for 70%.

The ticket proposes no code solution. It leaves one decision open: create a servoy_debug test project, or put its tests in an existing one.

I did not re-read the JaCoCo reports on Jenkins. The numbers above are the ticket's.

## Root-cause assessment
There is no bug. The gap comes from missing tests.

**servoy_headless_client**
- The `servoy_headless_client.tests` fragment already exists. `Fragment-Host: servoy_headless_client`, JUnit 6 and Mockito are imported, and it is in the root pom modules.
- It has only 3 test classes, under `src/test/java/com/servoy/j2db/server/headlessclient/`:
  - `HeadlessFormManagerReloadTest`
  - `SessionClientLockTest` (533 lines)
  - `util/HCUtilsTest`
- The module has 13 source files, about 3,650 lines in total. The large ones are:
  - `SessionClient` (1255 lines)
  - `AbstractApplication` (637)
  - `HeadlessFormUI` (443)
  - `DummyMainContainer` (282)
  - `HCUtils` (261)
  - `HeadlessFormManager` (241)
  - `HeadlessClientFactoryInternal` (196)
- The ticket's 1,063 line count is lower than the file line counts. That is expected, because JaCoCo counts executable lines, not comments, blank lines or imports.
- Most of the module is `SessionClient` and `AbstractApplication`. They are heavy classes that need a client environment, so reaching 70% means testing through those two.

**servoy_debug**
- There is no test project for it. The repo has no `servoy_debug.tests` directory, and the root pom lists no such module.
- servoy_debug itself is a manifest-first, polyglot bundle. It has `.polyglot.META-INF`, no `pom.xml`, and appears in the root pom only as `<module>servoy_debug</module>` (line 74).
- It has 23 source files, about 5,500 lines. The biggest ones are:
  - `ProfileDataServer` (816)
  - `DebugUtils` (784)
  - `DebugClientHandler` (614)
  - `RemoteDebugScriptEngine` (593)
  - `DebugHeadlessClient` (539)
  - `DebugNGClient` (417)
  - `ProfileData` (333)
  - `ServoyDebugger`, `SerializingRemoteInvocationHandler` and the `layout/*` wrappers
- `Require-Bundle` includes `org.eclipse.swt` and `org.eclipse.core.runtime`. Tests run with `useUIHarness=false`, so SWT-dependent classes will need care. Do not touch SWT widgets.
- Easier targets are:
  - `ProfileData`, `DataCallProfileData` and `ProfileDataServer`
  - `SerializingRemoteInvocationHandler`
  - `DebugUtils`
  - the `layout/*` wrappers
  - `ServoyDebugFrame` and `ServoyDebugger` (Rhino debugger)
- Harder targets are `DebugClientHandler`, `DebugHeadlessClient`, `DebugNGClient` and `RemoteDebugScriptEngine`. They depend on the Developer runtime, so they would need mocks.

## Ticket premise check
The ticket proposes no fix, so there is nothing to challenge, and the 70% goal is a team decision. Three points to settle:
- 70% of servoy_debug may be out of reach with pure unit tests, given the Developer-runtime coupling. The ticket's "about 1,280 more covered lines" is large for a module that is hard to unit test. I would aim for the pure-logic classes first and then check the number.
- AGENTS.md says "no integration test projects" and "a test that needs a running Servoy Developer does not belong here". Classes that need Developer must not be covered by tests that need a running Developer. That is a limit on how high the percentage can go.
- The "tests belong in the plugin's own fragment" rule decides the servoy_debug question. A new `servoy_debug.tests` fragment is the correct answer. Putting the tests in an existing fragment is not possible, because the fragment host would not match (`IllegalAccessError` on package-private access).

## Approaches considered
1. Create a `servoy_debug.tests` fragment (Fragment-Host servoy_debug), then write tests per class in both modules.
   - Pros: follows the AGENTS.md testing rules. It gives package-private access, and the test config comes from the root pom.
   - Cons: some setup is needed first. The classes that need the Developer runtime stay hard to cover.
   - Setup would cover:
     - copy `servoy_shared.tests/pom.xml` (packaging `eclipse-test-plugin`)
     - write a MANIFEST like the headless one (Fragment-Host, JUnit and Mockito imports)
     - add `build.properties`, `.project` and `.classpath`
     - add the module to the root pom
2. Put the servoy_debug tests into servoy_headless_client.tests or another existing fragment.
   - Pros: no new project.
   - Cons: breaks the rule that a fragment shares the classloader of its host only. Package-private access to servoy_debug classes fails, and the dependencies run the wrong way.
   - Rejected.
3. Only raise servoy_headless_client now and leave servoy_debug for later.
   - Pros: no setup, and the headless fragment already exists.
   - Cons: does not meet the ticket, and servoy_debug stays at 0%.
4. No code change needed.
   - Pros: none, since the coverage gap is real. The goal of 70% per production module is a team decision.
   - Cons: the goal is not met, and the umbrella case SVY-21961 stays open.

## Recommendation
Proceed with approach 1, in two steps that can be committed separately:
1. servoy_headless_client first. The fragment exists, so this is only writing tests.
   - Cover `HCUtils`, `HeadlessFormManager`, `HeadlessFormUI`, `HeadlessView`, `DummyMainContainer`, `DummyRuntimeWindowManager` and `HeadlessClientFactory(Internal)` first.
   - Then cover `SessionClient` and `AbstractApplication` through the public API, or with package-private visibility changes where needed. Avoid reflection.
   - Use the existing `SessionClientLockTest` as the model for mocking.
2. servoy_debug: create the `servoy_debug.tests` fragment and write tests for the pure-logic classes first.
   - Then measure on Jenkins. If 70% is not reachable without a running Developer, ask the team whether to lower the goal for this module. Do not write tests that need a running Developer.

Watch for these gotchas:
- MANIFEST.MF has a 72-byte line limit.
- Persistence objects (Solution, Form, Relation and so on) must come from the public factories, never from `new` or reflection.
- `servoy_shared.tests` has the helpers `testutils.InMemRepository` and `dataprocessing.InMemFoundSetFixture`, but they only help when they are visible from the new fragment. Check the dependency direction before using them.
- Do not add JUnit to the production MANIFEST.
- Do not change the known design decisions in AGENTS.md section 5.
- Commit subjects must end with ` [ai]` and include `SVY-21960`.

## Git history findings
- `git log -- servoy_debug` shows the latest commits as `4add60bffe SVY-21330 remove web client UI, ItemFactory and repository Style support [ai]` and `27ed317489 SVY-21330 remove obsolete smart client and debug J2DB client code [ai]`. These removed obsolete code, so the 1,824-line baseline is already after that cleanup.
- The recent test commits for the repo are the SVY-21819 series, which aligned the Java tests with the SDD test rules. Follow the conventions they set.
- No prior spec for SVY-21960 exists in `docs/`.
- No dependency or target-platform change is involved.
