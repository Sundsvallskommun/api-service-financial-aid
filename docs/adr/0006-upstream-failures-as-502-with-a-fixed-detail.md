# 0006 Upstream failures as 502 with a fixed detail

## Status

Accepted

## Context

A call to SSBTEK can fail in two ways: SSBTEK answers with a SOAP fault, or the call never gets an answer (refused
connection, TLS failure, reset, timeout, an HTTP error status). Either way the fault lies upstream, not in the request
or in this service.

Both kinds of failure carry text the caller should not see: the fault string may quote the request, and transport
messages name SSBTEK's hosts and ports.

When the template has no interceptor of its own, dept44's `WebServiceTemplateBuilder` adds `DefaultFaultInterceptor`.
That interceptor logs the fault string at `ERROR` and returns it to the caller in a 500, before `SSBTEKClient` sees
the fault.

## Decision

- Every upstream failure becomes a 502 with the detail `Communication failure with SSBTEK`. The cause is in the log
  only ([0003](0003-log-outcome-codes-not-free-text.md), [0005](0005-transport-failure-stack-trace-behind-a-property.md)).
- `SSBTEKConfiguration` gives the template a pass-through interceptor, so that dept44 does not add its default and the
  faults reach `SSBTEKClient`.

## Consequences

- The caller cannot tell a fault from a transport failure. The log can.
- A gateway that retries on 502 sends the same lookup to seven agencies again. Retries for this service should be off
  in the gateway.
- `FinancialAidIT` has a SOAP fault stub that fails if dept44's default interceptor comes back.

