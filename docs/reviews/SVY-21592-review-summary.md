# Review Summary: SVY-21592

Bare `@media (max-width: ...)` in a form .less is registered as `@media not all` (never matches).

**Risk: ELEVATED.** Form .less selectors that start with a LESS interpolation (`@{var} { ... }`) are now skipped by the new `startsWith("@")` check and lose their `[svy-<form>]` scope, so their styles apply to every form (`AngularFormGenerator.java:416`, `:440`). This was reproduced by the regression reviewer with the jlessc jar and is not covered by `FormLessScopeTest`. Not re-run by the synthesis step.

Reviewed scope: `servoy-client`, commit `97bb21c8e` on `lts_2026` (cherry-pick of `e530b1201` on `master`/`release`, same patch-id).

## Manual test plan

**Verifying the fix**
1. Form .less: `.cd-hero{display:grid;grid-template-columns:1fr 1fr} @media (max-width: 640px){.cd-hero{grid-template-columns:1fr}}`. Open the form in the NG client at a 375 px viewport. `formCss` should contain `@media (max-width: 640px){.cd-hero[svy-<form>]{...}}` and the hero should stack.
2. Repeat with `@media screen and (max-width: 640px)` and with a `@supports` block.
3. Put `@keyframes` and `@font-face` in the form .less. They should appear unchanged and unscoped.

**Regression checks**
1. `@sel: .foo; @{sel} { color: red; }` in a form .less. Check the output for `[svy-<form>]`. On the current code it is missing.
2. Interpolation not at the start (`.@{p}-x`) should be scoped as before.
3. A form .less with `.a, .b` and `.a:hover > .b` should be scoped as before.
4. Open two forms and check that a rule from form A does not style form B.
5. Solution-level .less with `@media (max-width: 640px)`: compile it through the media servlet and read the output. Solution-level files do not go through `parseLess`.
6. Save a form .less in the Servoy Developer form editor (calls `parseLess` for validation). No error expected.

Automated: `FormLessScopeTest` via `runJUnitPluginTests` (fragment `servoy_ngclient.tests`). It was not run during this review.

## Possible improvements / follow-ups

- Treat a selector as an at-rule only when `@` is not followed by `{`, in both the scoper lambda and `scopeRule`. Add an interpolation case to `FormLessScopeTest`. A fix has to go to `lts_2026`, `release` and `master`.
- The 2026-10-28 Jira comment reports `@media not all` in a solution-level `demo.less`. Solution-level files go through `LessCompiler`/`JLessCompiler`, not `parseLess`, so this commit cannot affect them. Ask the reporter whether it still shows on a build with this fix.
- `@layer`, `@scope` and `@starting-style` now produce valid CSS, but their inner rules are not scoped and apply to all forms.
- The fix reads `Rule.getSelectors()` and `Rule.getSubrules()` by reflection. If a jlessc fork upgrade removes them, inner rules silently go unscoped (warning logged only). Not verified under OSGi. Dropping the reflection needs the fork to expose the methods.
- Forms with a bare `@media` that never matched will start to apply on a patch update.
- Jira still shows version 2026.3.3 LTS as unreleased although tag `2026.3.3` exists and contains the fix.
- `.opencode/sdd/project-context.md` still says version 2026.3.2-SNAPSHOT, while `lts_2026` is at 2026.3.4.

## Follow-up fix (2026-12-18)

The regression and the open points above were fixed in `AngularFormGenerator`:

- `isAtRule()`: a selector is an at-rule only if it starts with `@` and not with `@{`. Used in both the scoper lambda (also covers `.a, @{sel}`) and `scopeRule`. Interpolated selectors are scoped again.
- `isConditionalAtRule()` now includes `@layer`, `@scope` and `@starting-style`, so their inner rules get the `[svy-<form>]` scope too. `@layer a, b;` (no block) stays unchanged.
- `FormLessScopeTest`: 9 new cases (interpolation at the start, with a descendant, in a selector list, inside `@media`, as a name part; `@layer`, `@layer` statement, `@scope`, `@starting-style`).

Verified on `lts_2026` and `release` (jlessc 1.14.0.s2, reflection path): `FormLessScopeTest` 16/16 as plain JUnit and as a plugin test (OSGi), all of `servoy_ngclient.tests` passes, and a Cypress check in a running Developer on a solution with all these cases shows every form rule scoped with `[svy-<form>]`, the `@media (max-width: 640px)` rules intact, and no `@media not all` on the page.

The solution-level `@media not all` from the 2026-10-28 comment: in the run-014 trace the breakpoint rules were written to the form `.less` (`selection_controls_specimens.less`), not to `demo.less`. It is the original bug. A solution-level `@media (max-width: 640px)` copied from run-005 `demo.less` is kept intact on a build with the fix.

## Re-review of the follow-up (2026-12-21)

Reviewed `24ba6b1df` (code and tests) and `e87b89b9b` (summary text only) on `lts_2026`.

- The `@{var}` finding that drove the ELEVATED rating is closed. `isAtRule()` is used in both the scoper lambda and `scopeRule`, so a leading `@{sel}` is scoped again, including with a descendant, in a selector list and inside `@media`. Re-rated from ELEVATED to LOW for the follow-up.
- `@layer`, `@scope` and `@starting-style` inner rules are now scoped. `@layer a, b;` without a block is unchanged.
- Verified by the reviewer: `FormLessScopeTest` run as a plugin test on `lts_2026` (jlessc 1.14.0.s2, reflection path): 16/16 passed (7 original, 9 new). The workspace build has no errors in `servoy_ngclient` or `servoy_ngclient.tests`; the only 2 errors are Maven `pom.xml` failures in `org.eclipse.jface` and `servoy_mobile`.
- Not verified by the reviewer, taken from the author's commit message: the full `servoy_ngclient.tests` run, the Cypress check in a running Developer, and the `release` and `master` merges (the latter uses jlessc 1.16.0.s2 with direct calls).
- The explanation for the solution-level `@media not all` report rests on the trace and code reading. Build 2026.9 itself was not run.
- Still applies: forms with a bare `@media` that never matched will start to apply after the update. Candidate for the release notes.
