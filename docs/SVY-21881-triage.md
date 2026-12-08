# Triage Report — SVY-21881

**Subject:** JSColumn: add constants for the vector, json and jsonb column flags

**Verdict:** PROCEED

## Reported problem
Scripts can't test a column for the vector, json or jsonb flag with a named constant. `JSColumn` exposes `UUID_COLUMN`, `TENANT_COLUMN`, `NATIVE_COLUMN` and others, but not these three. Callers have to write `column.hasFlag(1024)`. `column.hasFlag(JSColumn.VECTOR_COLUMN)` fails with "no public instance field or method named VECTOR_COLUMN".

## Root-cause assessment
The flags exist in `servoy_base/src/com/servoy/base/persistence/IBaseColumn.java`:

- `VECTOR_COLUMN = 1 << 10`
- `JSON_COLUMN = 1 << 11`
- `JSONB_COLUMN = 1 << 12`

They were added with SVY-20665 (commit c0e69cb2f, Oct 2025). That commit did not expose them in the scripting layer.

`servoy_shared/.../dataprocessing/JSColumn.java` defines the script constants as `public static final int X = IBaseColumn.X`, each with a Javadoc comment ending in `@sampleas js_hasFlag(int)`. That is where it stops: `UUID_COLUMN`, `EXCLUDED_COLUMN`, `TENANT_COLUMN`, `NATIVE_COLUMN` and `NO_DATA_LOG_COLUMN` are exposed, and the three new flags are not.

`JSColumn.js_hasFlag` (about line 367) and `JSColumnObject.js_setFlag` (about line 75) list the flags in their Javadoc, so the docs list is stale too. `JSColumn.js_hasFlag` already delegates to `column.hasFlag(flag)`, so no logic change is needed.

## Ticket premise check
The premise holds. This is a missing-API gap, not a bug in flag handling, and the ticket's proposal is correct and minimal. `JSColumnObject` extends `JSColumn`, so it inherits the static constants. The third acceptance criterion (the maintenance plugin's `JSColumnObject` offers the same three) is met automatically once the constants are added to `JSColumn`. Its Javadoc flag list in `js_setFlag` should still be updated.

Open questions to confirm during spec:

- `Column.java` (about line 403) shows vector columns are treated specially. Whether `setFlag(VECTOR_COLUMN, ...)` through `JSColumnObject` makes sense is a side question. Constants exposed in `JSColumn` become usable in `js_setFlag` as well. This is the same as for the existing flags, which the ticket accepts.
- `SORT_IGNORECASE`, `SORT_ASC_NULLS_FIRST` and `SORT_ASC_NULLS_LAST` are also not exposed. They are out of scope.

## Approaches considered
1. Add `VECTOR_COLUMN`, `JSON_COLUMN` and `JSONB_COLUMN` to `JSColumn`, each with Javadoc and `@sampleas js_hasFlag(int)`.
   - Update the flag lists in the Javadoc of `js_hasFlag` and `JSColumnObject.js_setFlag`.
   - Update the flag list in `QBColumn` (about line 122) and in `JSCalculation` (about line 248), if applicable.
   - Pros: minimal, matches the existing pattern, and the constants stay tied to `IBaseColumn` values.
   - Cons: none significant. Needs a doc and code-completion check, and the `servoy_doc` output regenerates automatically.
2. Also expose the three sort flags.
   - Pros: more complete.
   - Cons: scope creep and not requested.
3. No code change.
   - Pros: none.
   - Cons: users keep relying on magic numbers like 1024, which breaks silently if the values change.

## Recommendation
Approach 1. Add the three constants to `JSColumn` and update the Javadoc flag lists. Consider a small unit test asserting that `JSColumn.X == IBaseColumn.X`. Also check that `servoy_doc` / code completion picks them up, which should happen automatically via `IConstantsObject`.

## Git history findings
- c0e69cb2f (SVY-20665, Oct 2025) added `VECTOR_COLUMN`, `JSON_COLUMN` and `JSONB_COLUMN` to `IBaseColumn` without exposing them to scripting.
- 132d68820 (SVY-20307, Jun 2025) added `NO_DATA_LOG_COLUMN` to `JSColumn`. It is the precedent pattern.
- There is no prior spec or doc for SVY-21881 in `docs/`.
- This is not a regression and not a reversal of an intentional decision.
