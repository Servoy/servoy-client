# Review Summary: SVY-21881 JSColumn: add constants for the vector, json and jsonb column flags

**Risk: LOW**
The change adds three constants that alias existing `IBaseColumn` flags, plus Javadoc and a unit test. No logic changed.

## Scope
- Repository: servoy-client, commit `a29ef15df` (6 files, +234/-0), on `master` and `origin/release`.
- Fix Version: 2026.12.

## Verdict
No High or Medium risks.
- The generated `servoydoc.xml` (developer build 2027.3.0.202612152242) contains `VECTOR_COLUMN`, `JSON_COLUMN` and `JSONB_COLUMN` under both `JSColumn` and `JSColumnObject`, and in the `hasFlag` and `setFlag` descriptions.
- Security relevance: none. `js_setFlag` already accepted any raw int.

## Manual test plan
**Verifying the fix**
1. In a solution connected to PostgreSQL, use a table with a `vector(1536)` column, a json column, a jsonb column and a text column.
2. Run `hasFlag(JSColumn.VECTOR_COLUMN)`, `JSON_COLUMN` and `JSONB_COLUMN` on each column. Expect true on the matching column and false on the text column.
3. Type `JSColumn.` in the script editor. Expect the three constants in completion.

**Regression checks**
1. `hasFlag` with `PK_COLUMN`, `UUID_COLUMN` and `NO_DATA_LOG_COLUMN` on existing columns is unchanged.
2. In a maintenance script, `setFlag(JSColumn.JSON_COLUMN, true)` behaves the same as passing `2048`.

## Follow-ups
- Code completion in the IDE was not checked.
- `JSColumnTest` only compares constant values. It does not run `hasFlag` against a real column.
- Product decision: should `setFlag(VECTOR_COLUMN)` be guarded? The spec says no.
- The sample under each new constant is the `hasFlag` one, which uses `UUID_COLUMN`. This is the same as for the existing flags.
- Question for the author: should the triage and spec files live under `docs/`?
