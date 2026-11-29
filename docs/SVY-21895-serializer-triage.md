# SVY-21895 triage: sender-chosen `javaClass` in the JSON serializer stack (servoy-client)

## Subject

SVY-21895 (Jira security level Private): "rest_ws: unauthenticated unsafe deserialization with sender-chosen javaClass (RCE)".

This report covers the servoy-client half of the fix: `servoy_shared`, `com.servoy.j2db.util.serialize.JSONSerializerWrapper` and the serializers registered by it.

Status: the analysis below was followed by a decision (see "Decision and implementation") and the fix was implemented on lts_2026 first. It is to be cherry-picked to lts_2024 and merged up to lts_2025.

The servoy-extensions half is already done on lts_2024, lts_2025 and lts_2026. Request bodies are decoded after authorization and the charset is restricted. That only limits who can reach the sink.

## Verdict

**Confirmed, and wider than the ticket text.**

- `JSONSerializerWrapper.getClassFromHint` (servoy_shared, `JSONSerializerWrapper.java:181-233`) resolves any sender-supplied `javaClass` with `Class.forName` and no allowlist.
- It is not the only such spot. Two more serializers do the same (see "Other `Class.forName` spots").
- The code is the same on lts_2024, lts_2025 and lts_2026, so one fix can be merged forward without conflicts in the serializer.
- Recommendation: a hybrid (strict by default, with an escape hatch). The decision has been taken, see "Decision and implementation" at the end.

## Reported problem

A customer pentest reports unauthenticated RCE through rest_ws. The sender picks the class through `javaClass`. The class is instantiated and its setters are called with body values, which enables gadget chains. A WAF bypass using an unusual request charset was used.

## Root-cause assessment

1. `JSONSerializerWrapper.getSerializer()` builds an anonymous jabsorb `JSONSerializer`. Its `getClassFromHint` override (`JSONSerializerWrapper.java:181-233`) does:
   - `Class.forName(className)` on the JSON `javaClass` value (`:193-194`).
   - `Class.forName("[L" + ... + ";")` for arrays, built from the first element's hint (`:219-225`).
2. `BeanSerializer` is registered first, as the least specific serializer (`:240`). Any bean-like class on the classpath can be instantiated and have its setters called.
3. `Class.forName(name)` also runs static initializers. So even a class that is later rejected has already been initialized. A fix must check the name before loading, or load with `initialize=false`.
4. The recursion matters. Bean fields are unmarshalled through the same `JSONSerializer`, so a nested `javaClass` goes through the same hook. A single check in `getClassFromHint` covers the nested case. It does not cover the separate `Class.forName` calls listed below.
5. The override is Servoy's own. The last change to this logic was SVY-8146 (jabsorb 1.3.2, 2015-04-20, commit f3f5cce35). The jabsorb dependency is a Servoy fork (`com.servoy:jabsorb`). I did not inspect it.

## Ticket premise check

- "RestWSServlet.decode() passes the body to `JSONSerializerWrapper.fromJSON()`": confirmed. The JSON case is at `servoy-extensions/.../RestWSServlet.java:1331`. The XML case is at `:1334` and goes through `fromJSON(JSONObject)`, so it is equally affected.
- "No allowlist in `getClassFromHint`": confirmed.
- Not in the ticket: `NativeObjectSerializer` and `QueryBuilderSerializer` resolve classes themselves.
- Not in the ticket: the same serializer is reachable from the headless-client RPC path (`HeadlessServerPlugin.executeMethod`, `HeadlessServerPlugin.java:220`) and from the authenticator path (`ApplicationServer.java:1265`).
- Not verified: I read only the start of the Jira description. I did not read the comments.

## Call sites

Scope searched: servoy-client (servoy_shared, servoy_ngclient, servoy_headless_client, servoy_base), `server/` (`j2db_server`), servoy-extensions `src`, servoy-eclipse. servoy_base and servoy_headless_client have no hits. servoy-eclipse has only the `STRING_SERIALIZER_NAME` constant. `DesignerPreferences` imports `org.jabsorb.JSONSerializer` but I did not read how it is used.

`JSONConverter` is a thin wrapper that creates `new JSONSerializerWrapper(true)` (`JSONConverter.java:46-53`).

