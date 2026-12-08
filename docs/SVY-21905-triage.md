# Triage Report — SVY-21905

**Subject:** Column values overwritten when lookup's global relation's variable changes

**Verdict:** PROCEED

## Reported problem
A column (`orders.shipcity`) has an auto-enter "lookup" whose value is `customers$country.city`. The relation `customers$country` has a global variable as its primary data provider. With an order record selected and `shipcity` already filled, changing the global variable makes the lookup run again. It overwrites the stored `shipcity`. The reporter expects a lookup to run once, when the record is created, and not whenever relation criteria change.

The ticket proposes no fix, only the expected behaviour. I downloaded no attachment. The description of the example solution (`testLookup.servoy`) was enough, and the code path below explains the symptom. Fix versions are 2026.12 and 2026.3.3 LTS.

## Is this the right repository? (user question)
**Yes. This repository (servoy-client / Servoy runtime) is the right place.** The re-lookup logic is runtime code in two bundles of this repo. It does not live in servoy-eclipse, sablo, servoy-extensions or any Angular/TiNG repo.

- **`servoy_shared`** has the generic `DataAdapterList` and `RelookupAdapter`. They serve the smart and headless (web) clients.
  - `servoy_shared/src/com/servoy/j2db/dataprocessing/DataAdapterList.java:202-272` is the "see if relookup listeners must be added" block. For every column with `ColumnInfo.LOOKUP_VALUE_AUTO_ENTER`, it takes the last relation of the lookup path. It then registers a `RelookupAdapter` on that relation's primary data providers. Global or scope variables are included (lines 240-243). The adapter is stored under the key `"LA:" + lookup`.
  - `servoy_shared/.../RelookupAdapter.java:119-147` (`valueChangedImpl`) is the part that overwrites the column. If the changed name is in `dataProviderIDs` and the value differs from `oldValues`, it calls `state.startEditing()`. It then calls `state.setValue(dataprovider, state.getValue(dataProviderIDToLookup))` for each target column. Nothing checks whether the record is new. Nothing checks whether the changed provider is a global variable or a record column.
  - `DataAdapterList` registers `this` as a modification listener on the form scope and the scopes scope (lines 286-291). That is how global variable changes reach the adapter.
- **`servoy_ngclient`** (the NG client) has its own `DataAdapterList`. It does not use `RelookupAdapter`.
  - `servoy_ngclient/.../ngclient/DataAdapterList.java:133-194` builds `lookupDependency`, a map from a relation primary-dataprovider name (including `scopes.x.y`) to a list of (column, lookup) pairs.
  - `valueChanged(ModificationEvent)` at lines 894-910 does the same overwrite. If `lookupDependency.containsKey(e.getName())` and the event is global (`e.getRecord() == null`) or concerns this record, it runs `record.startEditing()`. It then runs `record.setValue(column, record.getValue(lookup))`. This is the NG-client path for the reported scenario. There is no new-record check and no global-variable exclusion.
- **Contrast with the real "on create" lookup:** `servoy_shared/.../SQLSheet.java:330-376` (`processCopyValues`) copies lookup values when a record is created. It is the only place that matches the reporter's "once on record creation" expectation. The `Relookup`/`DataAdapterList` listeners add a second trigger on top of it. `foundset.relookup()` and `controller.relookup()` (`FoundSet.java:1820-1836`) are the explicit manual trigger. Their Javadoc says lookups are "normally performed over a relation upon record creation".

The client side (Angular/TiNG) only renders values. It does not decide whether a lookup runs, so a fix there would not help. servoy-eclipse is not involved, since the lookup string is just stored column info.

