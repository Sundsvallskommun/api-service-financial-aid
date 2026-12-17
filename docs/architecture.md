# Architecture

The service fetches what seven Swedish agencies know about one person for a period and returns it as JSON. Social
welfare caseworkers use the answer as a basis for decisions on financial aid. The service has no database and no
state of its own: every request is one call to Försäkringskassan's composite service SSBTEK (Sammansatt bastjänst),
which asks the agencies on the service's behalf.

The agencies, by the key they have in the response:

|  Key  |                 Agency                 |
|-------|----------------------------------------|
| `af`  | Arbetsförmedlingen                     |
| `csn` | Centrala studiestödsnämnden            |
| `fk`  | Försäkringskassan                      |
| `skv` | Skatteverket                           |
| `so`  | Arbetslöshetskassornas samorganisation |
| `tns` | Transportstyrelsen                     |
| `miv` | Migrationsverket                       |

SSBTEK is the only system the service calls. See [ssbtek.md](ssbtek.md).

## Endpoints

|                             Method and path                             |                                                                   Does                                                                   |
|-------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| `GET /{municipalityId}/financial-aid?personalNumber=&fromDate=&toDate=` | Asks SSBTEK about `personalNumber` for the period `fromDate` to `toDate` (ISO dates) and returns one object per agency key, and `status` |

`municipalityId` must be a valid municipality id but is otherwise not used. `personalNumber` must be twelve digits starting with 19 or 20.

## Layers

|           Layer           |                           Package                            |                                                                 Classes                                                                  |
|---------------------------|--------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| API                       | `se.sundsvall.financialaid.api`                              | `FinancialAidResource`                                                                                                                   |
| API model                 | `se.sundsvall.financialaid.api.model`                        | `FinancialAidResponse`, `AgencyStatuses`, `AgencyStatus`                                                                                 |
| Integration               | `se.sundsvall.financialaid.integration.ssbtek`               | `SSBTEKIntegration` builds the request, logs the outcome and maps the response. `SSBTEKClient` sends it and turns failures into problems |
| Integration configuration | `se.sundsvall.financialaid.integration.ssbtek.configuration` | `SSBTEKConfiguration`, `SSBTEKProperties`                                                                                                |
| Mapping                   | `se.sundsvall.financialaid.service`                          | `ResponseMapper` (one method per agency), `XmlToJsonUtil`                                                                                |
| Configuration             | `se.sundsvall.financialaid.configuration`                    | `PayloadLoggerSilencer`                                                                                                                  |

The SOAP classes in package `ssbtek` are generated from the WSDL at build time and are not checked in.

A request runs like this:

1. `FinancialAidResource` passes the query parameters unchanged to `SSBTEKIntegration.getFinancialAid`.
2. `SSBTEKIntegration` builds a `hamtaBastjanstInformation` request with all seven agencies included, and
   `SSBTEKClient` sends it.
3. `SSBTEKIntegration` maps each agency's answer to a `Map` with `ResponseMapper` and returns a
   `FinancialAidResponse`: one field per agency, keyed as in the table above, and `status` with one `AgencyStatus`
   per agency.

An agency without data gives an empty object. Its entry in `status` says why:

|  `result`   |                                                                                                             When                                                                                                              |
|-------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `DATA`      | The agency answered with data                                                                                                                                                                                                 |
| `NO_DATA`   | The agency answered with neither data nor an error, or with the error AF (`BT/500`) or MIV (`SSBT/200`), with a message starting "Det finns inga uppgifter", gives for a person it holds nothing on, or for now FK's `BT/403` |
| `ERROR`     | The agency answered with an error (`errorSource`, `errorCode`), or SSBTEK left it out                                                                                                                                         |
| `NOT_ASKED` | The service did not ask the agency, see [ssbtek.md](ssbtek.md)                                                                                                                                                                |

Every entry but `NOT_ASKED` has `fromDate` and `toDate`: the period the agency was asked about, which for AF and CSN
can be shorter than the one asked for. The agency's error message is not passed on (why:
[0009](adr/0009-agency-status-in-the-response.md)).

## When something fails

|                                                   Failure                                                    |                             Where                             |                    Response                     |
|--------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------|-------------------------------------------------|
| A required query parameter is missing, a date is not ISO, or `municipalityId` or `personalNumber` is invalid | Spring and dept44                                             | 400                                             |
| `fromDate` is after `toDate`                                                                                 | `SSBTEKIntegration`, before the call                          | 400                                             |
| `toDate` is after today, or `fromDate` is more than 24 months before today                                   | `SSBTEKIntegration`, before the call                          | 400                                             |
| SSBTEK answers with a SOAP fault                                                                             | `SSBTEKClient`                                                | 502, detail `Communication failure with SSBTEK` |
| Transport failure: connection refused, TLS handshake, timeout, HTTP error status                             | `SSBTEKClient`                                                | 502, same detail                                |
| The circuit breaker `ssbtek` is open                                                                         | `@CircuitBreaker` on `SSBTEKClient.getBaseServiceInformation` | 503                                             |
| An agency's answer cannot be parsed                                                                          | `ResponseMapper`, `XmlToJsonUtil`                             | 500; the exception message names the agency     |

Anything that depends on the person is reported in `status` with 200, never as 4xx. The OpenAPI specification lists
these statuses. The 502 detail is the same for every upstream failure, so the response says nothing about SSBTEK's internals or its
fault text. The cause is in the log. There is no resilience4j configuration in `application.yml`, so the circuit
breaker runs with dept44's defaults.

## Logging

The responses hold sensitive personal data, so logging is limited on purpose:

- `PayloadLoggerSilencer` forces the logger `se.sundsvall.dept44.payload` to `OFF`. It is registered in
  `src/main/resources/META-INF/spring.factories` so that it wins over dept44's own setting. No request or response
  body is logged, incoming or outgoing.
- The service logs the personal number on one line: `Received financial aid request`, with the dates.
- `SSBTEK response status` logs, per agency, `DATA`, `EMPTY`, `MISSING`, `NOT_ASKED`, `ERROR(kalla/felkod: felmeddelande)` or, for an error reported as
  `NO_DATA` in `status`, `NO_DATA(kalla/felkod: felmeddelande)`, and
  the call's duration. The agency's `felmeddelande` is logged unmasked, so it may hold personal data, the personal
  number included.
- A SOAP fault logs the fault code, `felkod`, the names of the detail elements and the duration. The fault string and
  the detail text are never logged.
- A transport failure logs the innermost cause's class and message and the duration. The same line carries the stack
  trace, which shows the phase that failed: a reset during the TLS handshake and one while waiting for the response throw the same
  `SocketException`, but the frames differ (`SSLSocketImpl.startHandshake` against
  `DefaultBHttpClientConnection.receiveResponseHeader`). It holds no request content and can be turned off, see the
  root [README](../README.md#configuration).
- A parse failure names the agency and the exception class, never the content that failed to parse.

The request id (`x-request-id`) is sent to SSBTEK as `korrelationsid`, so one call can be traced in both systems.
