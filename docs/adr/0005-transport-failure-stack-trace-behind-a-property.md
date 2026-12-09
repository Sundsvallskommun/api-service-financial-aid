# 0005 Transport failure stack trace behind a property

## Status

Accepted

## Context

In production, calls to SSBTEK failed with `java.net.SocketException: Connection reset` after about 13.5 seconds. To
find the cause we needed to know where the connection broke: during the TLS handshake (a network or certificate
problem) or while waiting for the answer (a problem at Försäkringskassan).

The log line held only the innermost cause. Logging the whole chain of causes did not help either. A test showed that
a reset during the handshake and one while waiting for the answer throw the same bare `SocketException` with no
wrapping exception. Only the stack trace differs: `SSLSocketImpl.startHandshake` in the first case,
`DefaultBHttpClientConnection.receiveResponseHeader` in the second.

A stack trace is long, and it should be possible to turn it off once the cause is known. A second logger with a level
of its own would do that, but a class should have one logger, and Sonar flags a second one.

## Decision

- `SSBTEKClient` logs one line per transport failure: the innermost cause's class and message, and the duration.
- While `integration.ssbtek.log-transport-failure-stack-trace` is `true`, the default, the same line carries the
  exception, so the stack trace follows it. Set to `false`, the line stands alone.
- The stack trace holds exception classes, messages and frames from the transport layer, and no request content.

## Consequences

- The phase that failed can be read from the log without changing code or turning on debug logging.
- Turning the stack trace off is a configuration change.
- The DEBUG loggers in `docs/ssbtek.md` are still the tool for following a connection step by step.

