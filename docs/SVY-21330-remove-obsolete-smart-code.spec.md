# Spec: SVY-21330 — Remove obsolete smart and webclient code

## 1. Goal
Continue the incremental cleanup of obsolete smart client code (approved triage approach 1):
- Remove code that is provably unused, starting with the `IDebugJ2DBClient` chain where nothing depends on it.
- Document what blocks full removal of `servoy_smart_client`, so follow-up tickets can be opened.

The whole `servoy_smart_client` bundle is NOT necessarily removed in this ticket, but the direction is to remove as much as possible.

### Product owner decisions (authoritative, from spec review)
- The Swing smart client and the web client (old, non-NG) have not been supported for a long time. Only 2024.03 LTS is still supported; 25.03 and 26.03 LTS are not. No backward-compatibility concern for these clients.
- "iml" in the ticket means "impl": the implementations of `IDebugJ2DBClient` (`DebugJ2DBClient` and related). All of those can be removed, together with the usage around them.
- This affects `D:\git\servoy_master\servoy-eclipse`, which uses the debug classes. Cross-repo edits in servoy-eclipse ARE in scope (via the Eclipse tools); what the references in servoy-eclipse show decides what must change there.
- Code that looks "used" can still be removed when the user is only another dead feature (old form editor classes, Mobile stuff, Swing design-time rendering). When unsure whether something can go, ASK the user during implementation instead of skipping it.
- `RoundedBorder` and the rest of `com.servoy.j2db.util.gui.*` exist only in `servoy_smart_client` (there is no copy in `servoy_shared`) and can be removed together with the whole package.
- `Activator.getDebugJ2DBClient()` (servoy-eclipse) has no other callers beyond what the Eclipse references show; remove it.

## 2. Background

### 2.1 Triage findings (carried over)
See `docs/SVY-21330-triage.md`. In short, `servoy_smart_client` (227 files) is still required by:
- `servoy_debug`: `DebugJ2DBClient extends J2DBClient`, plus Swing form classes.
- `servoy_headless_client`: `SessionClient` uses `DataRendererFactory` and `SwingItemFactory`; `WebFormManager` uses `SwingForm`; the bundle is in its `Require-Bundle`.
- servoy-eclipse: `core`, `designer`, `model`, `ui`, `jsunit`, `extension.compatibility`, `j2db_documentation`, plus feature, pom and launch files.

The main blocker is design-time Swing rendering in servoy-eclipse (`DesignComponentFactory`, `DesignApplication`, designer `DataField` etc.).

### 2.2 Git history
- `7672869c8` (2026-04-22) "deleted some not needed smart client code" removed the printing classes and part of `WebForm`. This ticket continues that work.
- Recent commits on `servoy_smart_client` are only version bumps, OSGi access-rule fixes and line-ending normalization.

### 2.3 Verification of the `IDebugJ2DBClient` chain
Checked with grep over `D:\git\servoy_master` (`*.java`). JDT `findReferences` must be re-run by the implementer before deleting (see 4.1).

`IDebugJ2DBClient` (`servoy_shared`, extends `ISmartClientApplication` and `IDebugClient`) is referenced by:
- `servoy_shared/IDebugClientHandler.getDebugSmartClient()`, which returns it.
- `servoy_debug/DebugJ2DBClient` (implements it; line 222 does `app instanceof IDebugJ2DBClient`).
- `servoy_debug/DebugClientHandler.getDebugSmartClient()`, which returns the concrete `DebugJ2DBClient`.
- servoy-eclipse:
  - `core/Activator.getDebugJ2DBClient()` (line 703).
  - `debug/scriptingconsole/ClientsLabelProvider` (line 85, `instanceof`).
  - `model/DesignApplication` (line 127, `getDebugSmartClient()`).
  - `model.tests/DesignApplicationTest` (mock).

