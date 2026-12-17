# Changelog

Every change to the service, newest date first. One short line per change.

## 2026-12-17

- Report AF and MIV not knowing the person as NO_DATA instead of ERROR in status and the log.
- Report FK's actor information error as NO_DATA in status and the log while Försäkringskassan troubleshoots it.

## 2026-12-11

- Return each agency's result, period and error code under status in the response.
- List the 400, 500, 502 and 503 responses in the OpenAPI specification.
- Describe the response, each agency and each agency's status in the OpenAPI specification.

## 2026-12-09

- Log the error message of each agency that answers with an error.
- Keep the Swedish letters in a logged agency error message.
- Reject a toDate in the future and a fromDate more than 24 months back with 400.
- Ask AF for at most the last twelve months of the period, and CSN only for the part from two months before today.
- Send an arendeidentitet of 31 characters, the most CSN accepts.
- Log the stack trace of an SSBTEK transport failure, unless integration.ssbtek.log-transport-failure-stack-trace is false.
- Answer an SSBTEK SOAP fault with 502 and keep its fault string out of the log and the response.

## 2026-12-08

- Reject an invalid municipality id with 400.
- Reject a personal number that is not twelve digits starting with 19 or 20 with 400.
- Reject a period whose fromDate is after toDate with 400.

