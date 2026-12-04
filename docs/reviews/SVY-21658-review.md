# Review Briefing — SVY-21658: Time edit on a date field with a time-only format is one hour off on DST switch days (DataproviderTypeSabloValue.browserUpdateReceived)

**Risk: ELEVATED**
The new field-copy merge silently stores a wrong date when a weekday letter (`E`/`u`) comes after the day/month/year letters in the field format (e.g. `dd-MM-yyyy EEE`). The old code handled these formats correctly, so this is a regression.

## In one paragraph
When a user edits a date field, the browser sends a complete date and time. The server keeps only the parts the field's format shows and takes the rest from the stored value. The old code worked this out as a millisecond difference. On the two days a year when the clocks change, that difference was an hour off (the reported bug: typing 07:00 stored 06:00 or 08:00). The author replaced it with a copy of individual calendar fields, in the client time zone, for the fields named in the format. That fixes the reported case, and the new test class covers it. The risk is that a field-by-field copy depends on the order the fields are set and on how Java resolves a wall-clock time. Two edge cases (a weekday letter placed after the date letters, and the repeated hour on the fall-back night) now give a different and wrong result where the old code was right.

## Scope reviewed
| Repository | Commit | Subject | Files | +/- |
|---|---|---|---|---|
| servoy-client | `1a83cec29` | SVY-21658 fix time edit on date field with time-only format being one hour off on DST switch days [ai] | 2 | +355/-20 |
| servoy-client | `ad79c425c` | same subject, test-only JUnit 4 to JUnit 5 conversion | 1 | +194/-188 (+44/-38 ignoring whitespace) |

Branch: `master` (2027.3.0 rc). `1a83cec29` is already on release, lts_2026, lts_2025 and lts_2024. `ad79c425c` is on master, release and lts_2026. Any follow-up fix needs to be carried to all of those lines.
Fix Version: `2026.12; 2024.3.13 LTS; 2026.3.3 LTS; 2025.3.8 LTS` — **Release-target check: MATCH**. Only servoy-client is in scope. Release (2026.12.0, untagged), lts_2026 (2026.3.3, last tag 2026.3.2), lts_2025 (2025.3.8, last tag 2025.3.7) and lts_2024 (2024.3.13, last tag 2024.3.12) all contain the fix commit, and none of these lines is frozen.

## Must look yourself
1. **Which date formats are in use in real solutions** — `DataproviderTypeSabloValue.java:1012` (`getCalendarFieldsForFormat`)
   No agent can see customer format strings. Question: do any solutions or customers use a format with a weekday letter (`E`, `u`) after the date letters, or a week-based format (`w`, `W`, `D`, `F`, `Y`)? If yes, risk 1 is live for them. If no, it is a latent defect.
2. **Is the ambiguous fall-back hour acceptable?** — `DataproviderTypeSabloValue.java:992-1004`
   A time-only field (`HH:mm`) cannot tell 02:30 CEST from 02:30 CET, so the product has to decide which one wins. The new code always picks CET (the later one). The old code kept the old value's offset. Question: is "always the later instant" acceptable, or must an edit of a stored 02:30 CEST stay CEST? It is one hour per year per zone.
3. **The decision to merge by format letters at all** — `DataproviderTypeSabloValue.java:927-930`
   The issue also suggested using the received value unchanged when the format covers both date and time, or merging via `java.time`. Both avoid the field-order problem. Question: is a hand-maintained pattern-letter map the approach you want on four release lines?
4. **Behaviour in the running UI** — a real check on 25/10/2026 and 28/03/2027 with the customer's date/time component, since the browser-side values were not available to the agents (see the test plan).

## Top risks
1. **[Medium]** Weekday letter after day/month/year letters resolves to the wrong date — `DataproviderTypeSabloValue.java:999-1002` (`merged.set(...)` loop), `:1053-1056` (`E`/`u` to `DAY_OF_WEEK`)
   - Scenario: format `dd-MM-yyyy EEE`, `dd-MM-yyyy HH:mm EEE` or `yyyy-MM-dd HH:mm EEE`. Stored 2026-06-10, user picks 2026-08-20. The server stores a date in the same week-of-month as the old value, not the picked day. The regression report observed 2026-08-06, which is 14 days off. The wrong value is saved with no error. `EEE dd-MM-yyyy` (weekday first) is fine.
   - I confirmed the mechanism by reasoning from `GregorianCalendar` field resolution:
     - `Calendar.setTime` marks every field as computed (lowest stamp).
     - Each `set(field)` then gets a higher stamp in the order the fields appear in the format.
     - `GregorianCalendar.selectFields` takes the most recently set date field group.
     - With `DAY_OF_WEEK` set last, the group {WEEK_OF_MONTH (old value), DAY_OF_WEEK (new)} beats `DAY_OF_MONTH`. The picked day is discarded and the date is resolved as "that weekday in the old week of the new month".
     - This logic is old and stable across JDK 8 to 21.
   - Caveat: the exact wrong date depends on the JVM default locale (first day of week, minimal days). The 2026-08-06 figure is the regression report's JDK 8 result. In a Monday-first locale such as nl-BE I expect 2026-08-13 by my own reasoning, which I did not run. The date is wrong either way.
   - The new test class does not cover this. I read it on master: formats used are only `HH:mm`, `dd-MM-yyyy`, `yyyy-MM-dd HH:mm:ss` and `HH 'uur' mm`. There is no weekday format.
   - To confirm or dismiss: call `mergeDateByFormat(2026-06-10 14:00, 2026-08-20 14:00, "dd-MM-yyyy EEE", Europe/Brussels)`. The expected result is 2026-08-20.
   - Proposed proof: `Claim:` for format `dd-MM-yyyy EEE`, merging a browser date of 2026-08-20 into an old value of 2026-06-10 returns 2026-08-20, but it returns a different date (2026-08-06 under en-US). / `Location:` `servoy_ngclient/src/com/servoy/j2db/server/ngclient/property/types/DataproviderTypeSabloValue.java:992` / `Runner:` plain / `Cost:` seconds / `Category:` other
   - Proof status: Not attempted