`Activator.getDebugJ2DBClient()` has no callers in any `*.java` file under `D:\git\servoy_master` (grep). Callers outside `*.java` (plugin.xml, scripts) are unchecked.

The interface has live users today (`DesignApplication`, `DebugJ2DBClient`, `ClientsLabelProvider`), but per the product owner decision these are exactly the obsolete usages to remove: `IDebugJ2DBClient`, its implementations (`DebugJ2DBClient`), `IDebugClientHandler.getDebugSmartClient()` / `DebugClientHandler.getDebugSmartClient()`, and the servoy-eclipse code that consumes them. Anything that then becomes unreferenced (cascade) is removed as well.

### 2.4 `ISmartClientApplication` checks
`instanceof ISmartClientApplication` appears in:
- `servoy_shared`: `JSApplication` (9 places), `ScriptEngine` (2), `BasicFormController` (2), `DisplaysAdapter` (1).
- `servoy_smart_client`: `DataImgMediaField` (3), `FixedJTable` (1).

They become dead only when no implementation remains (`J2DBClient`, `DesignApplication`, `DebugJ2DBClient`). If the cascade removes those implementers, remove the `instanceof ISmartClientApplication` branches too. If `J2DBClient`/`DesignApplication` cannot be removed in this ticket, ASK the user.

### 2.5 The "iml" reference
Resolved by the product owner: "iml" = "impl", i.e. the implementations of `IDebugJ2DBClient`. They can all be removed.

## 3. Design

### 3.1 Approach
1. Candidate discovery: JDT `findDeadCode` over `servoy_smart_client`, `servoy_debug` and the smart-only parts of `servoy_shared`. This is heuristic. Every candidate must be confirmed with `findReferences`, including reflection and string usage (`Class.forName`, plugin.xml, MANIFEST `Export-Package`).
2. Delete only code with zero references, in small commits that each compile.
3. Check servoy-eclipse and servoy-extensions for each deleted public type before deleting (they are consumers via `Export-Package`).
4. Write the blocker document (see 4.3).

### 3.2 Removal targets (confirm with findReferences; cascade from them)
- Primary: `IDebugJ2DBClient` and all its implementations (`DebugJ2DBClient`, etc.), `getDebugSmartClient()` in `IDebugClientHandler`/`DebugClientHandler`, and servoy-eclipse users (`Activator.getDebugJ2DBClient()`, `ClientsLabelProvider` branch, `DesignApplication` debug-client usage, `DesignApplicationTest` mock).
- `servoy_smart_client`: `com.servoy.j2db.util.gui.*` entirely (RoundedBorder, SpecialMatteBorder, SnapShot, MyImageIcon, ...; only exists there), plus anything that becomes unreferenced by the cascade or that `findDeadCode` reports.
- Legacy features that are only used by other dead features (old form editor classes, Mobile stuff, Swing design-time rendering): remove when referenced only by removable code.
- `ISmartClientApplication` and its `instanceof` branches: remove if no implementer remains after the cascade.

### 3.3 Cross-repo rule
servoy-eclipse (`D:\git\servoy_master\servoy-eclipse`) is in scope. For every deleted exported type, check servoy-eclipse and servoy-extensions with JDT/grep and adjust or remove the consumers in the same logical change. Edit servoy-eclipse files through the Eclipse tools. Commit per repo; each commit must compile.

### 3.4 Ask when unsure
If a symbol seems used but is probably obsolete (or the cascade grows large, or a removal affects the Eclipse feature/pom/launch files or a MANIFEST `Require-Bundle`), stop and ask the user before deleting or before skipping.

## 4. Implementation plan

### 4.1 Discovery (no code change)
1. Run `getWorkspaceOverview` and `findDeadCode` (eclipse-ide) on `servoy_smart_client`, `servoy_debug` and `servoy_shared`. Save the candidate list in the blocker document.
2. For each candidate, run `findReferences` in the whole workspace (servoy-client plus servoy-eclipse projects, if imported). Note class, repo and result.
3. Re-run `findReferences` on `IDebugJ2DBClient`, `ISmartClientApplication`, `IDebugClientHandler.getDebugSmartClient` to confirm 2.3 and 2.4.

