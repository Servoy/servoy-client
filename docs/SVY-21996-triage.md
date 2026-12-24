# Triage Report — SVY-21996
**Subject:** Code audit (client): LESS compiler (Nashorn) hardening
**Verdict:** PROCEED

## Reported problem
A GitHub code audit flagged three unconfirmed findings in the bundled LESS compiler JavaScript that runs under Nashorn:
- `less-nashorn/image-size.js:37`: SVG parsed with a default `DocumentBuilderFactory` (XXE, CWE-611).
- `less-nashorn/url-file-manager.js:31`: trust-all `TrustManager`/`HostnameVerifier` when `options.insecure` is set (CWE-295).
- `less-nashorn/plugin-loader.js:58` and `less/environment/abstract-plugin-loader.js:65`: `@plugin` loads and executes code (CWE-829 / CWE-94).

The ticket proposes hardening each one. Johan Compagner's comment says to remove the Nashorn compiler instead. The jlessc parser is already the default, there is no need for the Nashorn fallback, and Nashorn was removed from the JDK. The user context confirms this: remove it fully and clean up every path that targets it. Related: SVY-21992.

## Root-cause assessment
The Nashorn path is dead code in practice.
- `LessCompiler.compileLess(String, FlattenedSolution, String)` reads `servoy.less.compiler` from `Settings` (default `jlessc`). Only the value `lessjs` selects `LessJSCompiler.compileLessWithNashorn`. Everything else goes to `JLessCompiler`. This is the only entry point to the Nashorn path.
- `LessJSCompiler.createEngine()` calls `new ScriptEngineManager(null).getEngineByName("nashorn")`. The project is on Java 21, where Nashorn no longer exists (removed in JDK 15). The engine is `null`, so `createEngine()` returns `null`. `compileLessWithNashorn` then does `synchronized (engine)` on null, which throws an NPE that is caught and logged. It returns `""`. Setting `lessjs` therefore gives an empty stylesheet today, so nothing can depend on it.
- Callers of `LessCompiler` in the other repos (`MediaResourcesServlet`, `WarExporter`, `ModelUtils`, `ResourceProvider`, tests that mock `LessCompiler`) all use the public API (`compileSolutionLessFile`, `compileLess(InputStream)`). None reference `LessJSCompiler` or `lessjs`.

### Inventory: to remove (all in `servoy_ngclient`)
1. `src/com/servoy/j2db/server/ngclient/less/LessJSCompiler.java`: delete the file.
2. `src/com/servoy/j2db/server/ngclient/less/js/` (whole directory, about 130 files):
   - `lessc4j/entry-point.js`
   - `less-nashorn/*` (require, fs, os, path, process, console, environment, promise-nashorn, url-file-manager, plugin-loader, image-size, file-manager, lessjjsc-helper, index)
   - `less/**` (the bundled less.js sources: parser, tree, functions, visitors, environment, and so on)
   - Nothing outside this directory references it. The grep for `less/js`, `lessc4j` and `less-nashorn` finds only files inside it, plus `LessJSCompiler` and `LessFileMananger.readJs`.
3. `LessCompiler.java`:
   - Remove the `lessjs` case and the `servoy.less.compiler` property read. Always call `JLessCompiler.compileLess`.
   - Remove the unused fields `engine`, `script`, `bindings`, and the unused imports `javax.script.Bindings`, `CompiledScript`, `ScriptEngine`.
   - Fix the log message `"2 lesscompilers available: lessjs, jlessc (default)"`. Keep the timing log but drop the compiler selection text.
4. `LessFileMananger.readJs(String)`: its only production caller is `LessJSCompiler`, so it becomes dead. Remove it together with the now unused imports (`IOUtils`, `Reader`, `InputStreamReader`, `Charset`, `FileNotFoundException`, `Debug` if unused).
5. Test: `servoy_ngclient.tests/.../less/LessFileManangerTest.java` has `readJsOfMissingResourceThrowsFileNotFound`. Delete that test method. Delete the class if it has nothing else (it is a single-purpose class on the grep evidence; check the rest of the file).
6. Docs: `docs/SVY-21959-coverage-baseline.md` lists `LessJSCompiler` at 0% coverage. It is a historical baseline, so leave it.

