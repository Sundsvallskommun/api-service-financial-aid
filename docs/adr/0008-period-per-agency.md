# 0008 A period of at most 24 months, cut to fit each agency

## Status

Amended by [0009](0009-agency-status-in-the-response.md)

## Context

One call to the service asks seven agencies about the same period, and the agencies do not accept the same periods:

- AF rejects a period longer than twelve months (`BT/303`) and a `fromDate` in the future (`BT/300`). This is known
  only from AF's error messages in production.
- CSN rejects a `fromDatum` more than two months before today and a `tomDatum` more than one month after (`-1006`,
  CSN's "Schemabeskrivning - Kommunfråga v4.0").
- LEFI, behind FK, rejects a period longer than two years (its v9 OpenAPI contract).
- SKV, SO, TNS and MIV answered with data for a period of twelve years.

Accepting only what every agency accepts would leave a window of two months back, and lose the history the other
agencies give.

## Decision

- The API rejects with 400 a `toDate` after today and a `fromDate` earlier than 24 months before today, counted so
  that the longest period is exactly 24 months ending today, as LEFI allows. Today is taken from a `Clock` in the zone
  Europe/Stockholm.
- The general `tidsperiod` is the period asked for. SKV, SO, TNS, MIV and FK use it.
- AF gets its own `tidsperiod`: the last twelve months of the period, ending on `toDate`.
- CSN gets its own `tidsperiod`: from two months before today, or `fromDate` if later, to `toDate`. When the period
  ends before that, CSN is not asked.

## Consequences

- AF and CSN answer for a shorter period than the caller asked for, and the response does not say so. A caller that
  asks for 24 months gets AF's last twelve and CSN's from two months before today.
- An agency that is not asked gives an empty object, like one that has no data. The log shows it as `NOT_ASKED`.
- If AF or CSN changes its rule, the constants in `SSBTEKIntegration` change with it.
- Twelve months counted inclusively are 366 days when they span 29 February. AF's rule is known only from its
  error messages, so whether it accepts that is not verified.

