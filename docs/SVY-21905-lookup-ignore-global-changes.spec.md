# Spec: SVY-21905 — Column values overwritten when lookup's global relation's variable changes

## 1. Goal
A global or scope variable change must no longer re-run a column's auto-enter lookup and overwrite the stored value on the selected record. Re-lookup stays in place when a record column that the lookup relation depends on changes. The fix is applied in both runtime code paths: the shared `DataAdapterList`/`RelookupAdapter` (smart and headless client) and the NG client `DataAdapterList`. Fix versions: 2026.12 and 2026.3.3 LTS.

## 2. Background

### 2.1 Reported scenario
Column `orders.shipcity` has an auto-enter lookup `customers$country.city`. The relation `customers$country` uses a global variable as its primary data provider. With an order record selected and `shipcity` already filled, changing the global variable re-runs the lookup and overwrites `shipcity`. The reporter expects a lookup to run once, on record creation (`SQLSheet.processCopyValues`), and not each time relation criteria change.

### 2.2 Current behaviour (user question: is this the right repo? Yes)
The re-lookup logic lives only in this repository, in two separate code paths.

- `servoy_shared/src/com/servoy/j2db/dataprocessing/DataAdapterList.java` (about lines 202-272). For each column with `ColumnInfo.LOOKUP_VALUE_AUTO_ENTER`, it takes the last relation of the lookup path. It then builds a `Set<String> dataProviderIDs` from `relation.getPrimaryDataProviders(fs)`. Variable-scope ids (`ScopesUtils.isVariableScope`) are added unprefixed. Record columns are prefixed with the earlier relation names. A `RelookupAdapter` is stored under `"LA:" + lookup`. `addDataAdaptersForRelationSequence(la, relations, relations.length - 1)` registers the other relations. The list registers itself as a modification listener on the form scope and scopes scope, which is how global changes reach the adapter.
- `RelookupAdapter.valueChangedImpl` (about lines 119-147). If the changed name is in `dataProviderIDs` and the value differs from `oldValues`, it calls `state.startEditing()` and then `state.setValue(column, state.getValue(lookup))`.
- `servoy_ngclient/src/com/servoy/j2db/server/ngclient/DataAdapterList.java`. The constructor (lines 133-194) fills `lookupDependency`, a `Map<String, List<Pair<column, lookup>>>` keyed by primary dataprovider name. Variable-scope names are included unprefixed. `valueChanged(ModificationEvent)` (about lines 894-910) checks `lookupDependency.containsKey(e.getName())`, and that the event is global (`e.getRecord() == null`) or concerns this record. It then runs `record.startEditing()` and `record.setValue(column, record.getValue(lookup))`.

Neither path checks whether the record is new, or whether the changed provider is a variable. A global variable change is not tied to a record. It fires on whatever record is selected, so persisted data of an unrelated, existing record is overwritten.

`foundset.relookup()` and `controller.relookup()` (`FoundSet.java` about 1820-1836) are the explicit manual trigger.

### 2.3 Git history
The worktree history is squashed. No introducing commit was found. `RelookupAdapter` has a 2010 header (`@author jblok`), so this is long-standing by-design behaviour and not a recent regression. No earlier spec exists in `docs/`. See `docs/SVY-21905-triage.md`.

### 2.3b Scope decision (smart client / headless client)
`servoy_smart_client` is still part of lts_2026 (root `pom.xml` module). `DataRenderer` and `TableView` (smart) and `WebDataRenderer` and `WebCellBasedView` (headless) all build the shared `servoy_shared` `DataAdapterList`. The smart client is not a target of this fix and gets no dedicated change or verification. The headless client may still need the fix. Both receive the `servoy_shared` change as a side effect, which is accepted. The change in `servoy_shared` stays as designed in 3.1, and manual verification focuses on the NG and headless clients.

### 2.4 Approved approach
Approach 1 from triage: ignore global/scope variable changes for lookup re-evaluation. Keep the existing re-lookup on record-column changes. Approaches 2 (new records only), 3 (remove all relookup) and 4 (no change) were rejected.

## 3. Design

### 3.1 servoy_shared: DataAdapterList (smart and headless client)
In the relookup block, in the loop over `dps`, skip dataproviders where `ScopesUtils.isVariableScope(dp.getDataProviderID())` is true, next to the existing `LiteralDataprovider` skip. The `isVariableScope` branch that sets an unprefixed `dataProviderID` then becomes unreachable and is removed. The prefix logic stays for record columns.

- Keep creating the `RelookupAdapter` and calling `addDataAdaptersForRelationSequence(...)` even if `dataProviderIDs` ends up empty. This keeps `addDataProviderId(...)` bookkeeping and relation-sequence listeners unchanged, and the adapter is a harmless no-op for variable changes. An alternative is to skip the adapter when the set is empty, but this is riskier because the earlier relations in the sequence still need their listeners. Prefer the first option.
- Defense in depth (decided after code review: implemented): `RelookupAdapter.valueChangedImpl` now only re-runs the lookup when `e.getRecord() != null && e.getRecord() == state`. A record-less event is a global/scope variable change. This also covers a nested lookup (`relA.relB.col`) whose earlier relation `relA` uses a global: the `DataAdapter` chain then forwards the global's change with a null record. Record-column events always carry their record (`Record`/`Row` fire `ModificationEvent(name, value, this)`), so those are unaffected.

