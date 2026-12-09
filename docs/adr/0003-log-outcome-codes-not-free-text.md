# 0003 Log outcome codes, not free text

## Status

Superseded by [0007](0007-log-agency-error-messages.md)

## Context

With no content in the logs ([0001](0001-no-request-or-response-content-in-logs.md)), troubleshooting needs to know,
per call, what came back and how long it took. The answers from SSBTEK carry two kinds of information:

- Codes: per agency, whether it answered with data, without data or with an error, and the error's `kalla` and
  `felkod`. A SOAP fault has a fault code, and its detail may hold SSBTEK's `felkod`.
- Free text: an agency's `felmeddelande`, the fault string and the text in a fault's detail. These are written by
  another system, and nothing stops them from quoting the request, personal number included.

## Decision

The service logs codes and never free text:

- `SSBTEK response status`: per agency `DATA`, `EMPTY`, `MISSING` or `ERROR(kalla/felkod)`, and the call's duration.
- `SSBTEK returned SOAP fault`: the fault code, SSBTEK's `felkod` if the detail has one, the names of the detail's
  elements, and the duration. The element name tells a fault from SSBTEK (`hamtaBastjanstInformationFault`) apart from
  one raised in front of it at Försäkringskassan (such as `FK.Emot.ErrorResponse`).

## Consequences

- A log line says which agency failed and with which code, but not the explanation. The explanation has to come from
  Försäkringskassan, found through the `korrelationsid` ([0004](0004-request-id-as-korrelationsid.md)).
- A new value from SSBTEK goes into the log only if it is a code from a closed set.

