# 0004 The request id as korrelationsid

## Status

Accepted

## Context

SSBTEK's request has a `korrelationsid`, which Försäkringskassan can use to find a call in its own logs. The service
used to send a new random UUID there, which appeared nowhere on our side. A call could not be traced from our log to
Försäkringskassan's.

Every incoming request already has a request id (`x-request-id`), which dept44 puts on every log line.

## Decision

`SSBTEKIntegration` sends the request id as `korrelationsid`.

## Consequences

- The id on our log lines is the id to give Försäkringskassan when asking about a call.
- `arendeidentitet` is still a new random UUID per call. It is a different field, and the service has no case id to
  put there.

