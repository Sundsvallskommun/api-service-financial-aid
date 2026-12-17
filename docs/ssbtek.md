# SSBTEK

Försäkringskassan's composite service (Sammansatt bastjänst, v10). One SOAP call asks up to seven agencies about one
person for a period.

## Used by

`SSBTEKIntegration.getFinancialAid`, for every call to `GET /{municipalityId}/financial-aid`.

## Calls

The service makes one call: `hamtaBastjanstInformation`, SOAP 1.1, document/literal, with an empty `SOAPAction`. The
contract is `src/main/resources/contract/v10/se/forsakringskassan/schema/integration/ssbt/_10/Sammansatt_Bastjanst_v10.wsdl`.
The WSDL also has `testaBastjanstInformation`, which the service does not call.

The request, built in `SSBTEKIntegration.buildRequest`:

|             Field              |                                                             Value                                                             |
|--------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `korrelationsid`               | The incoming request id (`x-request-id`)                                                                                      |
| `fraganSkallInkluderasISvaret` | `false`                                                                                                                       |
| `ingivare`                     | Organisation number `162120002411`, `Sundsvalls kommun`, handläggare `system`                                                 |
| `personidentitet`              | `personalNumber`                                                                                                              |
| `arendeidentitet`              | 31 random hex characters per call, the most CSN allows in its household id. TODO: confirm that SSBTEK passes it on as that id |
| `tidsperiod`                   | `fromDate` to `toDate`                                                                                                        |
| `syfte`, `lagtext`             | Fixed texts citing 11 kap. 11 a § socialtjänstlagen and 5 § förordning (2008:975)                                             |
| `specifikaFrageparametrar`     | All seven agencies, AF and CSN with a `tidsperiod` of their own, see below                                                    |

AF and CSN reject periods the others accept, so each gets the part of the period it allows, in its own `tidsperiod`
(why: [0008](adr/0008-period-per-agency.md)):

| Agency |                                         Its rule                                          |                         Its `tidsperiod`                          |
|--------|-------------------------------------------------------------------------------------------|-------------------------------------------------------------------|
| AF     | At most twelve months (`BT/303`); a `fromDate` in the future fails (`BT/300`)             | The last twelve months of the period, ending on `toDate`          |
| CSN    | `fromDatum` at most two months before today, `tomDatum` at most one month after (`-1006`) | From two months before today, or `fromDate` if later, to `toDate` |
| Others | None known                                                                                | The general `tidsperiod`                                          |

When the period ends more than two months before today, CSN is not asked (`inkludera="false"`). AF's rules are known
only from its error messages; CSN's are in its "Schemabeskrivning - Kommunfråga v4.0".

For Försäkringskassan the request also carries a LEFI query: version `v9`, aktörsid `026-51`, and `lefiJsonFraga`,
a JSON document built from `Constants.LEFI_JSON_TEMPLATE`. It asks for every benefit code the LEFI v9 contract
defines (`src/main/resources/contract/v10/se/forsakringskassan/schema/lefi/lefi-formansinformation-v9.openapi.yaml`),
and only `FK:GEPI` under `ovrigInformation`. The reason is in the comment on the template. `LefiQueryCoverageTest`
fails if the contract gains a code the template does not ask for.

The response has one element per agency, each holding either `data` or `error`. How each agency's `data` becomes
JSON:

|          Agency          |      Format in the response       |          Mapped by          |
|--------------------------|-----------------------------------|-----------------------------|
| `csn`, `skv`             | XML bytes                         | `XmlToJsonUtil.convert`     |
| `fk`                     | LEFI JSON bytes in `lefiJsonSvar` | Jackson                     |
| `af`, `so`, `tns`, `miv` | JAXB objects                      | `XmlToJsonUtil.convertJaxb` |

## Authentication

Mutual TLS. The client certificate and key come from a keystore given base64-encoded in
`integration.ssbtek.key-store-as-base64`, with its password in `integration.ssbtek.key-store-password`. Both are
required. TODO: which certificate authority issues the certificate and who orders it.

## Code and configuration

|                    What                     |                                                                            Where                                                                             |
|---------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Request and response mapping                | `src/main/java/se/sundsvall/financialaid/integration/ssbtek/SSBTEKIntegration.java`                                                                          |
| Sending and failure handling                | `src/main/java/se/sundsvall/financialaid/integration/ssbtek/SSBTEKClient.java`                                                                               |
| `WebServiceTemplate` with mTLS and timeouts | `src/main/java/se/sundsvall/financialaid/integration/ssbtek/configuration/SSBTEKConfiguration.java`                                                          |
| Properties `integration.ssbtek.*`           | `src/main/java/se/sundsvall/financialaid/integration/ssbtek/configuration/SSBTEKProperties.java`, described in the root [README](../README.md#configuration) |
| Generated SOAP classes, package `ssbtek`    | `jaxb-maven-plugin` execution `ssbtek` in `pom.xml`                                                                                                          |

## Behaviour worth knowing

- The connect timeout is 5 seconds and the read timeout 30 seconds (`integration.ssbtek.connect-timeout` and
  `read-timeout` in `application.yml`). TODO: how long SSBTEK waits for a slow agency before it answers without it.
- An agency failing does not fail the call. Its error comes back in the agency's `error` element with `kalla` (`SSBT`
  or `BT`), `felkod` and `felmeddelande`. The service logs all three and returns an empty object for that
  agency, with `kalla` and `felkod` in its `status` entry. AF and MIV also answer with an error when they hold
  nothing on the person, and that error is reported as `NO_DATA`, as is FK's `BT/403` for now; see
  [architecture.md](architecture.md).
- A SOAP fault can come from SSBTEK itself, with a `hamtaBastjanstInformationFault` detail holding `felkod`, or from a
  layer in front of it at Försäkringskassan, such as `FK.Emot.ErrorResponse`. The log names the detail element, which
  tells them apart.
- TODO: which source addresses Försäkringskassan lets through, per environment.
- To see how far a failing call gets, set these loggers to `DEBUG` for a while. Neither logs headers or bodies:
  - `org.apache.hc.client5.http.impl.io.DefaultHttpClientConnectionOperator` logs the local and remote address, the
    connect timeout, and "upgrading to TLS" and "upgraded to TLS". On its own it shows whether the connection and the
    TLS handshake completed.
  - `org.apache.hc.client5.http.ssl.AbstractClientTlsStrategy` adds the negotiated protocol and cipher and the
    server's certificate.

  Never set these to `DEBUG` or `TRACE`:
  - `org.apache.hc.client5.http.wire` and the parent `org.apache.hc.client5.http`: they log the body, personal numbers
  included.
  - `org.apache.hc.client5.http.headers`: it logs the headers.
  - `org.springframework.ws.client.MessageTracing`: it logs the whole SOAP message.

