# Spec: SVY-21996 — Code audit (client): LESS compiler (Nashorn) hardening, resolved by removing the Nashorn LESS compiler

## 1. Goal

Remove the Nashorn-based LESS compiler (`LessJSCompiler`, the bundled less.js sources under `less/js`, the `servoy.less.compiler` setting and `LessFileMananger.readJs`) from `servoy_ngclient`. `LessCompiler` then always compiles with jlessc (`JLessCompiler`). This resolves the three GitHub code-audit findings by deletion, since all flagged files disappear.

## 2. Background

- The audit flagged `less-nashorn/image-size.js:37` (XXE, CWE-611), `less-nashorn/url-file-manager.js:31` (trust-all TLS when `options.insecure`, CWE-295), and `less-nashorn/plugin-loader.js:58` / `less/environment/abstract-plugin-loader.js:65` (`@plugin` loads and runs code, CWE-829/CWE-94).
- The ticket proposed hardening these. Johan Compagner's comment says the Nashorn compiler can be removed: jlessc is used for the most part, no fallback is needed, and Nashorn is already gone from Java. The user context confirms full removal and cleanup of every path that targets it.
- Triage report: `docs/SVY-21996-triage.md` (verdict PROCEED, approved approach 3). SVY-21992 is NOT related and is not linked: this case is only about the LESS compile step, not about NG client input that is fed into the Rhino engine that Servoy ships (Rhino and Nashorn are unrelated for Servoy).
- Jira status at spec time: In Progress.

## 3. Design

### 3.1 Why the Nashorn path is dead
`LessCompiler.compileLess(String, FlattenedSolution, String)` reads `servoy.less.compiler` (default `jlessc`). Only `lessjs` selects `LessJSCompiler.compileLessWithNashorn`. That method calls `new ScriptEngineManager(null).getEngineByName("nashorn")`, which returns `null` on Java 21 (Nashorn was removed in JDK 15). The resulting NPE is caught and logged, and an empty string is returned. Setting `lessjs` therefore already yields an empty stylesheet. Removal changes behavior only in that the setting is no longer read. Mention this in the release notes.

### 3.2 Changes
- Delete `servoy_ngclient/src/com/servoy/j2db/server/ngclient/less/LessJSCompiler.java`.
- Delete the directory `servoy_ngclient/src/com/servoy/j2db/server/ngclient/less/js/` (about 130 files: `lessc4j/entry-point.js`, `less-nashorn/*`, `less/**`). Nothing outside it references it.
- `LessCompiler.java`:
  - `compileLess(String, FlattenedSolution, String)`: drop the `Settings` read and the `switch`. Return `JLessCompiler.compileLess(text, fs, name)` inside the existing `try/finally`.
  - Log message: keep the timing, e.g. `"Less '" + name + "' compiled in " + ms + "ms"`. Remove the "with compiler ..." and "2 lesscompilers available" text.
  - Remove the unused static fields `engine`, `script`, `bindings`, and the imports `javax.script.Bindings`, `CompiledScript`, `ScriptEngine`, and `com.servoy.j2db.util.Settings` (after the change it is unused; `Debug` is still used in `compileLess(InputStream)`).
- `LessFileMananger.java`: delete `readJs(String)` (line ~35) and any imports that become unused (expected: `IOUtils`, `Reader`, `InputStreamReader`, `Charset`, `FileNotFoundException`, `IOException`, `Debug`; confirm each against the file).
- `servoy_ngclient.tests/src/test/java/com/servoy/j2db/server/ngclient/less/LessFileManangerTest.java`: delete `readJsOfMissingResourceThrowsFileNotFound` and the imports `assertThrows` and `java.io.FileNotFoundException`. The class is NOT deleted: it also holds three `readLess` tests that must stay.

### 3.3 Must stay (shared with jlessc)
`LessFileMananger` (class and `readLess`), `FlattenedSolutionLessFileManager` (`readLess`, `loadBytes`), `less/resources/**` (theme .less files, `ThemeResourceLoader`, `LessPropertiesPatcher`, `variants.json`), `JLessCompiler`, `ServoyLessReaderFactory`, the jlessc dependency.

### 3.4 Manifest and build
- `javax.script` is JDK-provided. A light check found `javax.script` imported only in `LessJSCompiler.java` and `LessCompiler.java`, both handled here. No other class in the bundle uses it, so no `MANIFEST.MF` change is needed.
- `build.properties`: `bin.includes` has `.`, with `src/` as a source folder, so the js resources were picked up implicitly. No entry to remove. No pom entries reference the Nashorn files.

### 3.5 Git history
- `LessJSCompiler.java` and the `less/js` tree came with the first LESS support in 2019.3 (`157ded09a6 SVY-13435`, earlier `5ffe1f6d57 SVY-13293`, `cddc803ae8 SVY-13329`). Later changes are only `ebcb176513 Introduce end-of-line normalization`.
- `JLessCompiler` (pure Java jlessc) was added later and became the default (`283d062b96 use the new less api for url rewrite and data-uri resolvement`, `bea0ad6175 SVY-20345`). All recent LESS work (SVY-21592, SVY-21639, semantic theme) targets jlessc only.
- Nashorn was removed from the JDK in Java 15.

