# Spec: SVY-21881 — JSColumn: add constants for the vector, json and jsonb column flags

## 1. Goal
Expose `VECTOR_COLUMN`, `JSON_COLUMN` and `JSONB_COLUMN` as script constants on `JSColumn`, so scripts can write `column.hasFlag(JSColumn.VECTOR_COLUMN)` instead of `column.hasFlag(1024)`. The constants must appear in code completion and in the generated JSColumn documentation, each with a sample. `JSColumnObject` (maintenance plugin) inherits them from `JSColumn`.

## 2. Background
- The flags exist in `servoy_base/src/com/servoy/base/persistence/IBaseColumn.java`: `VECTOR_COLUMN = 1 << 10`, `JSON_COLUMN = 1 << 11`, `JSONB_COLUMN = 1 << 12`.
- They were added in SVY-20665 (c0e69cb2f, Oct 2025) without scripting exposure.
- This is a missing-API gap, not a bug in flag handling. `JSColumn.js_hasFlag(int)` already delegates to `column.hasFlag(flag)`; no logic change is needed.
- The Jira issue has no comments and no linked issues. Its acceptance criteria: constants exist and match the flag Servoy sets; they appear in code completion and docs with a sample; `JSColumnObject` of the maintenance plugin offers the same three.

## 3. Design

### 3.1 New constants in JSColumn
File: `servoy_shared/src/com/servoy/j2db/dataprocessing/JSColumn.java`, after `NO_DATA_LOG_COLUMN` (line 143), following the existing pattern (Javadoc plus `@sampleas js_hasFlag(int)`):

```java
/**
 * Constant used when setting or getting the flags of columns.
 * This flag identifies columns that hold vector data (for example a PostgreSQL vector column).
 *
 * @sampleas js_hasFlag(int)
 */
public static final int VECTOR_COLUMN = IBaseColumn.VECTOR_COLUMN;

/**
 * Constant used when setting or getting the flags of columns.
 * This flag identifies columns that hold json data.
 *
 * @sampleas js_hasFlag(int)
 */
public static final int JSON_COLUMN = IBaseColumn.JSON_COLUMN;

/**
 * Constant used when setting or getting the flags of columns.
 * This flag identifies columns that hold jsonb (binary json) data.
 *
 * @sampleas js_hasFlag(int)
 */
public static final int JSONB_COLUMN = IBaseColumn.JSONB_COLUMN;
```

The constants are tied to `IBaseColumn`, so values never drift.

### 3.2 Javadoc flag lists
- `JSColumn.js_hasFlag` (line ~367): add `JSColumn.NO_DATA_LOG_COLUMN` (currently missing from the list), `JSColumn.VECTOR_COLUMN`, `JSColumn.JSON_COLUMN`, `JSColumn.JSONB_COLUMN`.
- `JSColumnObject.js_setFlag` (line ~75): the list has only UUID and EXCLUDED. Add the same new flags where they make sense. Keep it consistent with the existing list style (trailing `;`).
- `QBColumn.getFlags` (line ~120): optional. Add the three new flags to the list, since `getFlags` returns the raw column flags. Cheap and harmless.
- `JSCalculation` (line ~248): not applicable. Its flags describe calculations, not DB column types. Leave unchanged.

### 3.3 Code completion and docs
`JSColumn` is an `IConstantsObject`, so `servoy_doc` and code completion pick up public static final fields automatically. No extra registration. The doc output must be checked after build (see acceptance criteria).

### 3.4 Unit test
`servoy_shared.tests` exists (Fragment-Host `servoy_shared`, JUnit 6 jupiter, tests under `src/test/java/com/servoy/j2db/...`). Add `servoy_shared.tests/src/test/java/com/servoy/j2db/dataprocessing/JSColumnTest.java` (suffix `Test`, package of the class under test), asserting:
- `JSColumn.VECTOR_COLUMN == IBaseColumn.VECTOR_COLUMN`, likewise JSON and JSONB.
- The three values are distinct single-bit values and distinct from the existing exposed flags.
Pure static-constant checks; no persistence objects needed. Check whether the `dataprocessing` test package directory already exists and that `build.properties` / MANIFEST of the tests fragment need no change (existing `src/test/java` is already used).

### 3.5 Behaviour of setFlag
`JSColumnObject.js_setFlag` will accept these constants like any other flag. `Column.java` (~line 403) treats vector columns specially, but the ticket accepts the same semantics as for existing flags. No guard added.

### 3.6 Git history
- c0e69cb2f (SVY-20665, Oct 2025): added the three flags to `IBaseColumn` without scripting exposure.
- 132d68820 (SVY-20307, Jun 2025): added `NO_DATA_LOG_COLUMN` to `JSColumn`; the precedent pattern.
- No prior spec for SVY-21881; not a regression and no intentional decision is reversed.

## 4. Implementation plan
1. Run `git blame -L` on `JSColumn.java` 105-143 and 367-373 for a light confirmation.
2. Add the three constants to `JSColumn` (3.1).
3. Update the flag lists in `JSColumn.js_hasFlag`, `JSColumnObject.js_setFlag` and `QBColumn.getFlags` Javadoc (3.2).
4. Add `JSColumnTest` in `servoy_shared.tests` (3.4).
5. Check for compilation errors and run the new test.
6. Commit subject: `SVY-21881 add vector, json and jsonb flag constants to JSColumn [ai]`.

## 5. Acceptance criteria
- [ ] `JSColumn.VECTOR_COLUMN`, `JSColumn.JSON_COLUMN`, `JSColumn.JSONB_COLUMN` exist, are `public static final int`, and equal the `IBaseColumn` values.
- [ ] `column.hasFlag(JSColumn.VECTOR_COLUMN)` is true on a vector column and false on a text column (same for json/jsonb).
- [ ] Each constant has Javadoc and `@sampleas js_hasFlag(int)`.
- [ ] `JSColumn.js_hasFlag` and `JSColumnObject.js_setFlag` Javadoc list the new flags.
- [ ] The constants show in `servoy_doc` output for JSColumn and in code completion; `JSColumnObject` inherits them.
- [ ] `JSColumnTest` passes; workspace compiles without errors; no new Spotbugs high-severity issues.

## 6. Out of scope
- Sort flags (`SORT_IGNORECASE`, `SORT_ASC_NULLS_FIRST`, `SORT_ASC_NULLS_LAST`).
- Any change to `Column`/`IBaseColumn` logic or to flag handling in `setFlag`.
- `JSCalculation` flag list.

## 7. Open questions
| Question | Owner | Status |
|----------|-------|--------|
| Should `JSColumnObject.setFlag` reject or special-case VECTOR_COLUMN (Column.java ~403 treats vector specially)? Assumed no, same as other flags. | Developer | Assumed: no guard |
| Add the new flags to the `QBColumn.getFlags` Javadoc list? Assumed yes (docs only). | Developer | Assumed |
| Does the generated doc output need a manual check beyond build? | Developer | Open |