2. **[Medium]** The repeated hour on the fall-back night flips from CEST to CET — `DataproviderTypeSabloValue.java:994-1003`
   - Scenario: 2026-10-25, stored 02:30 CEST (+02:00), format `HH:mm`, user changes to 02:45. The browser sends 02:45+02:00, but the server stores 02:45+01:00, one hour later than intended, while the UI still shows 02:45. A date-only format on a value whose time is in that hour should re-resolve the same way, even for an unchanged edit. The regression report did not run that variant, and neither did I.
   - Reasoning (documented `Calendar` behaviour): after `setTime`, the zone and DST offset fields are not user-set, so `computeTime` recomputes the instant from the wall-clock fields. For an ambiguous wall time `GregorianCalendar` documents that it interprets it as standard time, which is the later instant. This matches the regression report's scratch result (02:30+02:00 to 02:45+02:00 gave 02:45+01:00).
   - The typed value cannot be chosen by the user in a time-only field, so a first-occurrence 02:xx typed on the switch day also becomes the CET instant. That part is inherent to the format, not to this code.
   - The new test class does not cover it. The autumn test uses old 00:01 and typed 07:00, both outside the ambiguous hour. I read the test file on master.
   - Confirm or dismiss: `mergeDateByFormat(2026-10-25T02:30+02:00, 2026-10-25T02:45+02:00, "HH:mm", Europe/Brussels)` should be exactly the instant of 02:45+02:00. The claim is that it is 3,600,000 ms later.
   - Proposed proof: `Claim:` for `HH:mm` in Europe/Brussels, merging 02:45 CEST into an old 02:30 CEST on 2026-10-25 returns 02:45 CEST, but it returns 02:45 CET (one hour later). / `Location:` `servoy_ngclient/src/com/servoy/j2db/server/ngclient/property/types/DataproviderTypeSabloValue.java:992` / `Runner:` plain / `Cost:` seconds / `Category:` other
   - Proof status: Not attempted

3. **[Low]** `h`/`K` without `a`, and `Y`, take their value from the browser differently from the old code — `DataproviderTypeSabloValue.java:1030-1033`, `:1066-1073`
   - Format `hh:mm` with no AM/PM marker now copies `AM_PM` from the browser, where the old code kept the old one. `Y` (week year) is mapped to the calendar year, which gives the wrong year around Dec/Jan for `YYYY-ww`.
   - Both need an unusual format and depend on what the component sends. Reported from the regression scratch run on JDK 8. I read the mapping on master and it matches the described behaviour; I did not run the examples.
   - Check: grep your solutions for such formats. No proof proposed.

## Reading order
1. `servoy_ngclient/.../property/types/DataproviderTypeSabloValue.java:920-936` — the one call site, the choice of zone and format, and the removed fallback.
2. `DataproviderTypeSabloValue.java:992-1004` — `mergeDateByFormat`, the core of the fix and where risks 1 and 2 live.
3. `DataproviderTypeSabloValue.java:1012-1088` — the pattern-letter to `Calendar` field map.
4. `servoy_ngclient.tests/.../DataproviderTypeSabloValueDateMergeTest.java` — read only to see what is covered (DST days, year/month boundaries, quoted literals).

Skim only: `ad79c425c` — a test-only JUnit 4 to 5 conversion with an empty body and the same subject as the fix; not a second fix.

## Manual test plan
**Verifying the fix**
1. Run the client and server in Europe/Brussels with a DATETIME dataprovider in a field with format `{"displayFormat":"HH:mm","useLocalDateTime":false}`. Set the record to 25/10/2026 00:01, type 07:00 and leave the field. Expect 25/10/2026 07:00 stored.
2. Repeat with 28/03/2027 00:01 and 07:00. Expect 28/03/2027 07:00.
3. Repeat on an ordinary day (e.g. 15/06/2026). Expect the typed time with the original date and seconds.

