# Changelog

Every change to the service, newest date first. One short line per change.

## 2026-12-09

- Log the error message of each agency that answers with an error.
- Keep the Swedish letters in a logged agency error message.
- Log the stack trace of an SSBTEK transport failure, unless integration.ssbtek.log-transport-failure-stack-trace is false.
- Answer an SSBTEK SOAP fault with 502 and keep its fault string out of the log and the response.

## 2026-12-08

- Reject an invalid municipality id with 400.
- Reject a personal number that is not twelve digits starting with 19 or 20 with 400.
- Reject a period whose fromDate is after toDate with 400.

