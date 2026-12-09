# 0001 No request or response content in logs

## Status

Accepted

## Context

Every call returns what seven agencies hold about one person: income, benefits, study grants, unemployment insurance,
vehicles and residence status. The request itself names the person and quotes the legal basis for the lookup. The
purpose it states is a decision on financial aid; a log read by operators serves another purpose.

dept44 logs requests and responses through Logbook on the logger `se.sundsvall.dept44.payload`. Its body filter does
not cover the incoming request's query string, which holds `personalNumber`. The service also used to log the whole
SOAP request it sent to SSBTEK, which held the personal number, the period and the LEFI query.

## Decision

No request or response content is logged, incoming or outgoing:

- `PayloadLoggerSilencer` forces `se.sundsvall.dept44.payload` to `OFF`. It runs as an environment post-processor so
  that it wins over dept44's own setting, which `application.yml` cannot override.
- The service does not log the SOAP request or response.
- HttpClient's wire and header loggers and Spring-WS's `MessageTracing` loggers stay off. `docs/ssbtek.md` names
  them, since turning one on by mistake would undo this decision.

What the service does log instead is in [0002](0002-personal-number-on-one-log-line.md),
[0003](0003-log-outcome-codes-not-free-text.md) and [0005](0005-transport-failure-stack-trace-behind-a-property.md).

## Consequences

- Troubleshooting a wrong answer cannot start from the log. It needs a new call made on purpose, for example with
  Postman directly against SSBTEK.
- Anyone who wants body logging back for a while must turn it on knowingly, and off again.

