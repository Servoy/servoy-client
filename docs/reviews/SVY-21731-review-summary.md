# Review Summary: SVY-21731

UUID generator sequence not applied on createRecord() in a solution post-import hook (PK stays null).

**Risk: MODERATE.** The client fix rests on an unconfirmed premise: that the hook client's `Column` has a null `ColumnInfo` and a set transient sequence type. It was never run in the real WAR import scenario.

## Scope reviewed
- servoy-client `a0b30a411` "SVY-21731 use Column.hasSequence and handle null column info in new/duplicate record data [ai]" (`Column.java`, `SQLSheet.java`; about +33/-6 ignoring whitespace).
- server repo, read after the main review:
  - `79991fc3` (2026-11-10): reorders `WarBasedColumnInfoProvider.loadAllColumnInfo` so the dbi is parsed before column info is stripped. `ActiveSolutionImporter` reloads column info for imported tables before the post-import hooks. `Server.getNextSequence` returns a random UUID for a UUID_GENERATOR column when column info is null.
  - `a8263dfe` (2026-11-17): iterates a snapshot in the identity loop of `Server.reloadTableColumnInfo`, fixing a ConcurrentModificationException that the first commit caused during WAR deploy.

Both server commits are on `lts_2026`, `release` and `master`.

## Release target: MATCH
- 2026.12: `release` (source 2026.12.0) contains the commit.
- 2026.3.3 LTS: tag `2026.3.3` and `lts_2026` contain it. The Jira version is still marked unreleased although the tag exists.

## Manual test plan (also posted on the issue)
Verifying the fix
1. Post-import hook module calls `createRecord()` on a UUID-generator PK table, then `databaseManager.saveData()`.
2. Export as WAR or import package and import on an Application Server with the client change.
3. The PK is filled on `createRecord()` and the save succeeds. Repeat with only the server commits and with only the client commit, to see which is needed.
4. Repeat with a Servoy-sequence PK and a DB-sequence PK.

Regression checks
1. NG Client: `createRecord()` and `duplicateRecord()` on UUID, Servoy sequence, DB sequence and DB identity PK tables.
2. Temp or in-memory table with an identity column still gets a `DbIdentValue`.
3. Related foundset over a PK relation produces no unwanted sequence values.

Automated: `ColumnAutoEnterAndInfoTest` in `servoy_shared.tests`; `WarBasedColumnInfoProviderTest` in the server repo (`j2db_server_test`). Neither was run in this review.

## Follow-ups and open questions
- Confirm by logging that in the hook client `getColumnInfo()` is null and the column's own sequence type is set (triage question, still unanswered in the issue).
- Decide whether the client change stays now that the server loads column info before the hooks. The server UUID fallback only helps if the client asks for a sequence value, which this commit enables.
- `ActiveSolutionImporter.reloadImportedTableColumnInfo` catches only `RepositoryException`. The earlier crash was a `ConcurrentModificationException`, so another unchecked exception during the reload would abort the whole WAR deploy. Consider catching `RuntimeException` per table.
- For non-UUID sequence types the server still returns null when its column info is not loaded.
- The server commit adds `AGENTS.md`, a triage doc and a spec doc to the server repo; these are outside the fix and worth a glance.
- Jira version 2026.3.3 LTS is unreleased although the tag exists.

## Security
No security relevance. Spotbugs and the Eclipse compile check were not run.
