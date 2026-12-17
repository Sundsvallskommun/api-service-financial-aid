# 0009 Each agency's status in the response

## Status

Amended by [0010](0010-person-unknown-as-no-data.md), [0011](0011-fk-actor-information-error-as-no-data.md)

## Context

The caller builds a calculation from the response and has to know, per agency, whether a missing income means the
person has none or that the agency did not answer. An agency that answered with an error, answered without data or
was not asked all gave an empty object ([0007](0007-log-agency-error-messages.md),
[0008](0008-period-per-agency.md)), and AF and CSN were asked about a shorter period than the caller sent without the
response saying so. Only the log told these cases apart.

## Decision

- The response gets a key `status` next to the agency keys, with one entry per agency: `result` (`DATA`, `NO_DATA`,
  `ERROR`, `NOT_ASKED`), the period the agency was asked about, and the error's `kalla` and `felkod` as `errorSource`
  and `errorCode`. The agency keys keep their data unchanged, so a caller that reads them by name is not affected.
- An agency that SSBTEK leaves out of its answer is `ERROR` without a source or code.
- The agency's `felmeddelande` is not passed on. It is free text that may quote the request, personal number
  included.
- The service does not say whether an error is temporary. The codes are not documented, so the caller decides from
  `errorSource` and `errorCode`.
- The OpenAPI specification lists 200, 400, 500, 502 and 503. Anything that depends on the person is reported in
  `status` with 200, never as 4xx.

## Consequences

- The caller can tell no data from no answer, and sees the period each agency answered for.
- An agency that answers with an error when it does not know the person is `ERROR`, not `NO_DATA`. AF and MIV are
  the exception, see [0010](0010-person-unknown-as-no-data.md), and for now FK's `BT/403`, see
  [0011](0011-fk-actor-information-error-as-no-data.md).

