# 0002 The personal number on one log line

## Status

Accepted. Amended by [0007](0007-log-agency-error-messages.md): an agency's error message may quote the personal
number, so it can appear on the status line too.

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

No other log line holds it or any other data about the person. Every later line for the same call carries the same
request id, so it can be found from this one.

dept44 can mask personal data in log messages (`dept44.logback.pii-masking.enabled`, off by default). Masking would
turn the personal number on this line into `******-****`. If masking is turned on for this service, the personal
number category is turned off with `dept44.logback.pii-masking.personal-number: false`. The other categories stay
masked.

## Consequences

- One search on the personal number finds the request id, and the request id finds the rest of the call.
- A new log line must never add the personal number or other personal data. `SSBTEKIntegrationTest` checks that the
  number appears only once.
- Turning dept44's masking on without turning off its personal number category breaks the search above. Since no
  other line holds a personal number, turning that category off exposes nothing more than this line.