### 4.2 Removals (servoy-client)
For each confirmed-unused candidate:
1. Delete the class or method with eclipse-coder.
2. Remove unused imports, and remove entries from `MANIFEST.MF` `Export-Package` if a package becomes empty.
3. Run `getCompilationErrors`, apply quick fixes, repeat until clean.
4. Commit separately per bundle, subject `SVY-21330 <what> [ai]`.

Cross-repo changes in servoy-eclipse (in scope):
- Remove `com.servoy.eclipse.core/Activator.getDebugJ2DBClient()`.
- Update `ClientsLabelProvider` (`instanceof IDebugJ2DBClient`), `DesignApplication` (`getDebugSmartClient()`) and `DesignApplicationTest` for the removal of `IDebugJ2DBClient`.
- Fix any other compile errors the removal causes in servoy-eclipse (use `getCompilationErrors` there).

### 4.3 Blocker document
Write the investigation results (what blocks full removal of `servoy_smart_client`) into the final update of this spec or a Jira comment. It must cover:
- The consumer table from 2.1.
- Design-time rendering as the main blocker.
- Whether `com.servoy.j2db.util.gui.*` exists in both `servoy_shared` and `servoy_smart_client`.
- Proposed follow-up tickets: (a) design-time rendering without Swing, (b) debugger without `J2DBClient`, (c) remove `Require-Bundle` and `ISmartClientApplication` branches, (d) remove the bundle from feature, pom and launch files.

### 4.4 Verification
- `getCompilationErrors` clean in all servoy-client projects.
- Build with Maven/Tycho as the repo defines (check `pom.xml`); at minimum servoy_shared, servoy_smart_client, servoy_debug, servoy_headless_client, servoy_ngclient.
- Run `servoy_ngclient.tests`.

## 5. Acceptance criteria
- [ ] `IDebugJ2DBClient` and all its implementations are removed, with their consumers in servoy-client and servoy-eclipse.
- [ ] `com.servoy.j2db.util.gui.*` in `servoy_smart_client` is removed.
- [ ] servoy-eclipse compiles without errors after the change.
- [ ] Every deleted symbol has zero remaining references (JDT `findReferences`) in servoy-client, servoy-eclipse and servoy-extensions.
- [ ] No Spotbugs high-severity findings in modified code.
- [ ] servoy-client compiles without errors; `servoy_ngclient.tests` pass.
- [ ] `servoy_smart_client` is still present and builds.
- [ ] Blocker document exists with the consumer list and follow-up tickets.
- [ ] Cross-repo follow-ups are listed explicitly.
- [ ] Commit subjects include `SVY-21330` and end with ` [ai]`.

## 6. Out of scope
- Removing the whole `servoy_smart_client` bundle, its feature/pom/launch entries and `Require-Bundle` entries, unless the cascade empties it (then ask the user first).
- Moving classes to `servoy_shared` or a new bundle (separate epic).
- Changes to the known design decisions in AGENTS.md section 5.

## 7. Open questions
| Question | Owner | Status |
|---|---|---|
| What does "iml" in the ticket refer to? | Product owner | Resolved: "impl" of `IDebugJ2DBClient`, all removable |
| Does `com.servoy.j2db.util.gui.*` exist in `servoy_shared` too? | Product owner | Resolved: only in smart_client, removable with the whole package |
| Non-Java callers of `Activator.getDebugJ2DBClient()`? | Product owner | Resolved: none expected; Eclipse references decide |
| Is the Swing smart client / old web client still supported? | Product owner | Resolved: no, only 2024.03 LTS is supported |
| Which "used" classes (old form editor, Mobile, Swing design-time rendering) can go when the cascade reaches them? | Product owner | Ask during implementation |
