# Validation

## A period whose `fromDate` is after `toDate` is accepted

Nothing checks the order of `fromDate` and `toDate` before the call to SSBTEK. Done when such a request gets 400
without a call to SSBTEK, and a test shows it.