| # | Call site | Entry | Input source | External party can reach it? | Relies on hints today? |
|---|-----------|-------|--------------|------------------------------|------------------------|
| 1 | `rest_ws` `RestWSServlet.decode` (`:1331`, `:1334`), via `RestWSPlugin.getJSONSerializer()` (`new JSONSerializerWrapper(false)`) | `fromJSON(String)`, `fromJSON(JSONObject)` | HTTP request body, JSON or XML converted to JSON | Yes. Anonymous when the solution allows it, otherwise authenticated users. | Only if a client sends them. Servoy's own `toJSON` output is sent back from the same plugin, so round-tripping clients may echo hints. |
| 2 | serialize plugin `SerializeProvider.js_fromJSON` (`:71`) | `fromJSON(dbmgr, String)` | Solution code (`plugins.serialize.fromJSON`) | Only if the solution passes untrusted data, for example an HTTP body, a message or a file | Yes, for data produced by `plugins.serialize.toJSON` |
| 3 | serialize plugin `StringSerializer.convertFromJSON` (`:54`) | `fromJSON(dbmgr, String)` | Database column value (column converter) | Anyone who can write the column. For example another app on the same DB, or a column filled from user input. | Yes. Stored data carries hints. |
| 4 | serialize plugin `BlobSerializer` (`:42`) | `fromJSON(dbmgr, String)` | Database blob (UTF-8 JSON) | Same as #3 | Yes |
| 5 | `FoundSetManager.replaceValuesWithSerializedString` (`:3332`) | `toJSON` only | Stored procedure results | n/a (marshall only) | Writes hints |
| 6 | `JSONConverter.convertFromJSON` in `ClientState.authenticate` (`:538-562`) | `fromJSON(dbmgr, String)` | Authenticator solution's return value, produced server-side by `new JSONConverter(...).convertToJSON(authResult)` (`ApplicationServer.java:1358`) | Not directly. The authenticator solution is developer-defined. Not verified: whether the string passes any untrusted hop (RMI) in a client/server split. | Yes (marshalled by the same stack) |
| 7 | `ApplicationServer.java:1265` `new JSONConverter().convertFromJSON(credentials.getJscredentials())` | `fromJSON` | Credentials sent by the client for authentication | Yes, if the RMI/HTTP endpoint is reachable. This is the pre-authentication path. Not verified how the string reaches the server. | Yes, normally written by `ClientState.authenticate` |
| 8 | `HeadlessServerPlugin.executeMethod` (`:220`, `:312`) | `convertFromJSON(dbmgr, String)` | Arguments from a remote headless client (RMI service `IHeadlessServer`) | Anyone who can call that remote service. Not verified how it is secured. | Yes (`JSClient` marshals with the same stack) |
| 9 | `JSClient` (`:177`, `:200`, `:408`, `:464`) | `convertFromJSON` | Return values from the headless server | The server side is trusted by the caller, in principle | Yes |
| 10 | `HttpPlugin.getJSONConverter` / `BaseRequest.java:653` | `convertFromJSON(convertToJSON(x))` | Round trip of an object already in memory | No (data never leaves the process) | Writes then reads its own hints |
| 11 | `RhinoConversion.java:309, 393` (ngclient) | `convertToJSONValue` only | Component property writes from solution code | n/a (marshall only) | Writes hints |
| 12 | `MapPropertyType.fromDesignToRhinoValue` (`:331`) | `convertFromJSON(Object)` | Web component property JSON from a solution design (`.frm` data) | Only whoever can change the solution metadata. Not a network input. | Possibly, in old designs |
| 13 | `NativeObjectSerializer.getUnmarshalled` (`:227-272`) | own `Class.forName` | Nested values in any of the above | Same as the enclosing entry | Hints for nested objects (legacy) |
| 14 | Tests: `QueryTest.java` (4 uses), `JSONSerializerTest`, `StringSerializerTest`, `SerializePluginTest`, `RestWSServletAuthBeforeBodyTest` (subclasses the wrapper) | n/a | n/a | n/a | n/a |

No subclass of `JSONSerializerWrapper` exists in production code. The only subclass is the test `CountingSerializer`. No other code instantiates `org.jabsorb.JSONSerializer` directly in the places I searched.

Direct callers of `getSerializer()` can only be subclasses, because it is `protected`.

## Hints that Servoy itself produces

