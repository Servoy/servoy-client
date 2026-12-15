# Triage Report — SVY-21901

**Subject:** i18n.setLocale documentation: say that NG client updates forms already shown

**Verdict:** PROCEED

## Reported problem

The JSDoc of both `i18n.setLocale` overloads says "All forms not yet loaded will change (execute this in solution startup or first form)", and the sample warns "already created form elements with i18n text lookup will not change". That text is generated into the API reference (gitbook `reference/servoycore/dev-api/i18n.md`) and shown as the Developer tooltip. In the NG client, forms that are already shown do switch language. The hand-written guide `gitbook/guides/develop/multi-language-support.md` has no section on switching language at runtime (its sections: Overview, Definition, Usage, Key names, Date Format, Overwriting i18n, Separators, Configuration, Save Action, Localized Formatting, Timezones).

The ticket is a documentation task, no code change to runtime behaviour is requested.

## Root-cause assessment

The JSDoc predates the NG runtime-switch support and was never updated. Verified in source:

**Entry point** — `servoy_shared/.../scripting/JSI18N.java` lines 104-129 and 156-205: both overloads only build a `Locale` and call `application.setLocale(...)`. All behaviour is in the client implementation.

**NG client** — `servoy_ngclient/.../ngclient/NGClient.java` `setLocale` (l. 272-280) calls `super.setLocale` and, only when a locale was already set and it differs, `refreshI18n()` (l. 282-311), which:
1. Sends `setLocale(language, country)` to the browser application service (browser-side locale: number/date formatting, calendar texts), unless language and country are both empty.
2. `ComponentFactory.flushAllValueLists(this, false)` — value lists are rebuilt with the new locale.
3. For every **cached** form controller (`getFormManager().getCachedFormControllers()`, so shown and hidden-but-loaded forms), for every `WebFormComponent`, `NGUtils.resetI18NProperties` (`utils/NGUtils.java` l. 228-238) re-evaluates each property whose type is `II18NPropertyType`:
   - tagstring properties (`TagStringPropertyType.resetI18nValue` l. 362-373): only values that are an `II18NValue`, i.e. that were created from an `i18n:` key or contain `%%i18n:...%%`, are re-translated from the stored key. Plain strings are returned unchanged.
   - format properties (`FormatTypeSabloValue.resetI18nValue` l. 521-529): re-parsed only if the format design value starts with `i18n:`.
   - valuelist properties (`ValueListTypeSabloValue.resetI18nValue` l. 949-955): rebuilt and fully re-sent.
   - nested component, custom object and custom array properties recurse (`ComponentPropertyType`, `ComponentTypeSabloValue.resetI18nValue`, `NGCustomJSONObjectType`, `NGCustomJSONArrayType`).
   - `NGClient.refreshI18NMessages` (l. 262-269) also calls `refreshI18n()`.

What stays unchanged in the NG client (from the same code):
- Text set from code as an already translated literal, e.g. `elements.lbl.text = i18n.getI18NMessage('key')`: a plain `BasicTagStringTypeSabloValue`, not `II18NValue`, so kept. Note: text set from code as `'i18n:key'` *is* re-translated, because `toSabloComponentValue(Object rhinoValue, ...)` (l. 325-343) goes through `createNewTagStringTypeSabloValue`, which creates a `BasicI18NTagStringTypeSabloValue`/`I18NTagStringTypeSabloValue` holding the key (l. 171, 183-187, 204-207).
- Properties whose type is not `II18NPropertyType` (e.g. plain string properties, dataprovider values; `DataproviderTypeSabloValue` translates `i18n:` values only when the value is (re)computed, l. 585-609, not on `setLocale`). Not verified per component spec: which component properties use which type depends on each component's `.spec`.
- Messages set with `i18n.setI18NMessage`: `AbstractApplication.setI18NMessage` (headless_client l. 411-429) writes into the `Properties` cached for the *current* locale; `getMessages(loc)` (l. 498-520) loads a fresh set for a new locale without those custom messages. So after a switch they are not there for the new language (the existing setI18NMessage sample already says "if locale is changed with setLocale, all messages set from scripting will be lost"). The startup advice stays valid there.
- The first call when no locale was set yet (`locale == null`) triggers no refresh (`send` is false), and a call with the same locale is a no-op.
- Forms not yet created simply use the new locale when they are created.

**Headless client** — `servoy_headless_client/.../AbstractApplication.setLocale` (l. 534-540): sets the field and fires a `locale` property change (`PluginManager` l. 737 forwards it to plugins). No UI exists; every later `getI18NMessage` / format lookup uses the new locale (`getI18NMessage(key,args)` l. 382 uses `getLocale()`). `DebugHeadlessClient.setLocale` only adds a change check before `super`.

**Smart Client** — not in this repo (no `J2DBClient` / Swing form manager in servoy-client or servoy-eclipse); the Smart Client references were removed from the docs on purpose in SVY-20146 (ed2d13d13). The old "forms not yet loaded" text describes that legacy behaviour. Recommendation: do not document Smart Client behaviour.

## Ticket premise check

The premise holds: the JSDoc claim is wrong for the NG client, backed by `NGClient.refreshI18n`. Two refinements for the writer:
- "text set from code keeps its old text" is true only for literal (already translated) text; text set from code as `i18n:key` follows the new language.
- Updated are all loaded (cached) forms, not just the visible one.

Fixing the reference must happen in `JSI18N.java` JSDoc (generated tree `reference/servoycore/` must never be hand-edited, per gitbook `AGENTS.md` l. 82); the guide section goes in the hand-written `guides/develop/multi-language-support.md`. Regenerating the reference so docs site and tooltip match is a doc-generator run, both come from the same JSDoc.

## Approaches considered

1. Rewrite the JSDoc of both `setLocale` overloads and their samples in `JSI18N.java` (per client: NG refreshes loaded forms, value lists, i18n formats and browser locale; headless just uses the new locale for later lookups; list what is not refreshed), adjust the `setI18NMessage` JSDoc wording to stay consistent, then add a "Changing the language at runtime" section to the multi-language guide that links to the reference. — pros: meets all acceptance criteria, one source for site and tooltip. cons: two repos; reference needs a regeneration run.
2. Only add the guide section. — pros: one repo. cons: the wrong JSDoc stays in tooltip and reference, fails the criteria.
3. No code change. — pros: none beyond zero effort. cons: the documentation stays factually wrong for the main client and keeps causing unneeded restarts/re-logins.

## Recommendation

PROCEED with approach 1. JSDoc only in `servoy_shared/src/com/servoy/j2db/scripting/JSI18N.java` (`setLocale` x2, optionally the `setI18NMessage` "All forms not yet loaded" sentence), plus a new section in `gitbook/guides/develop/multi-language-support.md`. No runtime code change, no tests needed beyond the doc generation building.

## Git history findings

- NG runtime switch was added in SVY-10795 (fb28d45a6, 1df8be665, 15038d304, Feb 2017), value lists/formats in SVY-10896 (7938b726e, 96b918bf5), child components in SVY-10900 (040ee470d), custom value list fix SVY-12858 (7b837d592), refresh after switch-server SVY-14114 (1ebc1bd09, 2019).
- The `setLocale` JSDoc lines were never updated for that; last touches are unrelated doc passes (ed2d13d13 SVY-20146 removing Smart Client references, d9c28d5f7, 26c56ac60, 26d293066).