**Regression checks**
1. Format `dd-MM-yyyy EEE`: stored 10/06/2026, pick 20/08/2026. Expect 20/08/2026. This is the risk 1 check.
2. Format `HH:mm` on 25/10/2026: stored 02:30 (CEST), change to 02:45. Compare the stored instant (+02:00 versus +01:00) with the UI. This is the risk 2 check.
3. Date-only format `dd-MM-yyyy` on a value at 14:30: change the date across a DST switch and across a year boundary. Expect the time to stay 14:30.
4. Full date-time format `yyyy-MM-dd HH:mm:ss`: expect the stored value to equal the typed value.
5. A field with `hasNoDateConversion` (`useLocalDateTime` true) with the browser zone different from the server zone: confirm the typed time is stored unchanged.
6. Repeat check 1 under a Monday-first locale (for example nl-BE) as well as en-US, because the wrong date depends on the locale.

**Automated checks worth running:** `DataproviderTypeSabloValueDateMergeTest` (plain JUnit via `eclipse-ide.runClassTests`, seconds). The regression report ran `DataProviderDateTest` (15 tests) and all passed. I did not re-run either.

**Surfaces to cover:** the NG client only, with any date-typed dataprovider component (text field, calendar, typeahead, custom components, foundset and portal columns). The smart client is gone from this repo, the headless client does not use this path, and no Angular changes were made, so these need no coverage.

## Security
No security relevance. The format comes from solution metadata, the client-supplied date is only read through `Calendar.get` for the fields the format names, there is no sink and no resource-exhaustion path, and none of the accepted design decisions is touched. Spotbugs was not run.

## Documentation drift
`.opencode/sdd/project-context.md` says "Version 2026.12.0-SNAPSHOT (master line)", but `origin/master` is 2027.3.0 rc and 2026.12.0 is the `release` line. It is worth correcting alongside this change.

## Questions for the author
1. Was a format with a weekday letter after the day/month/year letters (for example `dd-MM-yyyy EEE`) considered? In that case the date part of the browser value seems not to be applied as typed.
2. For a stored time inside the repeated fall-back hour (02:00 to 02:59 on the last Sunday of October), should the merge keep the old value's offset (CEST), or is the later instant (CET) intended?
3. Was using the received value unchanged when the format covers both date and time (the alternative listed in the issue) considered, and why was the field-map approach preferred?
4. Should `h`/`K` formats without an `a`, and `Y`, keep the old AM/PM and year respectively?

## What I verified
- Read the call site (`DataproviderTypeSabloValue.java:920-936`), `mergeDateByFormat` (992-1004) and the letter map (1012-1088) on master. The code matches the narrative and regression reports.
- Read the whole new test class on master. It covers the spring and autumn switch days (outside the ambiguous hour), date-only, full date-time, quoted literals, kept milliseconds, and year/month boundaries. It does not cover a weekday letter, the ambiguous hour, `h`/`K`/`a`, or week-based letters.
- Re-derived risk 1 and risk 2 from `GregorianCalendar` field-resolution and ambiguous-time rules. Both mechanisms hold and match the regression report's scratch results.
- Grep over `*.java` found one production caller of `mergeDateByFormat` and `getCalendarFieldsForFormat`, with no other callers.
- The spring-forward and autumn fixes work for the reported cases (the regression report's scratch run and the new tests).
- The security report's conclusion that this has no security relevance holds up against the code I read.

## What I could not verify
- I did not run anything on Java 21. The regression report's scratch ran on JDK 8. For risks 1 and 2 I rely on the unchanged `GregorianCalendar` rules, so the mechanism is confirmed by reasoning but the exact outputs are not observed on Java 21. The locale-specific dates (08-06 versus 08-13) are the regression report's JDK 8 figure and my own derivation respectively.
- I did not run `DataproviderTypeSabloValueDateMergeTest` or `DataProviderDateTest`, and I did not run the Low findings (3 and 4) or the date-only ambiguous-hour variant.
- No running client, so the values real components send for `h`/`K` and for time-only fields are not confirmed.
- Reference search was by grep, not by JDT call hierarchy. Spotbugs was not run.
- Whether `NGDatePropertyType.fromJSON` can return null for a given input was not checked. The old code also threw in that case, so I treat this as unchanged.

## Dropped findings
- Narrative "Loose end" on a null `newValue` NPE: the old `sdf.format(null)` also threw, so behaviour is equivalent (the security report agrees). Dropped.
- Narrative note that the `ParseException` fallback was removed: the old catch could only fire on re-parsing a string just formatted, so it was effectively dead. Dropped.
- Month overflow (31 Jan to a Feb date gives 3 Mar): the same in old and new code, so not a regression. Dropped.
- Possible conflicts between `DAY_OF_WEEK` and `WEEK_OF_YEAR`/`DAY_OF_YEAR`: not observed by the regression report. Only the `E`-after-`d` case is carried forward, as part of risk 1.
