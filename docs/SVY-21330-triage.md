# Triage Report — SVY-21330

**Subject:** remove obsolete smart and webclient code

**Verdict:** PROCEED

## Reported problem
The ticket has no comments, attachments or links. The description has two parts:
1. Look at removing more obsolete code, for example `IDebugJ2DBClient`, "iml" and the usage around them.
2. Take a deep look at what is no longer needed or touched, and decide whether the whole `servoy_smart_client` project can be removed.

This is a cleanup/investigation task, not a bug. Components are SmartClient and WebClient, fix version 2026.12, status In Progress.

## Root-cause assessment
There is no defect. The question is how much of the Swing smart client is still referenced. I checked this with grep over servoy-client, servoy-eclipse and servoy-extensions (the `iml` reference is not covered in the checks below). I did not run a compile or a JDT reference search, so the counts are indicative.

`servoy_smart_client` has 227 tracked files:
- `j2db/smart`: 133
- `j2db/util`: 49
- `j2db/gui`: 23
- `preference` and `property`: 5 each

It cannot be removed wholesale yet. It is still a dependency of:
- **servoy_debug.** About 71 imports of `com.servoy.j2db.smart.*`. `DebugJ2DBClient extends J2DBClient` and implements `IDebugJ2DBClient`. It also uses `SwingForm`, `SwingFormManager`, `MainPanel`, `FormFrame`, `SwingRuntimeWindow*`, `CmdManager`, `SmartClientPluginAccessProvider` and `ScriptMenuItem`.
- **servoy_headless_client.** `SessionClient` imports `smart.dataui.DataRendererFactory` and `SwingItemFactory`. `WebFormManager` imports `smart.SwingForm`. It also lists the bundle in its MANIFEST `Require-Bundle`.
- **servoy-eclipse bundles.**
  - `com.servoy.eclipse.core` (`DesignComponentFactory` uses `ComponentAccordionPanel`, `ComponentJTabbedPane`, `InvisibleBean`, `SpecialSplitPane`, `VisibleBean`).
  - `designer` (`DataField`, `DataCheckBox`, `StyledEnablePanel`, and others).
  - `model` (`DesignApplication` uses `J2DBClient` and `SwingItemFactory`).
  - `ui` (`InvisibleBean`).
  - `jsunit`, `extension.compatibility` and `j2db_documentation` also require the bundle in their MANIFEST.
- **Feature, pom and launch files.** `com.servoy.eclipse.feature/feature.xml`, the servoy-client `pom.xml` (module and `-pl` list), the servoy-eclipse `pom.xml` (3 entries) and about 12 `.launch` files.

The Swing form designer and the design-time rendering in servoy-eclipse still use the Swing item and data-UI classes. That is the main blocker.

Some code is isolated and can go sooner:
- `IDebugJ2DBClient` is in servoy_shared. It is implemented only by `DebugJ2DBClient` and used by `IDebugClientHandler.getDebugSmartClient()`, `Activator.getDebugJ2DBClient()`, `ClientsLabelProvider` and `DesignApplicationTest`.
- `ISmartClientApplication` checks in `JSApplication` and `DisplaysAdapter` (about 8 `instanceof` branches) only matter if no smart client implementation remains.
- `SolutionMetaData.SMART_CLIENT_ONLY` and `WEB_CLIENT_ONLY` are still referenced in `SessionClient`.

Unverified: whether `com.servoy.j2db.util.gui.*` (`RoundedBorder`, `SpecialMatteBorder`, `SnapShot`, `MyImageIcon`) also exists in servoy_shared. Shared and ngclient import these without requiring the smart client bundle, so a split package or a copy is likely. Check this before moving anything.

## Ticket premise check
The proposal is the right direction, but the ticket understates the difficulty:
- Removing "the whole smart_client project" is not a local change. It forces a decision on the debugger's `DebugJ2DBClient` and on the design-time Swing rendering in servoy-eclipse. Both need NG or other replacements first.
- A previous cleanup (commit `7672869c8`, "deleted some not needed smart client code", April 2026) removed the printing classes and part of `WebForm`. So this ticket is a continuation of an incremental approach.
- The "iml" reference in the ticket is not clear. I did not find an obvious match. Ask the author if it matters.

## Approaches considered
1. **Incremental cleanup (recommended).** Remove unused smart-client-only code and the `IDebugJ2DBClient` chain where nothing depends on it. Use JDT `findDeadCode`/`findReferences` to find candidates (heuristic, not proof). Do it in steps, with compile checks in servoy-client and servoy-eclipse.
   - Pros: low risk, matches the earlier cleanup.
   - Cons: the bundle stays, and it needs coordinated changes across repos.
2. **Remove `servoy_smart_client` entirely.**
   - Pros: the biggest reduction.
   - Cons: breaks servoy_debug, the headless client, the designer and the Eclipse feature, launch and pom files. Needs replacements for the design-time rendering and the debug client. Too large for one ticket.
3. **Split.** Move the still-needed classes (design-time rendering, borders, utilities) into servoy_shared or a small bundle, then delete the rest.
   - Pros: reaches the end goal.
   - Cons: a large refactor with API, versioning and OSGi package-split implications. It should be a separate ticket or epic.
4. **No code change.**
   - Pros: nothing breaks.
   - Cons: the obsolete code stays, and the ticket's investigation question stays unanswered.

## Recommendation
PROCEED with approach 1. Use the ticket for the investigation and the safe removals, and write up what blocks full removal. Open follow-up tickets for approach 3. First find what depends on `IDebugJ2DBClient` and `getDebugSmartClient`, and what the `iml` reference means. Per the repo rules, make cross-repo edits in servoy-eclipse through the Eclipse tools, and keep each commit compiling.

## Git history findings
- `7672869c8` "deleted some not needed smart client code" (2026-04-22) is the previous cleanup. It removed the printing classes (`DataRendererDefinition`, `FormPreviewPanel`, `PageDefinition` and others) and part of `WebForm.java`.
- Recent commits on `servoy_smart_client` are only version bumps, OSGi access-rule fixes and line-ending normalization. The code has not been actively developed.
- No prior spec for this was found in `docs/` (not checked exhaustively).
