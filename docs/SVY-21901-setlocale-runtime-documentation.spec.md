# Spec: SVY-21901 — i18n.setLocale documentation: say that NG client updates forms already shown

## 1. Goal

Correct the `i18n.setLocale` documentation so that it says what really happens when the locale changes at runtime. Today the JSDoc says that only forms not yet loaded change, and the sample warns that already created elements keep their text. In the NG client, all loaded forms, value lists and i18n formats switch to the new language right away. The wrong text is in the API reference on the docs site and in the Developer tooltip, which both come from the same JSDoc. Developers and AI agents trust it and build restarts or re-logins that nobody needs. We also add a section on changing the language at runtime to the hand-written multi-language guide.

## 2. Background

All runtime findings come from the triage report `docs/SVY-21901-triage.md` (authoritative). Short version:

### 2.1 Entry point

`servoy_shared/src/com/servoy/j2db/scripting/JSI18N.java`: both `setLocale` overloads (`setLocale(String, String)` at about line 104-129, `setLocale(String, String, String[])` at about line 156-205) only build a `Locale` and call `application.setLocale(...)`. All behaviour is in the client.

### 2.2 NG client

`NGClient.setLocale` (servoy_ngclient, l. 272-280) calls `super.setLocale` and then `refreshI18n()` only when a locale was already set and it differs from the new one (`send = locale != null && !locale.equals(l)`). `refreshI18n()`:

1. sends the new language and country to the browser (number and date formatting, calendar texts);
2. rebuilds all value lists (`ComponentFactory.flushAllValueLists`);
3. for every cached form controller (shown and hidden but loaded forms), re-evaluates all i18n-aware properties of every component (`NGUtils.resetI18NProperties`):
   - text properties whose value came from an `i18n:` key or holds `%%i18n:...%%` tags are re-translated; this includes text set from code as `'i18n:key'`;
   - formats whose design value starts with `i18n:` are re-parsed;
   - valuelist properties are rebuilt and re-sent;
   - nested components, custom objects and arrays recurse.

Not changed:
- text set from code as an already translated literal, e.g. `elements.lbl.text = i18n.getI18NMessage('key')`; it keeps its old text until code sets it again;
- properties that are not i18n-aware (plain string properties, dataprovider values; the latter are translated only when they are recomputed);
- messages set with `i18n.setI18NMessage`: they are stored for the current locale only, so after a switch they are not there for the new language (`AbstractApplication.setI18NMessage` / `getMessages(loc)`, servoy_headless_client l. 411-429, 498-520);
- the first call when no locale was set yet, and a call with the same locale, do no refresh.

Forms that are not created yet use the new locale when they are created.

### 2.3 Headless client

`AbstractApplication.setLocale` (servoy_headless_client l. 534-540) sets the locale and fires a `locale` property change to plugins. There is no UI; every later `getI18NMessage` and format lookup uses the new locale.

### 2.4 Smart Client

Not in this repo. Its references were removed from the docs on purpose in SVY-20146 (ed2d13d13). The old "forms not yet loaded" text describes that legacy behaviour. Do not document the Smart Client.

### 2.5 Documentation pipeline