The candidate allowlist. Verified against the jabsorb source (`D:\git\jabsorb`, master): `DateSerializer` accepts `java.util.Date`, `java.sql.Timestamp`, `java.sql.Time` and `java.sql.Date`. The list, set, map and dictionary serializers hard-code the class names they create (`ArrayList`, `LinkedList`, `Vector`, `HashMap`, `LinkedHashMap`, `TreeMap`, `HashSet`, `LinkedHashSet`, `TreeSet`, `Hashtable` and their interface/abstract names). `DateSerializer.unmarshall` also does its own `Class.forName` on the hint, but only acts on the four date classes. The `.m2` jar (1.3.2.s5) and the installer jar (1.3.3.s1) were not compared with that source.

| Source | Hint written |
|--------|--------------|
| Strings, numbers, booleans, `BigDecimal`, `BigInteger` | None (primitives) |
| `byte[]` with `handleByteArrays=true` (`StringByteArraySerializer.java:57`) | `[B` (`byte[].class.getName()`) |
| Dates (`ServoyDateSerializer`, extends jabsorb `DateSerializer`; `GregorianCalendar` is converted to a date) | `java.util.Date` (jabsorb), possibly `java.sql.Timestamp` / `java.sql.Date` (jabsorb). To confirm. |
| `List`, `Set`, `Map`, `Dictionary` serializers | `java.util.ArrayList`, `LinkedList`, `HashSet`, `HashMap`, `LinkedHashMap`, `TreeMap`, `Hashtable`, and similar (jabsorb). To confirm the exact set, taken from the runtime class of the marshalled value. |
| Arrays (`ArraySerializer`) | No hint on marshall in the "simple format" kept since 2011 (commit 6591a95a0). `getClassFromHint` builds array types only from element hints. |
| `NativeObject`, `NativeArray`, `JSMap` (`NativeObjectSerializer`) | None on marshall for new data. The "legacy" branch (`:162-177`) strips `javaClass` and a `_` key prefix. `org.mozilla.javascript.Undefined` appears as a hint (`:247`). |
| `QBSelect` (`QueryBuilderSerializer.java:113`) | `com.servoy.j2db.querybuilder.impl.QBSelect`, only when `getMarshallClassHints()` is on. Unmarshall also accepts only this name (`:146`). |
| Other beans via `BeanSerializer` | The runtime class name of any bean. This is the open-ended part. Examples seen in the stack: `JSDataSet`, `BufferedDataSet`, `ServoyJSONObject`, `ServoyJSONArray`. Not verified: which Servoy types actually get written as beans in practice. |

Servoy-type candidates to verify before the allowlist is final: `JSDataSet`, `BufferedDataSet`, `Credentials`-related result objects returned by authenticators, `java.util.Date` subclasses, and `Undefined`. Commit history mentions `JSDataSet` (192530ca4) and `BufferedDataSet` (4dff112d0) as serialized through this stack.

## Backward compatibility

