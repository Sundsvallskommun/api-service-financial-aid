# 0007 Log agency error messages

## Status

Amended by [0009](0009-agency-status-in-the-response.md), [0010](0010-person-unknown-as-no-data.md)

## Context

With no content in the logs ([0001](0001-no-request-or-response-content-in-logs.md)), troubleshooting needs to know,
per call, what came back and how long it took. The answers from SSBTEK carry two kinds of information:

- Codes: per agency, whether it answered with data, without data or with an error, and the error's `kalla` and
  `felkod`. A SOAP fault has a fault code, and its detail may hold SSBTEK's `felkod`.
- Free text: an agency's `felmeddelande`, the fault string and the text in a fault's detail. These are written by
  another system, and nothing stops them from quoting the request, personal number included.

[0003](0003-log-outcome-codes-not-free-text.md) logged codes only. In production, four of seven agencies answered every call with an error,
such as `fk=ERROR(BT/403)` and `miv=ERROR(SSBT/200)`. The XSD documents `kalla` but not the codes, so the log could
not say what was wrong. Only the agency's `felmeddelande` explains its code.

## Decision

- `SSBTEK response status` logs, per agency, `DATA`, `EMPTY`, `MISSING`, `NOT_ASKED` or `ERROR(kalla/felkod: felmeddelande)`, and
  the call's duration. Several messages are joined with `; `. The message is logged as the agency wrote it, unmasked,
  with line breaks and control characters, Unicode ones included, replaced with a space against log injection. It is
  cut at 500 characters.
- `SSBTEK returned SOAP fault` still logs codes only: the fault code, SSBTEK's `felkod` if the detail has one, the
  names of the detail's elements, and the duration. The element name tells a fault from SSBTEK
  (`hamtaBastjanstInformationFault`) apart from one raised in front of it at Försäkringskassan (such as
  `FK.Emot.ErrorResponse`). The fault string and the detail text are never logged.
- The caller's response does not change: an agency that answered with an error is an empty object, as before.

## Consequences

- A log line says which agency failed, with which code, and why.
- An agency's message may quote the request. The personal number can then appear on the status line as well as on
  the request line ([0002](0002-personal-number-on-one-log-line.md)).
- If dept44's masking is turned on, its other categories still mask such a message; the personal number category is
  off ([0002](0002-personal-number-on-one-log-line.md)).