- The JSDoc is turned into `gitbook/reference/servoycore/dev-api/i18n.md` by the doc generator (`servoy_doc`, a headless Tycho application) and into the Developer tooltip. Both read the same JSDoc, so fixing it in one place fixes both (acceptance criterion "same text").
- The generator keeps each JSDoc line as a line break in the description (`Set/Overwrite the locale for this client\.  ` followed by the next line) and escapes markdown punctuation. The `@sample` block is copied into a ```js block as is.
- `reference/servoycore/` in the gitbook repo is GENERATED and must never be hand-edited (gitbook `AGENTS.md` l. 82). Regenerating it is a separate doc-generator run, not part of this change.
- The setLocale JSDoc in `JSI18N.java` uses plain lines, a `NOTE:` prefix for notes, no HTML lists (only the class-level JSDoc uses `<ul>`/`<li>`). The new text follows that: one plain sentence per line, notes with `NOTE:`.

### 2.6 Git history

From the triage report: the NG runtime switch was added in SVY-10795 (fb28d45a6, 1df8be665, 15038d304, Feb 2017); value lists and formats in SVY-10896 (7938b726e, 96b918bf5); child components in SVY-10900 (040ee470d); custom value list fix SVY-12858 (7b837d592); refresh after switch-server SVY-14114 (1ebc1bd09, 2019). The `setLocale` JSDoc was never updated for this. Its last touches are unrelated doc passes (ed2d13d13 SVY-20146 removing Smart Client references, d9c28d5f7, 26c56ac60, 26d293066).

## 3. Design

### 3.1 JSDoc of `setLocale(String language, String country)`

Replace the whole JSDoc comment above `public void setLocale(String language, String country)` with exactly this (tabs as in the file):

```java
	/**
	 * Set/Overwrite the locale for this client.
	 *
	 * In the NG client the change takes effect right away, also for forms that are already shown.
	 * All loaded forms translate their i18n texts again: properties set to an i18n: key or with %%i18n:...%% tags, also when code set them as 'i18n:key'.
	 * Value lists are rebuilt, formats set to an i18n: key are parsed again and the browser gets the new locale for number and date formatting.
	 * Forms that are not loaded yet use the new locale when they are created.
	 *
	 * What does not change:
	 * - text that code set as an already translated value, for example from i18n.getI18NMessage(); set it again after the locale change.
	 * - messages set with i18n.setI18NMessage(); they belong to the old locale, so set them again for the new locale.
	 * - setting the locale that is already active does nothing.
	 *
	 * In the headless client all later i18n lookups and formats use the new locale.
	 *
	 * The language must be a lowercase 2 letter code defined by ISO-639.
	 * see ISO 639-1 codes at http://en.wikipedia.org/wiki/List_of_ISO_639-1_code
	 * The country must be an upper case 2 letter code defined by ISO-3166
	 * see ISO-3166-1 codes at http://en.wikipedia.org/wiki/ISO_3166-1_alpha-2
	 *
	 * NOTE: For more information on i18n, see the chapter on Internationalization in the Servoy Developer User's Guide, and the chapter on Internationalization-I18N in the Programming Guide.
	 *
	 * @sample
	 * // switch the language of the running client, for example after the user picked another language
	 * // in the NG client the loaded forms show their i18n texts in the new language right away
	 * i18n.setLocale('nl','NL');
	 *
	 * // text that code set as a translated value keeps the old language, so set it again
	 * elements.lbl_welcome.text = i18n.getI18NMessage('myapp.welcome');
	 * // text set as an i18n key follows the new language by itself
	 * elements.lbl_title.text = 'i18n:myapp.title';
	 *
	 * @param language The lowercase 2 letter code
	 *
	 * @param country The upper case 2 letter code.
	 */
```

Notes for the implementer:
- Keep the existing ISO lines, the `NOTE:` line and the `@param` texts unchanged.
- The `-` lines are plain text lines (the generator escapes them, they show as separate lines starting with a dash). Do not turn them into `<ul>`.
- `%%i18n:...%%` is literal text; it is not an i18n tag inside JSDoc and needs no escaping in Java.

### 3.2 JSDoc of `setLocale(String language, String country, String[] extensions)`

Replace the whole JSDoc comment above `public void setLocale(String language, String country, String[] extensions)` with exactly this:

```java
	/**
	 * Set/Overwrite the locale for this client.
	 *
	 * In the NG client the change takes effect right away, also for forms that are already shown.
	 * All loaded forms translate their i18n texts again: properties set to an i18n: key or with %%i18n:...%% tags, also when code set them as 'i18n:key'.
	 * Value lists are rebuilt, formats set to an i18n: key are parsed again and the browser gets the new locale for number and date formatting.
	 * Forms that are not loaded yet use the new locale when they are created.
	 *
	 * What does not change:
	 * - text that code set as an already translated value, for example from i18n.getI18NMessage(); set it again after the locale change.
	 * - messages set with i18n.setI18NMessage(); they belong to the old locale, so set them again for the new locale.
	 * - setting the locale that is already active does nothing.
	 *
	 * In the headless client all later i18n lookups and formats use the new locale.
	 *
	 * The language must be a lowercase 2 letter code defined by ISO-639.
	 * see ISO 639-1 codes at http://en.wikipedia.org/wiki/List_of_ISO_639-1_code
	 *
	 * The country must be an upper case 2 letter code defined by ISO-3166
	 * see ISO-3166-1 codes at http://en.wikipedia.org/wiki/ISO_3166-1_alpha-2
	 *
	 * The extensions must be an array of strings indicating for example different industries. Each extension string must consist of only letters and digits with a max length of 8 characters
	 * see private extensions at https://docs.oracle.com/javase/tutorial/i18n/locale/extensions.html
	 *
	 * NOTE: For more information on i18n, see the chapter on Internationalization in the Servoy Developer User's Guide, and the chapter on Internationalization-I18N in the Programming Guide.
	 *
	 * @sample
	 * // switch the language of the running client, with a private extension
	 * // in the NG client the loaded forms show their i18n texts in the new language right away
	 * i18n.setLocale('nl','NL',['health']);
	 *
	 * // text that code set as a translated value keeps the old language, so set it again
	 * elements.lbl_welcome.text = i18n.getI18NMessage('myapp.welcome');
	 * @param language The lowercase 2 letter code
	 * @param country The upper case 2 letter code
	 * @param extensions array of private extensions strings
	 */