- Stored data (#3, #4) was written by `toJSON` and can contain hints for any bean. Customers may have serialized their own Java beans, plugin objects or `JSDataSet` values. A strict default would make `fromJSON` throw `UnmarshallException` for those rows. The data would not be lost, but reading would fail.
- The risk is highest for beans from third-party plugins. It is lowest for dates, maps, lists and native objects.
- A mitigation that keeps stored data readable: log (do not fail) in a first release, then enforce. That does not fix the vulnerability in the meantime, so it is not suitable for the security fix itself.
- A legacy switch (a system property, or a Servoy property) that restores the old behaviour per installation covers the rest. This is what the hybrid below relies on.
- The data-types question needs a decision from you (see questions).

## Other `Class.forName` spots in this stack

| Location | Behaviour | Risk |
|----------|-----------|------|
| `JSONSerializerWrapper.java:193-194`, `:223`, `:225` | Main sink (above) | High |
| `NativeObjectSerializer.java:253` (`getUnmarshalled`) | `Class.forName(classHint)` for any nested object that has a `javaClass`. Then `ser.unmarshall(state, clazz, json)`, which can select `BeanSerializer`. | High. It is a second, independent sink. It bypasses a fix made only in `getClassFromHint`. |
| `QueryBuilderSerializer.java:179` | `Class.forName(jso.getString("javaClass"))` inside `unmarshall`. Only reached after `tryUnmarshall` accepted the name, and it only acts when the class equals `QBSelect` (`:191`). | Low, but it still loads and initializes an arbitrary class if `unmarshall` is called directly. Should be replaced with a constant. |
| `QueryBuilderSerializer.getXstream()` (`:222-229`) | XStream with `allowTypesByWildcard` limited to the query package. | Already restricted. Not verified: which XStream version is bundled and whether other default allow rules apply. |

## Approaches considered

**A. Allowlist as the default (all callers)**
- Pros:
  - Secure by default. Covers every current and future caller, including the pre-auth paths #7 and #8 that are not rest_ws.
  - One place to maintain.
- Cons:
  - Can break stored data and customers who serialize their own beans (#3, #4).
  - Behaviour change in lts branches, which are meant to be stable.

**B. Opt-in (only rest_ws turns it on)**
- Pros:
  - No effect on stored data or existing solutions.
  - Smallest change.
- Cons:
  - The unsafe path stays the default. Items #2, #7 and #8 remain exposed. #7 and #8 are network-reachable.
  - Easy to forget on new callers.
  - Leaves the separate `NativeObjectSerializer` sink unless that is also made aware of the mode.

**C. Hybrid (recommended)**
- Strict resolution by default for every instance, using an allowlist of the types Servoy produces.
- A documented extension point so customers and plugins can register more class names or prefixes. Possibly a legacy property to switch the check back to warn-only per installation.
- A stricter "untrusted input" profile for rest_ws: no `javaClass` accepted at all for external bodies (hints ignored, so the object is built as a plain JS object or map).
- Pros:
  - Closes #1, #2, #7 and #8 together.
  - rest_ws gets the strongest protection, because REST clients should not need Java hints at all.
  - The escape hatch limits the damage for stored beans.
- Cons:
  - More code and a new setting to document.
  - Customers with custom beans must configure the extension point after upgrading.

## Recommendation

Hybrid (C), implemented in one place:

1. Add a class-name check that every resolution path calls: `getClassFromHint` (main sink and array branch), `NativeObjectSerializer.getUnmarshalled`, and `QueryBuilderSerializer.unmarshall`. Check the name before loading. Where a class is still loaded, use `Class.forName(name, false, loader)` so static initializers do not run.
2. Default allowlist (to be confirmed against the fork, see the table above):
   - `byte[]` (`[B`), `Object[]` and the array forms of allowed types.
   - `java.util.Date`, and the `java.sql` date types if the fork writes them.
   - The `java.util` collections and maps listed above.
   - `org.mozilla.javascript.Undefined`.
   - `com.servoy.j2db.querybuilder.impl.QBSelect`.
   - The Servoy data types that really round-trip (`JSDataSet`, `BufferedDataSet`, and so on, once verified).
   - Native types handled by `NativeObjectSerializer`.
3. Add an extension point: an API on the wrapper (or a registry) to add class names or package prefixes, and a documented property for installations that must keep legacy data readable.
4. Add an untrusted-input entry point or constructor flag for rest_ws that rejects any `javaClass` (not only unlisted ones). rest_ws would use it in `RestWSPlugin.getJSONSerializer()`. This needs a small servoy-extensions change.
5. Keep error messages generic. The current message echoes the class name (`:198`, `:258`) and gives senders a class-existence oracle. The ticket's 500 versus 404 difference is exactly that.
6. Do it on lts_2024 first and merge forward. The serializer files are identical on lts_2024 and lts_2025, so conflicts are not expected.
7. Add tests: one allowed round trip per type in the list, and rejection tests for a non-listed class (a neutral test class, no exploit payloads).

## Git history findings

- `servoy_shared/.../util/serialize/` has the same last five commits on lts_2024 and lts_2025. `git diff` between the two branches on that directory is empty.
- Between lts_2025 and lts_2026 the only difference in that directory is `MapSerializer.java` (105 lines changed in and out, from the "Introduce end-of-line normalization" commit ebcb17651). `JSONSerializerWrapper.java` is identical on all three branches.
- Last functional change to `JSONSerializerWrapper.java`: 1c1d278c0 (2018-06-04, SVY-12493, array support for stored-procedure datasources). Before that: 8411f12bd (2018-05-25, SVY-12464, `GregorianCalendar` serialized as a date) and f3f5cce35 (2015-04-20, SVY-8146, jabsorb 1.3.2). The `Class.forName` was introduced or reworked in f3f5cce35 per `git log -S`.
- The same seven servoy-client files use these classes on all three branches. Callers `ClientState.java` and `FoundSetManager.java` differ between branches (55/11 and 334/241 changed lines between lts_2024 and lts_2025), and `RhinoConversion.java` differs between lts_2025 and lts_2026 (461/468, apparently line-ending churn). I did not inspect those diffs. They could affect how a merge applies there, not the serializer.
- servoy-extensions: `RestWSPlugin.java`, `SerializePlugin.java` and `SerializeProvider.java` differ between lts_2024 and lts_2026 (43 lines in total). I did not read those diffs.
- Not checked: the `servoy_headless_client` module for other users (grep found none), and runtime behaviour of the `Settings` lookup in a running developer or server. The jabsorb source in `D:\git\jabsorb` (master) was read afterwards; it was not compared with the 1.3.2.s5 jar in `.m2` or the 1.3.3.s1 jar in the installers.

## Decision and implementation

Decided after the questions below were answered:

- Hybrid, one allowlist for every caller. No special rest_ws profile: rest_ws, the serialize plugin, credentials and headless all use the same allowlist. If a customer scenario needs more classes, they allow them with the property.
- The allowlist is visible and extendable through the property `servoy.json.allowed.classes`, as a Servoy property (`servoy.properties`) or as a system property (`-D`). The value is a comma, semicolon or whitespace separated list of full class names. An entry ending in `.*` allows a whole package.
- A refused hint logs a `SECURITY WARNING` at warn level with the full class name and the instruction to add it to the property, and a note not to allow it if it was not expected. The exception message to the sender is the same for a refused and a missing class.
- The same code goes on all lts releases: implemented first on lts_2026 with the Eclipse tools and the j2db_test setup, then cherry-picked to lts_2024 and merged up to lts_2025.

Implemented:

- `JSONClassAllowList` (new, `servoy_shared`): default allowlist, property parsing, `isAllowed`, `loadAllowedClass`.
- The three `Class.forName` spots now go through it: `JSONSerializerWrapper.getClassFromHint`, `NativeObjectSerializer.getUnmarshalled`, `QueryBuilderSerializer.unmarshall`.
- `JSONClassAllowListTest` (new, `j2db_test`, added to `AllUtilTests`): refused top-level, nested and array hints, the property and package prefix, identical error messages, round trips of the known types.
- The default allowlist contains primitives and number wrappers, `Date` and the `java.sql` date types, the `java.util` collections that jabsorb creates, `NativeObject`, `NativeArray`, `ServoyNativeArray`, `Undefined`, `JSMap`, `QBSelect`, `JSDataSet` and `BufferedDataSet`, plus arrays of allowed types.

Verification on lts_2026: workspace build without errors; `JSONClassAllowListTest` (9), `JSONSerializerTest` (3) and `QueryTest` (18) pass.

Open points:

- Not checked which other Servoy classes are written as bean hints in real data. If a customer reports a refused Servoy class, add it to the default list.
- `Dictionary`/`Hashtable` and a few abstract names are on the list because jabsorb can create them; the Servoy serializers do not write them today.
- The `Settings` lookup was only exercised through the system property in the unit tests.
- Follow-up in servoy-extensions is not needed for this design (no rest_ws-specific profile). The release notes should mention the new property.

## Decision questions (original, answered above)

1. Default or opt-in: do you agree with the hybrid (strict by default, extension point, stricter rest_ws profile)? Or do you want opt-in only (B), accepting that #2, #7 and #8 stay exposed?
2. Compatibility: should the first release of the fix enforce strictly right away, or should lts_2024 and lts_2025 ship with a legacy switch that is off by default (strict) but documented? Or on by default (warn-only) in the older branches?
3. Stored data: do we know of customers who store arbitrary beans through the serialize plugin or a StringSerializer column converter? If yes, we need the extension point documented in the release notes.
4. rest_ws profile: is rejecting every `javaClass` in REST bodies acceptable, or does some client of rest_ws rely on hints? That decides whether the stricter profile is "no hints" or just "the normal allowlist".
5. Pre-auth paths #7 (credentials) and #8 (headless client RPC): should they get the same strict mode in this case, or be handled in a follow-up case after checking how those endpoints are secured?
6. Scope: are `NativeObjectSerializer` and `QueryBuilderSerializer` in this case, or separate cases? I recommend this case, because fixing only `getClassFromHint` leaves a working bypass.
7. Branches and cases: do you want one case with merge-forward from lts_2024, or per-branch cases? And do you want the servoy-extensions follow-up (rest_ws using the untrusted entry point) in the same case?
8. Confirm the allowlist: shall I verify the jabsorb fork's hints with a round-trip test harness first (a test that marshalls each type and prints the hints) before the list is fixed?