### 3.6 Inventory re-check (light)
Grep over `*.java, *.MF, *.xml, *.properties, *.json, *.yml` in the repo for `javax.script|LessJSCompiler|lessc4j|less-nashorn|nashorn|servoy.less.compiler|readJs` matches only: `LessJSCompiler.java`, `LessCompiler.java`, `LessFileMananger.readJs`, and the `readJs` test. This agrees with the triage inventory. One note: the test file is at `servoy_ngclient.tests/src/test/java/...` (not `src/...`). `docs/SVY-21959-coverage-baseline.md` mentions `LessJSCompiler` as a historical baseline and is left unchanged (it is a `.md`, so it can still match an all-file grep; see section 5).

## 4. Implementation plan

1. Edit `LessCompiler.java` as in 3.2 (use `eclipse-coder` tools).
2. Edit `LessFileMananger.java`: remove `readJs` and unused imports.
3. Edit `LessFileManangerTest.java`: remove the `readJs` test and unused imports.
4. Delete `LessJSCompiler.java` and the `less/js/` directory.
5. Run `eclipse-ide getCompilationErrors` for `servoy_ngclient` and `servoy_ngclient.tests`; apply safe quick fixes; re-check until clean.
6. Run `grep` for `LessJSCompiler|lessc4j|less-nashorn|nashorn|servoy\.less\.compiler|readJs` across `servoy_*` source folders; expect no matches.
7. Run tests (`runJUnitTests`, project `servoy_ngclient.tests`, package `com.servoy.j2db.server.ngclient.less`): `LessFileManangerTest`, `FlattenedSolutionLessFileManagerTest`, `ThemeSemanticTest`, `ThemeMechanismTest`, `FormLessScopeTest`. Optionally `mvn clean verify -pl servoy_ngclient.tests -am`.
8. Rename the misleading local variable `compileLessWithNashorn` to `compiledLess` in the `servoy-eclipse` repo (a separate git repo, separate commit `SVY-21996 rename misleading compileLessWithNashorn local variable [ai]`):
   - `com.servoy.eclipse.model/src/com/servoy/eclipse/model/war/exporter/WarExporter.java` (~lines 2177-2182)
   - `com.servoy.eclipse.ngclient/src/com/servoy/eclipse/ngclient/startup/resourceprovider/ResourceProvider.java` (~lines 365-370)
   These are only local variables holding the output of `LessCompiler.compileLess(InputStream)`, which always used jlessc. No behavior change. Use `refactorRenameJavaElement`, then check compilation errors in those projects.
9. Commit the `servoy-client` changes in one commit (so the scanner findings close together): `SVY-21996 remove the Nashorn LESS compiler [ai]`.
10. Add a comment on SVY-21996 (text shown to the user for confirmation before posting) so it ends up in the 27.03 release notes: the Nashorn-based LESS compiler (`lessjs` option of `servoy.less.compiler`) was removed. It could not run on Java 21 (Nashorn was removed from the JDK), so jlessc is the only LESS compiler and the `servoy.less.compiler` setting is no longer read.

### Testing
This is a removal, so no new tests are required beyond removing the `readJs` test. The existing less tests must stay green: `LessFileManangerTest` (readLess parts), `FlattenedSolutionLessFileManagerTest`, `ThemeSemanticTest`, `ThemeMechanismTest`, `FormLessScopeTest`. Tests stay in `servoy_ngclient.tests`, the fragment of the plugin holding the class under test, same package.

## 5. Acceptance criteria

- [ ] `servoy_ngclient` and `servoy_ngclient.tests` compile with no errors.
- [ ] No references to `LessJSCompiler`, `lessc4j`, `less-nashorn`, `nashorn`, `servoy.less.compiler` remain in repo sources (`servoy_*` source folders; the historical `docs/SVY-21959-coverage-baseline.md` and the SVY-21996 docs are excluded).
- [ ] The three flagged files no longer exist: `less/js/less-nashorn/image-size.js`, `less/js/less-nashorn/url-file-manager.js`, `less/js/less-nashorn/plugin-loader.js` (and `less/js/less/environment/abstract-plugin-loader.js`); `LessJSCompiler.java` and the `less/js` directory are gone.
- [ ] `LessCompiler.compileLess` always calls `JLessCompiler`; the log message no longer mentions compiler selection.
- [ ] `LessFileMananger.readJs` and the `readJs` test are removed; `readLess` tests remain.
- [ ] Less tests in `servoy_ngclient.tests` pass (list in section 4).
- [ ] `MANIFEST.MF` and `build.properties` unchanged; no new Spotbugs high-severity issues in modified code.

## 6. Out of scope

- Changes in `servoy-extensions` and `servoy-plugins` (no references found). In `servoy-eclipse` only the local variable rename in plan step 8 is in scope.
- Linking this case to SVY-21992 (unrelated).
- Hardening the Nashorn JS (superseded by deletion).
- Editing `docs/SVY-21959-coverage-baseline.md`.
- Any change to jlessc behavior, `ServoyLessReaderFactory`, or theme resources.

## 7. Open questions

| Question | Owner | Status |
|----------|-------|--------|
| Release-notes entry for 27.03: a Jira comment on this case (plan step 10). | Johan Compagner | Decided: yes |
| Rename of the `compileLessWithNashorn` local variables in servoy-eclipse (plan step 8). | Johan Compagner | Decided: yes, same case, separate commit in that repo |
| Link to SVY-21992? | Johan Compagner | Decided: no, unrelated |