### 3.2 servoy_ngclient: DataAdapterList
- In the constructor loop over `dps`, `continue` when `ScopesUtils.isVariableScope(dp.getDataProviderID())`, so variable names never enter `lookupDependency`. Remove the now-dead unprefixed branch.
- In `valueChanged(ModificationEvent)`, do not change the relookup branch logic beyond what follows from the map change. Optionally tighten the relookup condition so it requires `e.getRecord() != null` (a global event is never a valid trigger). Verify against the existing condition when editing, because `e.getRecord() == null` was previously accepted to support globals.
- Do not touch `createRelationListeners()` or `pushChangedValues` in `valueChanged`. They are needed for relation refresh when a global changes, and they must keep working.

### 3.3 Behaviour change and documentation
- A global or scope variable used in the relation of a lookup no longer refreshes the looked-up column. Users who need this call `foundset.relookup()` (or `controller.relookup()`) explicitly.
- Add a release-note entry. Product owner confirmation is advisable before backporting to the LTS (see Open questions).

### 3.4 Testing plan
- `servoy_ngclient.tests` (fragment of `servoy_ngclient`) exists and can access package-private members. Add a JUnit test for the NG `DataAdapterList` that checks `lookupDependency` building. Feasibility depends on mocking `IWebFormController`, `ITable`/`Column`/`ColumnInfo`, `FlattenedSolution.getRelationSequence` and `Relation.getPrimaryDataProviders`. First look for existing helpers in that fragment. If full construction is too heavy, extract the dependency-collecting loop into a small package-private helper that takes the relation's primary dataproviders and prefix, and unit-test that.
  - Case A: relation with a global primary dataprovider (`globals.x`/`scopes.s.x`): `lookupDependency` has no entry for it.
  - Case B: relation with a record column: the entry exists as before (including the prefixed form for nested relations).
  - Case C: mixed global and column: only the column is registered.
  - Case D: `valueChanged` with a global event does not call `setValue` on the lookup column (needs a mock record).
- `servoy_shared` has no dedicated test fragment in this repo, so a unit test is only feasible if a test fragment or a test location is added, which is out of scope. Plan a manual check instead (smart client or headless web client): the scenario in 2.1 with `testLookup.servoy`. If the helper approach is used in 3.1, it could be covered later in a test fragment.
- Manual verification: NG client and smart client with the reporter's solution. Changing the global must leave `shipcity` unchanged. Changing a record column used by the relation (for example `orders.customerid`) must still refresh the lookup. Creating a record must still fill the lookup via `processCopyValues`. Calling `foundset.relookup()` still works.

## 4. Implementation plan
1. `servoy_shared/.../dataprocessing/DataAdapterList.java`: skip variable-scope primary dataproviders when building `dataProviderIDs` (3.1); remove the dead branch.
2. Read `RelookupAdapter.valueChangedImpl`. Optionally add a null-record early return (3.1) if it is safe.
3. `servoy_ngclient/.../DataAdapterList.java`: skip variable-scope dataproviders when filling `lookupDependency` (3.2). Optionally tighten the `valueChanged` condition. Leave `createRelationListeners()` and `pushChangedValues` as they are.
4. Add unit tests in `servoy_ngclient.tests` as described in 3.4, following the package structure and style already in the fragment. No MANIFEST changes are expected. If the fragment lacks a needed import, add it with `Import-Package` or `Require-Bundle` in the test fragment only.
5. Run `getCompilationErrors`, fix issues, run the new tests. Check that Spotbugs top-two severity levels are clean in the modified code.
6. Add a release-note line. Commit message: `SVY-21905 ignore global variable changes for lookup relookup [ai]`.

## 5. Acceptance criteria
- [ ] Changing a global/scope variable used as primary dataprovider of a lookup relation does not modify the lookup column on the selected record, in the NG client.
- [ ] The same holds in the smart client and headless client (`servoy_shared` path).
- [ ] Changing a record column used by the lookup relation still triggers re-lookup in all clients, including nested relation prefixes.
- [ ] Lookup on record creation (`processCopyValues`) is unchanged.
- [ ] `foundset.relookup()` / `controller.relookup()` still work.
- [ ] `createRelationListeners()` and `pushChangedValues` behaviour in the NG `valueChanged` is unchanged, so related foundsets still refresh when a global changes.
- [ ] New unit tests in `servoy_ngclient.tests` pass. There are no compilation errors and no new top-severity Spotbugs findings.

## 6. Out of scope
- Restricting re-lookup to new (unsaved) records (approach 2), or removing relookup listeners altogether (approach 3).
- Changes to Angular/TiNG client code or servoy-eclipse. The client only renders values.
- Changing `processCopyValues` or `FoundSet.relookup()`.
- A new test fragment for `servoy_shared`.

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Product owner confirmation that global variable changes never trigger lookups, before backporting to 2026.3.3 LTS | Product owner | open |
| Does any customer rely on a global variable refreshing a lookup? Release-note and point to `foundset.relookup()` | Product owner / support | open |
| Add the null-record early return in `RelookupAdapter` (defense in depth) or rely on the registration change alone? | Developer | open |
