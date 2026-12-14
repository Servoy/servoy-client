# Spec: SVY-21959 — Raise unit test coverage of servoy_ngclient to 70%

## 1. Goal
Raise the JaCoCo line coverage of `servoy_ngclient` from the ticket baseline of 38.4% lines / 28.1% branches (8,448 of 21,981 lines) towards 70% lines, using unit tests only, in `servoy_ngclient.tests`. The full gap (about 6,900 lines) does not fit in one pipeline run. This spec bounds one run: Phase 0 (measurement) and Phase 1 (pure-logic packages). Later phases are follow-up work, gated by measured numbers.

## 2. Background
### 2.1 Facts from the triage (docs/SVY-21959-triage.md, authoritative)
- No bug; the gap is missing tests. All numbers are from the ticket and have not been re-measured.
- `servoy_ngclient/src` is about 57k non-blank lines in 262 files. Largest: `server/ngclient` (~18.5k; `NGClient`, `DataAdapterList`, `FormElementHelper`, `WebFormUI`, `FormElement`), `property/types` (~15.4k), `property` (~8.7k), `component` (~4.1k), `auth` (~3.6k), `template` (~2.8k), `scripting` (~1.8k), `utils` (~0.8k), `less`, `eventthread`, `endpoint` (each < 0.5k).
- `servoy_ngclient.tests` has 69 Java files, mostly in `property`, `property/types`, `auth` (likely already well covered) and `less`.
- Likely least covered (inferred, not measured): `template`, `scripting`, `utils`, `eventthread`, `endpoint`, servlet/session classes, `NGClient`.
- Coverage comes from the root `pom.xml` `coverage-report` profile (JaCoCo 0.8.12), which merges all `*.tests/target/jacoco.exec` into `target/site/jacoco/jacoco.xml`. The ticket figure may include coverage from other fragments; do not rely on it.

### 2.2 Constraints (AGENTS.md, project context)
- Tests only in `servoy_ngclient.tests`, same package as the class under test (package-private access only from the same package). Fragments stay fragments.
- Unit tests only. Mock what is not exercised (`IApplication`, `IDataServer`, servlet request/response). Nothing that needs a running Servoy Developer.
- Behaviour assertions only: no assertion-free tests, no tests of structure (private/static/exists), no always-true assertions. Fix time/random dependencies.
- Reach code through the public API; otherwise widen visibility to package-private (visibility only, no logic change; not for `Serializable` classes without `serialVersionUID`, see AGENTS.md). Reflection is the last resort.
- Persistence objects via `TestRepository.createRootObject` and public factories, never `new`/reflection. Existing helpers: `property.TestRepository`, `property.AbstractSolutionTest`, `property.Log4JToConsoleTest`, `TestNGClient`, `TestApplicationServer`.
- Do not add the package of the class under test to `Import-Package`. MANIFEST.MF lines max 72 bytes. Test deps only in test bundles.
- Do not touch AGENTS.md section 5 design decisions (SecuritySupport, OAuthHandler, refresh token in JWT, rate limiting).
- Commit subjects end with ` [ai]` and contain `SVY-21959`.

## 3. Design

### 3.1 Phasing
| Phase | Content | In this run |
|-------|---------|-------------|
| 0 | Measure: class-level JaCoCo report from Jenkins, rank packages by uncovered lines, propose exclusions | Yes |
| 1 | Pure-logic packages: `utils`, `eventthread`, `endpoint`, `template`, `scripting`, `less` | Yes |
| 2 | `property` and `property/types` (large Sablo values, using existing helpers) | Follow-up |
| 3 | `NGClient`, `WebFormUI`, `DataAdapterList`, `FormElement*`, servlet classes (mocks, package-private visibility where needed) | Follow-up |

Phase 1 stays bounded: write tests for the classes of those packages in order of uncovered lines (from Phase 0), until the packages reach the best coverage achievable by unit tests, or a cap of about 25 new test classes is reached. Whatever remains goes to the follow-up list in Section 3.3.

### 3.2 Phase 0: measurement
- Use the `jenkins` skill (jenkins MCP tools, Code Mode via `execute`; never `webfetch` for build.servoy.com; credential is in `JENKINS_MCP`).
- Find the job that builds/tests `servoy_ngclient` on the master branch, take the latest successful build, and read the archived `jacoco.xml`.
- From it, produce a table per package and per class: covered/missed lines and branches. Save it as `docs/SVY-21959-coverage-baseline.md`.
- Verify the ticket baseline (38.4% / 28.1%). If different, record the real value.
- Flag classes that need a running Developer or cannot be unit tested. Only list them; do not change the JaCoCo configuration. The target covers the `servoy_ngclient` classes only (no exclusions).

