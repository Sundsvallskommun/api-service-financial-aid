# Documentation

Getting started and configuration are in the [root README](../README.md). Changes are listed in the
[changelog](../CHANGELOG.md).

|                                                          Document                                                          |                                        Covers                                        |
|----------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| [AGENTS.md](AGENTS.md)                                                                                                     | Rules for writing and changing the documentation                                     |
| [architecture.md](architecture.md)                                                                                         | Components, endpoints, cross-cutting rules                                           |
| [ssbtek.md](ssbtek.md)                                                                                                     | The SSBTEK integration: the call, mTLS, response mapping                             |
| [todo-workarounds.md](todo-workarounds.md)                                                                                 | Temporary workarounds to undo                                                        |
| [adr/0001-no-request-or-response-content-in-logs.md](adr/0001-no-request-or-response-content-in-logs.md)                   | Why no request or response content is logged                                         |
| [adr/0002-personal-number-on-one-log-line.md](adr/0002-personal-number-on-one-log-line.md)                                 | Why the personal number is logged on one line                                        |
| [adr/0003-log-outcome-codes-not-free-text.md](adr/0003-log-outcome-codes-not-free-text.md)                                 | What is logged about SSBTEK's answer, and what is not                                |
| [adr/0004-request-id-as-korrelationsid.md](adr/0004-request-id-as-korrelationsid.md)                                       | Why the request id is sent as korrelationsid                                         |
| [adr/0005-transport-failure-stack-trace-behind-a-property.md](adr/0005-transport-failure-stack-trace-behind-a-property.md) | Why transport failures log a stack trace, and the property that turns it off         |
| [adr/0006-upstream-failures-as-502-with-a-fixed-detail.md](adr/0006-upstream-failures-as-502-with-a-fixed-detail.md)       | Why upstream failures are 502, and why dept44's fault interceptor is off             |
| [adr/0007-log-agency-error-messages.md](adr/0007-log-agency-error-messages.md)                                             | Why agency error messages are logged, and what is still left out                     |
| [adr/0008-period-per-agency.md](adr/0008-period-per-agency.md)                                                             | Why the period is at most 24 months, and how it is cut for AF and CSN                |
| [adr/0009-agency-status-in-the-response.md](adr/0009-agency-status-in-the-response.md)                                     | Why each agency's status is in the response, and what it leaves out                  |
| [adr/0010-person-unknown-as-no-data.md](adr/0010-person-unknown-as-no-data.md)                                             | Why AF and MIV not knowing the person is NO_DATA, not ERROR                          |
| [adr/0011-fk-actor-information-error-as-no-data.md](adr/0011-fk-actor-information-error-as-no-data.md)                     | Why FK's actor information error is NO_DATA while Försäkringskassan troubleshoots it |

Ownership, environments and contacts: Confluence. TODO: link to the service page.