```

The behaviour text is the same as in 3.1 on purpose: both overloads end in the same `application.setLocale(...)`. The 3-argument overload has no `@sampleas` today and gets its own sample (with an extension) so the reference shows how the extension is passed. `'health'` matches the `[a-zA-Z0-9]{1,8}` check in the method.

### 3.3 JSDoc of `setI18NMessage` (wording only)

The startup advice stays. Only the first description line is aligned, because "All forms not yet loaded will change" now contradicts the setLocale text and is not what happens for this method either (no refresh is triggered, so already created elements keep their text). Replace the JSDoc above `public void setI18NMessage(String i18nKey, String value)` with:

```java
	/**
	 * Sets the value of i18n key for client scope,if value null the setting is removed.
	 * When a value is set, form elements that already show this key do not change; elements created later use the new value (execute this in solution startup or first form).
	 * With value null, all messages set with this method are removed, and in the NG client the loaded forms translate their texts again.
	 * The value is set for the current locale only. After i18n.setLocale() changes the locale, it is not there anymore, so set it again.
	 *
	 * @sample
	 * //sets the value of i18n key for client scope; if value null the setting is removed
	 * //Warning: already created form elements with i18n text lookup will not change,
	 * //so call this method in the solution startup method or in methods from first form
	 * //this method saves message for current locale, so if locale is changed with setLocale, all messages set from scripting will be lost
	 *
	 * i18n.setI18NMessage('mykey.username.text','my_name')
	 *
	 * @param i18nKey The message key
	 *
	 * @param value They value for the message key.
	 */
```

The sample is unchanged.

### 3.4 Guide section "Changing the language at runtime"

File: `C:\Users\vosti\git_master\gitbook\guides\develop\multi-language-support.md` (hand-written; follow gitbook `AGENTS.md` style and the `servoy-docs` skill: relative links, `info`/`warning` hint meaning, canonical product names). Insert the new section right after the `### Overwriting i18n` section (before `### Separators`), at the same level (`###`), because it builds on setI18NMessage. Exact text:

````markdown
### Changing the language at runtime