### 3.3 Phase 1: tests
- For each class in the Phase 1 packages, add a test class `<ClassName>Test` (or extend an existing test of that class) in `servoy_ngclient.tests/src/<same package>`, using JUnit (`@Test`/`@ParameterizedTest`) as existing tests do. Check existing tests first to avoid duplicates.
- Prefer pure logic: input to output, edge cases, error paths (null/empty/invalid input, exceptions with specific types), both branches of conditions.
- Where a class needs an environment, use `TestNGClient`/`AbstractSolutionTest`/`TestRepository`; mock the rest.
- Production bugs found by the tests: never hide them in a test. A simple bug is fixed right away in its own separate commit (with a test that proves it). A major bug is not fixed here: describe it in `docs/SVY-21959-followups.md` so it can get its own Jira case.
- Create `docs/SVY-21959-followups.md` listing uncovered classes by uncovered lines for Phases 2 and 3, with a note on which are expected to be hard (Developer-coupled).

### 3.4 Coverage verification
- Local: run the new tests with `eclipse-ide runJUnitTests` (`projectName=servoy_ngclient.tests`, per package or class). All must pass.
- Optional local coverage: `mvn clean verify -pl servoy_ngclient.tests -am -Pcoverage-report`, read `target/site/jacoco/jacoco.xml` and compare the Phase 1 packages with the Phase 0 table. If Maven cannot run locally, state that in the result and rely on Jenkins.
- Authoritative: the Jenkins JaCoCo number after the commit is merged and built. It is not available inside this run, so the run is judged on per-package local numbers, if available, and on test pass/fail.

## 4. Implementation plan
1. Phase 0: fetch the Jenkins `jacoco.xml` for `servoy_ngclient`, write `docs/SVY-21959-coverage-baseline.md` (package and class ranking, baseline check, candidate exclusions).
2. List existing tests in `servoy_ngclient.tests` per Phase 1 package to find gaps.
3. Write tests per package in this order: `utils`, `eventthread`, `endpoint`, `scripting`, `template`, `less` (adjust the order to the Phase 0 ranking, largest uncovered first).
4. Where needed, widen member visibility to package-private (visibility only); list each such change in the commit message.
5. Run all new tests, then the whole `servoy_ngclient.tests` project to check for regressions. Run `getCompilationErrors` and fix errors.
6. Optionally measure coverage locally (Section 3.4).
7. Write `docs/SVY-21959-followups.md`.
8. Commit per package, subject like `SVY-21959 add unit tests for ngclient utils package [ai]`.

## 5. Acceptance criteria
- [ ] `docs/SVY-21959-coverage-baseline.md` exists with measured per-package and per-class numbers from Jenkins, and the baseline check.
- [ ] New tests exist only in `servoy_ngclient.tests`, in the same package as the class tested.
- [ ] Every new test asserts behaviour; none is assertion-free, structure-only or always true.
- [ ] No reflection unless justified in a comment; any visibility change is package-private only with no logic change.
- [ ] All new tests and the existing `servoy_ngclient.tests` pass; no compilation errors.
- [ ] No change to production logic except simple bug fixes in their own separate commits; no change to AGENTS.md section 5 areas, to the JaCoCo configuration or to MANIFEST/pom, except what a new test strictly needs (MANIFEST lines max 72 bytes).
- [ ] Coverage of the Phase 1 packages is higher than in the Phase 0 table (shown locally if possible, otherwise on the next Jenkins build).
- [ ] `docs/SVY-21959-followups.md` lists the remaining work for Phases 2 and 3.
- [ ] Commit subjects contain `SVY-21959` and end with ` [ai]`.
- [ ] Overall 70% is a goal of the whole ticket, not of this run.

## 6. Out of scope (this run)
- Phases 2 and 3 (`property`, `property/types`, `NGClient`, `WebFormUI`, `DataAdapterList`, `FormElement*`, servlet classes).
- Changing JaCoCo exclusions, the 70% target, or the Jenkins setup.
- Tests in other fragments, integration tests, tests needing a running Developer.
- Refactoring production code beyond package-private visibility.
- New branch-coverage target (branches are reported, not gated).

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Which Tomcat classes are meant, and are they excluded? Answer: coverage is purely for the classes of the `servoy_ngclient` project itself. Tomcat is a dependency, not a target. No JaCoCo exclusions are added. | Ticket owner | decided |
| Secondary branch coverage target? Answer: this ticket focuses on line coverage above 70% only. Follow-up cases will take lines above 80% and branches above 70% (or similar). Branches are reported, not gated. | Ticket owner | decided |
| Is the ticket's 38.4% merged with coverage from other fragments? Answer: no, it is the coverage of the targeted `servoy_ngclient` project classes. Phase 0 still verifies the number. | Ticket owner | decided |
| Which Jenkins job and branch is the reference? Answer: master. | Ticket owner | decided |
| Production bugs found by new tests: Answer: simple bugs are fixed right away, in separate commits (subject with `SVY-21959` and ` [ai]`, naming the bug). Major bugs get their own Jira case; do not fix them here, list them in `docs/SVY-21959-followups.md`. | Ticket owner | decided |
