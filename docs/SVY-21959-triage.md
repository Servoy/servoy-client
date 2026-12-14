# Triage Report — SVY-21959

**Subject:** Raise unit test coverage of servoy_ngclient to 70%

**Verdict:** PROCEED

## Reported problem
This is a coverage task, not a defect. The ticket's JaCoCo baseline for servoy_ngclient is 38.4% lines, 28.1% branches, 8,448 of 21,981 lines covered. The goal is at least 70% line coverage. That needs about 6,900 more covered lines. The ticket says tests go in `servoy_ngclient.tests` and follow the SVY-21819 rules. It links to the umbrella case SVY-21961 and has no comments or attachments.

I did not re-read the JaCoCo reports on Jenkins. All coverage numbers here are the ticket's. I only measured source size and test layout locally.

## Root-cause assessment
There is no bug. The gap comes from missing tests, and it is concentrated in a few large classes.

Source layout (non-blank lines, `servoy_ngclient/src`, ~57k lines in 262 files; JaCoCo counts only executable lines, hence the 21,981 in the ticket):
- `server/ngclient` (60 files, ~18.5k): `NGClient` (1843), `DataAdapterList` (1619), `FormElementHelper` (1098), `WebFormUI` (1057), `FormElement` (874), `WebFormController` (835), `RuntimeLegacyComponent` (821), `RuntimeWebComponent` (797), `NGClientEntryFilter` (775)
- `property/types` (94 files, ~15.4k): `FoundsetTypeSabloValue` (1312), `DataproviderTypeSabloValue` (1133), `ComponentTypeSabloValue` (1031), `ValueListTypeSabloValue` (952), `FoundsetTreeTypeSabloValue` (807)
- `property` (40 files, ~8.7k)
- `component` (~4.1k), `auth` (22 files, ~3.6k), `template` (~2.8k), `scripting` (~1.8k), `utils` (~0.8k), `less`, `eventthread` and `endpoint` (each under 0.5k)

Existing tests: `servoy_ngclient.tests` has 69 Java files. They sit mostly in `property` (foundset, dataprovider, valuelist, tab panel, Rhino conversions, `TestNGClient`, `TestFormController`, `TestWebFormUI`, `TestRepository`, `TestSwingFoundSet`), `property/types`, `auth` (13 classes, so `auth` is likely already well covered), and `less`. A few files in `component/spec` are helpers, not tests.

Likely least covered (inferred from the layout, not measured):
- `template` (`FormLayoutStructureGenerator`, `FormTemplateGenerator` and related)
- `scripting`
- `utils`
- `eventthread`
- `endpoint`
- `NGClientEntryFilter`, `NGClientWebsocketSession`, `NGRuntimeWindowManager` and similar servlet/session classes
- `NGClient` itself (needs a full client environment)

Run-time coupling is the real limit. The test infrastructure (`TestNGClient`, `TestApplicationServer`, `TestRepository`, `AbstractSolutionTest`) already mocks an NGClient and a solution, so most logic classes can be reached without Servoy Developer. Servlet and Tomcat classes need mocks of `HttpServletRequest` and similar.

How coverage is measured: the root `pom.xml` has a `coverage-report` profile (JaCoCo 0.8.12). It merges every `*.tests/target/jacoco.exec` and writes `target/site/jacoco/jacoco.xml`, which Jenkins aggregates. So the 38.4% includes coverage of servoy_ngclient classes executed by tests in other fragments (for example servoy_shared.tests). It is a line figure; the ticket also reports branches (28.1%).

## Ticket premise check
- 70% lines is plausible for this module, but it is a large job: about 6,900 lines, on top of 69 existing test files. Expect many new test classes, and the last 10 to 15 points will be the costly ones.
- Line coverage alone can be satisfied by low-value tests. The ticket does not say how to treat branches (28.1%). AGENTS.md also demands behaviour assertions, so the work should not be padded with assertion-free tests. A secondary branch target would give a better signal.
- The goal is per production module, so exclusions matter. Candidates to check on Jenkins before starting:
  - `template` and `less/resources` code that is generated or data-like
  - `component/spec` helpers (these live in the test fragment and are not production code)
  - Tomcat/servlet glue that cannot be unit tested
  If a large share of the 21,981 lines is such code, 70% may need an exclusion list or a lower target for those packages. I could not verify this without the Jenkins class-level report.
- A module that is "70% lines" also depends on cross-fragment coverage, since the merged exec file is used. Do not count on it.
- Constraint from AGENTS.md: tests only in `servoy_ngclient.tests`, same package as the class under test, unit tests only, no reflection unless it is the last resort, and no test that needs a running Developer. Classes that need Developer will cap the reachable percentage.
- The ticket's 70% is a team decision. I have no evidence it is wrong, but I would check it again after the first phase.

## Approaches considered
1. Phased coverage work per package, with a measured gate between phases.
   - Phase 0: pull the class-level JaCoCo report from Jenkins for the servoy_ngclient test job (jenkins MCP, Code Mode) and rank packages by uncovered lines. Decide the exclusions.
   - Phase 1: pure-logic packages (`utils`, `eventthread`, `endpoint`, `template`, `scripting`, `less`).
   - Phase 2: the large property types and `property` classes, using the existing `TestNGClient`, `TestRepository` and `AbstractSolutionTest` helpers.
   - Phase 3: `NGClient`, `WebFormUI`, `DataAdapterList`, `FormElement*` and the servlet classes, with mocks and, where needed, package-private visibility (visibility only).
   - After each phase, check the Jenkins number, and ask the team before lowering the goal if the Developer-coupled classes block 70%.
   - Pros: follows the AGENTS.md rules and gives a measurable path. Cons: slow, and several commits or sub-tasks.
2. One big pass over all classes by size, largest uncovered first.
   - Pros: fastest raw gain per test. Cons: the biggest classes are the hardest to mock, so early progress may stall. No measurement gate.
3. Change what is measured: exclude generated or glue code from the JaCoCo report, or lower the target.
   - Pros: cheap. Cons: it changes the goal rather than the code, and needs team agreement. Use it only after the Jenkins class-level data shows that a large part of the module cannot be unit tested.
4. No code change needed.
   - Pros: no effort and no risk.
   - Cons: the gap is real, 38.4% is far from 70%, and the umbrella SVY-21961 stays open.

## Recommendation
PROCEED with approach 1. Start with the Jenkins class-level report (phase 0) so the plan uses measured numbers, then work through the phases. Split the work into several commits or sub-tasks per package, since 6,900 lines will not fit in one change. Set the exclusion question (approach 3) as a decision for the team after phase 0, not before.

Gotchas:
- The tests of a class go in `servoy_ngclient.tests`, in the same package as the class. A servoy_shared or servoy_base class is tested in its own fragment instead.
- Do not add the package of the class under test to the fragment's `Import-Package`.
- MANIFEST.MF lines are limited to 72 bytes.
- Persistence objects come from `TestRepository` and the public factories, never `new` or reflection.
- Do not touch the AGENTS.md section 5 design decisions (SecuritySupport, OAuthHandler redirect, refresh token in JWT, rate limiting) while testing `auth`.
- Commit subjects end with ` [ai]` and include `SVY-21959`.

## Git history findings
- `servoy_ngclient.tests` was last changed by the SVY-21819 series (`79bfe7bded` and four related commits), which aligned the tests with the SDD test rules. Those are the conventions to follow.
- The related case SVY-21960 (headless client and debug coverage) already has a triage report in `docs/SVY-21960-triage.md`. No spec or earlier triage for SVY-21959 exists.
- No dependency or target-platform change is involved.