You can switch the language of a running client with [i18n.setLocale()](../../reference/servoycore/dev-api/i18n.md#setlocale-language-country). There is no need to restart the client or log in again.

In the NG client the change takes effect right away, also on the form the user is looking at:

* All loaded forms translate their i18n texts again. This covers properties set to an `i18n:` key or with `%%i18n:...%%` tags, also when code set them as `'i18n:key'`.
* Value lists are rebuilt.
* Formats set to an `i18n:` key, like the date format above, are parsed again.
* The browser gets the new locale, so number and date formatting follow it.

Forms that are not loaded yet use the new language when they are created.

**Example:** a user changes their language from English to Dutch in their profile and saves. Call `setLocale` in the save method and the screen switches to Dutch:

```javascript
i18n.setLocale('nl', 'NL');

// text set in code as a translated value keeps the old language, so set it again
elements.lbl_welcome.text = i18n.getI18NMessage('myapp.welcome');
```

{% hint style="warning" %}
Some texts do not follow the new language by themselves:

* Text that code set as an already translated value, for example from `i18n.getI18NMessage()`. Set it again after the change, or set it as `'i18n:key'` so it follows the language.
* Messages set with `i18n.setI18NMessage()`. They belong to the old locale, so set them again for the new one.
{% endhint %}

In the headless client there are no forms to update. All i18n lookups and formats after the call use the new locale.
````

Anchor check: the generated heading is `### setLocale\(language, country\)`, and GitBook slugs like it elsewhere in the guides as `#setsize-width-height` (see `windows-dialogs-and-popups.md`), so `#setlocale-language-country` is the expected anchor. The gitbook-validator run confirms it.

No `SUMMARY.md` change: the page already exists and is registered. No frontmatter change.

## 4. Implementation plan

servoy-client repo (one commit):

1. In `servoy_shared/src/com/servoy/j2db/scripting/JSI18N.java`, replace the JSDoc of `setLocale(String, String)` with the text in 3.1. Use `tools["eclipse-coder"]` edit tools via `execute` (AGENTS.md section 2), not the built-in `edit`.
2. In the same file, replace the JSDoc of `setLocale(String, String, String[])` with the text in 3.2.
3. In the same file, replace the JSDoc of `setI18NMessage(String, String)` with the text in 3.3.
4. Leave the class-level JSDoc (`Modify locale settings dynamically using setLocale(...)`) as is; it is still correct.
5. Run `tools["eclipse-ide"].getCompilationErrors` for `servoy_shared` and fix anything (expected: none, only comments changed).
6. Commit only `JSI18N.java`, subject: `SVY-21901 document runtime effect of i18n.setLocale [ai]`. Stage that file only; another agent works in this checkout.

gitbook repo (separate commit):

7. Add the section from 3.4 to `guides/develop/multi-language-support.md`, between `### Overwriting i18n` and `### Separators`. Do not touch `reference/servoycore/dev-api/i18n.md`.
8. Run the gitbook review agents as the gitbook `AGENTS.md` says (gitbook-validator always; persona-reviewer and seo-geo-reviewer because this is new prose with a link). Fix their findings.
9. Commit only that file, subject: `SVY-21901 add changing the language at runtime to multi-language guide [ai]`.

Regenerating `reference/servoycore/dev-api/i18n.md` from the new JSDoc is the normal doc-generator run, outside this change.

### Tests and verification

No unit tests: this change touches only JSDoc comments and a markdown guide; there is no behaviour to assert. No new tests are added just to have tests.

Checked for an existing documentation test that reads this JSDoc: `servoy_shared.tests` has `documentation/scripting/docs/JSLibDocumentationRuntimeTest` (checks the JS library stubs against Rhino, not `JSI18N`), `documentation/persistence/docs/DesigntimeDocumentationContentSpecTest` (object model) and `util/docvalidator/*` (document validators). None of them reads `JSI18N` JSDoc, so none covers this change. Running `servoy_shared.tests` is still a cheap sanity check that nothing else broke.

Verification:
- `getCompilationErrors` on `servoy_shared` is clean.
- Read back the three changed JSDoc blocks and compare with 3.1-3.3 word for word.
- If a doc generator run is feasible locally (`servoy_doc`, `mvn` in that project), check that the generated `setLocale` entries contain the new description and sample and that the `-` lines and `%%i18n:...%%` render readably. If it is not feasible, say so in the result; the regeneration then happens in the normal doc run.
- gitbook: gitbook-validator passes (syntax, link and anchor to the reference).

## 5. Acceptance criteria

- [ ] Both `setLocale` overloads and their samples in `JSI18N.java` say that in the NG client already shown (all loaded) forms switch to the new language right away, with value lists, i18n formats and the browser locale.
- [ ] Both say what stays unchanged: text set from code as a translated value, messages set with `setI18NMessage`, and that setting the active locale again does nothing (the first-call detail is left out on purpose, decided at spec review).
- [ ] Both say what happens in the headless client. Neither mentions the Smart Client.
- [ ] The text "All forms not yet loaded will change" and the sample warning "already created form elements with i18n text lookup will not change" are gone from both `setLocale` overloads.
- [ ] `setI18NMessage` keeps its startup advice; its first line no longer contradicts `setLocale`.
- [ ] `multi-language-support.md` has a section "Changing the language at runtime" that links to the `setLocale` reference, and the link and anchor pass the gitbook-validator.
- [ ] The generated reference `reference/servoycore/dev-api/i18n.md` is not hand-edited; docs site and Developer tooltip get the same text because both come from the JSDoc.
- [ ] `servoy_shared` compiles without errors; no runtime code changed.
- [ ] Two commits, one per repo, each with `SVY-21901` and ` [ai]` in the subject.

## 6. Out of scope

- Any runtime change to `setLocale`, `NGClient.refreshI18n` or `setI18NMessage` (for example keeping custom messages across a locale change).
- Smart Client behaviour (removed from the docs on purpose in SVY-20146).
- Hand-editing or regenerating `reference/servoycore/dev-api/i18n.md` in this change.
- Per-component documentation of which properties are i18n-aware (depends on each component's `.spec`).
- Other sections of the multi-language guide.

## 7. Open questions

| Question | Owner | Status |
|----------|-------|--------|
| Is the anchor `#setlocale-language-country` what GitBook generates for `### setLocale\(language, country\)`? Assumed from the `#setsize-width-height` pattern in the guides; the gitbook-validator confirms. | Implementer | open |
| Can the `servoy_doc` generator be run locally to preview the generated text? If not, the check is done in the next normal doc generation. | Implementer | open |
| Which properties are i18n-aware is per component spec (triage could not verify each); the text says "i18n texts" and "properties set to an i18n: key", which is true for the standard text properties. | Reviewer | assumed, accepted |
