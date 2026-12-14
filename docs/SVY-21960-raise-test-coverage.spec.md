# Spec: SVY-21960 — Raise unit test coverage of servoy_debug and servoy_headless_client to 70%

## 1. Goal
Raise JaCoCo line coverage of `servoy_headless_client` (now 17.2%) and `servoy_debug` (now 0%) towards 70% by adding unit tests only. `servoy_debug` has no test project yet, so a `servoy_debug.tests` fragment is created first. No production logic changes: only package-private visibility where unavoidable. If 70% is unreachable for `servoy_debug` without a running Developer, this is flagged, not worked around.

## 2. Background
This is a coverage task, not a defect. Baseline (from the ticket, not re-measured): `servoy_debug` 1,824 lines at 0%, about 1,280 more covered lines needed. `servoy_headless_client` 1,063 lines at 17.2% lines and 19.9% branches, about 560 more covered lines needed. See `docs/SVY-21960-triage.md`, which is authoritative.

### 2.1 servoy_headless_client
The `servoy_headless_client.tests` fragment exists (Fragment-Host, JUnit 6, Mockito, in the root pom). It has 3 test classes: `HeadlessFormManagerReloadTest`, `SessionClientLockTest` (model for mocking) and `util/HCUtilsTest`. The module has 13 source files, about 3,650 lines. `SessionClient` (1255) and `AbstractApplication` (637) dominate and need a client environment.

### 2.2 servoy_debug
Manifest-first polyglot bundle (`.polyglot.META-INF`, no `pom.xml`, source in `src/`). It has 23 source files, about 5,500 lines, in `com.servoy.j2db.debug`, `.extensions` and `.layout`. `Require-Bundle` includes `servoy_headless_client`, `servoy_shared`, `servoy_ngclient`, `sablo`, rhino, `org.eclipse.swt` and `org.eclipse.core.runtime`. Tests run with `useUIHarness=false`: do not touch SWT widgets.
- Pure-logic targets: `ProfileData`, `DataCallProfileData`, `ProfileDataServer`, `SerializingRemoteInvocationHandler`, `DebugUtils`, `layout/*` wrappers, `ServoyDebugFrame`, `ServoyDebugger`, `DeveloperPreferences`, `DebugAuthenticator`.
- Developer-coupled targets (mock only, never a running Developer): `DebugClientHandler`, `DebugHeadlessClient`, `DebugNGClient`, `DebugNGFormMananger`, `RemoteDebugScriptEngine`, `DeveloperServiceHandler`.

### 2.3 Git history
The latest `servoy_debug` commits (SVY-21330, `4add60bffe`, `27ed317489`) removed obsolete code, so the baseline is already after that cleanup. Test conventions follow the SVY-21819 series. No earlier spec exists for this case.

## 3. Design

### 3.1 Placement rules
Each test goes in the fragment of the plugin holding the class under test, in the same package. Tests assert behaviour (no assertion-less tests, no always-true assertions, no structure tests). Public API first; else package-private visibility only (no signature or logic change); reflection only as last resort (exception: Serializable class without `serialVersionUID`, with a comment). Persistence objects come from `TestRepository` plus `solution.createNew*`, never `new` or reflection. Fragments see only their host's classloader: `servoy_shared.tests` helpers (`InMemRepository`, `InMemFoundSetFixture`) are not visible from the new fragment, so use Mockito or build the objects through public factories.

### 3.2 Step 1: servoy_headless_client (separate commit)
Add tests in `servoy_headless_client.tests/src/test/java/com/servoy/j2db/server/headlessclient/` (and `util/`), in this order:
1. Simple classes: extend `HCUtils`, `HeadlessFormManager`, `HeadlessFormUI`, `HeadlessView`, `DummyMainContainer`, `DummyRuntimeWindowManager`, `HeadlessClientFactory` and `HeadlessClientFactoryInternal`.
2. `AbstractApplication` and `SessionClient` through the public API, mocking as in `SessionClientLockTest`.
Run the tests, then measure.