## Root-cause assessment
The behaviour is by design in the code, not an accident. The "relookup" feature deliberately re-runs a lookup when the left-hand side of the lookup relation changes. For a record column this is useful: for example, changing `orders.customerid` refreshes a looked-up customer name. The listener registration does not distinguish a record column from a global or scope variable (`ScopesUtils.isVariableScope(dp.getDataProviderID())` is used only to avoid prefixing). A global variable change is not tied to any one record, so it fires on whichever record is currently selected. It silently overwrites that record's persisted column value. That is the reporter's case. It is also dangerous, because the overwrite happens on existing, unrelated records.

The two clients share the same flaw in separate code. Any fix must be applied in both `servoy_shared/RelookupAdapter` (via `DataAdapterList`) and `servoy_ngclient/DataAdapterList.valueChanged`.

## Ticket premise check
The ticket gives no solution, only the expectation "a lookup triggers once on record creation". That is too broad. Removing re-lookup entirely would also change the record-column case, which customers may rely on. The defensible narrower reading is that a change to a global or scope variable must not re-evaluate stored lookup columns on an existing record. Relation criteria that come from global variables have no business rewriting persisted column data.

## Approaches considered
1. **Ignore global/scope variable changes for lookup re-evaluation (recommended).**
   - In `servoy_shared/DataAdapterList`, do not add global/scope variable data providers to the `RelookupAdapter` dataProviderIDs. Alternatively, skip in `RelookupAdapter.valueChangedImpl` when `e.getRecord() == null` or the name is a variable scope.
   - In `servoy_ngclient/DataAdapterList`, do not put variable-scope names into `lookupDependency`. Alternatively, skip in `valueChanged` when `e.getRecord() == null`.
   - Pros: it fixes the reported bug. It is small and low-risk. It keeps re-lookup when record columns change.
   - Cons: it changes behaviour for anyone who relied on a global variable to refresh lookups. They can still call `foundset.relookup()`.
2. **Only re-lookup for new (not yet saved) records.**
   - Check `record.getRawData().isNew()`/similar before overwriting.
   - Pros: closer to "only on creation", and it protects stored data.
   - Cons: it is a bigger behaviour change that also affects column-triggered lookups. Defining "new" across the clients needs care, and customers may expect the refresh while editing before save.
3. **Remove all relookup listeners (lookup only in `processCopyValues` on creation).**
   - Pros: matches the reporter's wording literally and simplifies the code.
   - Cons: breaking change. It also drops the useful column-change refresh, and it is too risky for an LTS fix version (2026.3.3).
4. **No code change.**
   - Pros: no regression risk. `foundset.relookup()` already exists, and the current behaviour is long-standing.
   - Cons: the bug stays. A global variable change silently corrupts existing rows, which is the reporter's complaint and a data-integrity problem.

## Recommendation
**PROCEED with approach 1.** It is the minimal change that stops the data-overwrite scenario and still keeps the existing "primary column changed, so look up again" behaviour. Apply it consistently in both code paths:

- `servoy_shared` `DataAdapterList` / `RelookupAdapter` (smart client and headless client).
- `servoy_ngclient` `DataAdapterList` (`lookupDependency` building and `valueChanged`).

Keep the `createRelationListeners()` and `pushChangedValues` calls in the NG `valueChanged` untouched, because they are needed for relation refresh. A test is feasible: a record whose lookup relation uses a global variable, with the variable then changed. It should assert that the column is unchanged for approach 1.

Release-note the behaviour change, and point to `foundset.relookup()` as the manual alternative. Product owner confirmation of "global variable changes never trigger lookups" is advisable before backporting to the LTS.

## Git history findings
This worktree's history is squashed. `git log` for `RelookupAdapter.java` shows a single `dea1bac78 first commit`. For `ngclient/DataAdapterList.java` the log starts at `06cdf0020 Merge remote-tracking branch 'origin/lts_latest' into release`, and the other commits are unrelated to lookups. No introducing commit or earlier spec in `docs/` was found. `RelookupAdapter` carries a 2010 copyright header and "@author jblok", so it is a long-standing design and not a recent regression. No dependency or target-platform change is implicated.
