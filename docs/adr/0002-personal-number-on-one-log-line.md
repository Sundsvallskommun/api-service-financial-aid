# 0002 The personal number on one log line

## Status

Accepted

## Context

[0001](0001-no-request-or-response-content-in-logs.md) keeps content out of the logs. Without the personal number,
though, nobody can answer the question that comes up most when a caseworker reports a problem: did the call for this
person reach the service, and what happened to it?

The personal number is already in the request's URL, so it is visible wherever URLs are recorded.

## Decision

`SSBTEKIntegration` logs the personal number on exactly one line, together with the period:

```
Received financial aid request: personalNumber=..., fromDate=..., toDate=...
```

The service puts it on no other log line. An agency's error message is logged as the agency wrote it
([0003](0003-log-agency-error-messages.md)), and may quote the personal number. Every later line for the same call
carries the same request id, so it can be found from this one.

dept44 can mask personal data in log messages (`dept44.logback.pii-masking.enabled`, off by default). Masking would
turn the personal number on this line into `******-****`. If masking is turned on for this service, the personal
number category is turned off with `dept44.logback.pii-masking.personal-number: false`. The other categories stay
masked.

## Consequences

- One search on the personal number finds the request id, and the request id finds the rest of the call.
- A new log line must never add the personal number or other personal data. `SSBTEKIntegrationTest` checks that the
  number appears only once when no agency answers with an error.
- Turning dept44's masking on without turning off its personal number category breaks the search above. Turning that
  category off also leaves a personal number quoted in an agency's error message unmasked.