### 3.3 Step 2: servoy_debug (separate commit)
Create fragment `servoy_debug.tests`, a copy of the `servoy_headless_client.tests` and `servoy_shared.tests` layout:
- `pom.xml`: copy of `servoy_shared.tests/pom.xml` with `artifactId` `servoy_debug.tests`, packaging `eclipse-test-plugin`, no `<build>` section.
- `META-INF/MANIFEST.MF`: copy of the headless tests manifest with `Bundle-SymbolicName: servoy_debug.tests`, `Bundle-Name: Unit tests for servoy_debug bundle`, `Fragment-Host: servoy_debug`, `Automatic-Module-Name: servoy_debug.tests`. Keep the JUnit and Mockito imports. Lines stay within 72 bytes. Do not import packages of the class under test. Add other `Require-Bundle` or `Import-Package` entries only when a test needs them.
- `build.properties`: `source.. = src/test/java`, `output.. = bin/`, `bin.includes = META-INF/, .`, `src.includes = src`.
- `.project`, `.classpath`, `.gitignore`, `.settings`: copied from `servoy_headless_client.tests`.
- Root `pom.xml`: add `<module>servoy_debug.tests</module>` after `servoy_debug`, next to the other test modules.
Tests go in `src/test/java/com/servoy/j2db/debug/...` and `.../layout/`. Cover pure-logic classes first, then mock-based tests for Developer-coupled classes only if they run without a Developer.

### 3.4 Measurement
After each step, run the fragment (`runJUnitTests`, or `mvn clean verify -pl <project> -am`) and read the JaCoCo report from build.servoy.com via the `jenkins` skill. If 70% for `servoy_debug` is not reachable without a running Developer, stop and report the achieved number and the blocking classes. Do not lower the goal unilaterally.

## 4. Implementation plan
1. Step 1: write the headless tests listed in 3.2. Fix compile errors (`getCompilationErrors`) and run the fragment until green. Commit: `SVY-21960 add unit tests for servoy_headless_client [ai]`.
2. Step 2a: create the `servoy_debug.tests` project and root pom module (3.3). Check that the fragment resolves and a first test runs.
3. Step 2b: write tests for the pure-logic `servoy_debug` classes, starting with `ProfileData`, `DataCallProfileData`, `ProfileDataServer`, `SerializingRemoteInvocationHandler`, `DebugUtils`, `layout/*`, `ServoyDebugFrame` and `ServoyDebugger`. Make members package-private only where no public path exists.
4. Run the tests and Spotbugs-sensitive checks (no top-2 severity findings in new or changed code). Commit: `SVY-21960 add servoy_debug.tests fragment and unit tests [ai]`.
5. Measure coverage and report the numbers per module.

## 5. Acceptance criteria
- [ ] `servoy_headless_client` line coverage is at least 70%, or the gap is reported with the blocking classes.
- [ ] `servoy_debug.tests` exists as a fragment (Fragment-Host `servoy_debug`), is a root pom module, and builds with Tycho.
- [ ] `servoy_debug` line coverage is at least 70%, or the gap is reported with the blocking classes and the decision handed to the team.
- [ ] All new tests pass and assert behaviour; none needs a running Developer or SWT widgets.
- [ ] Production changes are limited to package-private visibility.
- [ ] No JUnit in production MANIFESTs; MANIFEST lines are at most 72 bytes.
- [ ] The two steps are separate commits, with subjects containing `SVY-21960` and ending in ` [ai]`.

## 6. Out of scope
- Coverage of other modules (the umbrella is SVY-21961).
- Integration tests or tests needing a running Servoy Developer.
- Production logic changes and refactors.
- Changing the AGENTS.md section 5 design decisions.

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Is 70% line coverage reachable for servoy_debug with unit tests only? If not, does the team lower the goal for this module? | Team | open |
| Baseline numbers come from the ticket and were not re-read from Jenkins. | Implementer | open |