### Must NOT be removed (shared with the jlessc path)
- `LessFileMananger` (class, `readLess`) and `FlattenedSolutionLessFileManager`. `ServoyLessReaderFactory` (used by `JLessCompiler`) calls `readLess` on them to resolve `servoy_theme*.less`, `servoy_theme_properties*.less`, solution media and imports. Tests `FlattenedSolutionLessFileManagerTest` and `LessFileManangerTest` (readLess parts) cover them.
- `FlattenedSolutionLessFileManager.loadBytes` and `readLess` (used for url rewriting and data-uri through `ServoyLessReaderFactory`).
- `less/resources/**` (theme .less files, `ThemeResourceLoader`, `LessPropertiesPatcher`, `variants.json`).
- `JLessCompiler`, `ServoyLessReaderFactory`, and the jlessc dependency (WarExporter bundles `de.inetsoftware.jlessc_*.jar`).

### Manifest / build entries
- `servoy_ngclient/build.properties`: `bin.includes` has `.` and `src/` is a source folder, so the `js` resources are picked up implicitly. No explicit entry to remove.
- `MANIFEST.MF` of `servoy_ngclient`: no `javax.script`, Nashorn or less.js specific entry (only `org.eclipse.dltk.javascript.rhino`, which is unrelated). Nothing to change. (`javax.script` is JDK-provided; check that no other class in the bundle still imports it, otherwise no action needed either way.)
- No pom entries reference the Nashorn files.

## Ticket premise check
- The ticket premise (harden the Nashorn LESS JS) is superseded. All three findings sit in files that disappear with the removal, so they are resolved by deletion.
- Full removal is safe. Nashorn does not exist on Java 21, so the path already returns an empty string. The only observable effect of removal is that the `servoy.less.compiler=lessjs` setting stops being read (it was already non-functional). The setting then has no effect, which is a harmless change in behavior; mention it in the release notes.
- The other repos present locally (`servoy-eclipse`, `servoy-extensions`, `servoy-plugins`) show no use of `LessJSCompiler`, `lessc4j`, `less-nashorn` or `servoy.less.compiler`. The grep covered `*.java, *.MF, *.xml, *.properties, *.md, *.json, *.yml`.
- Separate, not part of this ticket: `servoy-eclipse` and others compile less through `LessCompiler` and are unaffected. Local variable names such as `compileLessWithNashorn` in `ResourceProvider.java:366` and `WarExporter.java:2178` are misleading names only. They are in `servoy-eclipse`, so rename them in a follow-up there (optional).
- GitHub scanner may continue to flag the JS under `less/js` until removed, so removal should be in one commit.

## Approaches considered
1. **No code change needed.** Rejected: the dead code stays, the scanner findings stay open, and the code keeps a misleading `lessjs` switch.
2. **Harden the three findings in the JS** (disable DTD/external entities, remove `insecure`, disable `@plugin`). Rejected: it maintains about 130 files of code that cannot run on Java 21.
3. **Full removal of the Nashorn path (recommended):** items 1 to 5 above. `LessCompiler` always uses jlessc.
4. **Remove only `LessJSCompiler` and the `lessjs` case but keep the JS resources.** Rejected: leaves the flagged files in the repository, so the findings remain.

## Recommendation
PROCEED with approach 3, in `servoy_ngclient` and `servoy_ngclient.tests` only:
- Delete `LessJSCompiler.java` and the `less/js/` directory.
- Simplify `LessCompiler.compileLess` to call `JLessCompiler` directly and drop the unused script fields and imports and the `servoy.less.compiler` setting.
- Delete `LessFileMananger.readJs` and its test.
- Run `servoy_ngclient.tests` (`less` package: `LessFileManangerTest`, `FlattenedSolutionLessFileManagerTest`, `ThemeSemanticTest`, `ThemeMechanismTest`, `FormLessScopeTest`) and check compilation errors.
- Commit subject: `SVY-21996 remove the Nashorn LESS compiler [ai]`.

## Git history findings
- `LessJSCompiler.java` and the `less/js` tree were introduced with the first LESS support in 2019.3 (`157ded09a6 SVY-13435 internal testing and review of Servoy 2019.03 RC - case 1`; earlier work `5ffe1f6d57 SVY-13293` and `cddc803ae8 SVY-13329` touch the `js` tree). Later commits are only `ebcb176513 Introduce end-of-line normalization`.
- `JLessCompiler` (jlessc, pure Java) was added later and became the default (history: `283d062b96 use the new less api for url rewrite and data-uri resolvement`, `bea0ad6175 SVY-20345 ... servoytheme.less.properties in a form.css file`). All recent LESS work (SVY-21592, SVY-21639, semantic theme) targets jlessc only.
- The Nashorn engine was removed from the JDK in Java 15, which is why `getEngineByName("nashorn")` returns null on the Java 21 runtime.
