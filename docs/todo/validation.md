# Validation

## The path parameter `municipalityId` is not validated

`FinancialAidResource.getFinancialAidBasis` takes `municipalityId` from the path without a constraint, and nothing
reads it. Any value is accepted. Done when the parameter carries dept44's `@ValidMunicipalityId`, a request with an
unknown municipality id gets 400, and a test shows it.

## `personalNumber` is not validated

`FinancialAidResource.getFinancialAidBasis` passes `personalNumber` to SSBTEK as it came in. A malformed number
still costs a call to SSBTEK, a lookup in seven agencies' registers. Done when the parameter
carries dept44's `@ValidPersonalNumber`, a malformed number gets 400 without a call to SSBTEK, and a test shows it.

## A period whose `fromDate` is after `toDate` is accepted

Nothing checks the order of `fromDate` and `toDate` before the call to SSBTEK. Done when such a request gets 400
without a call to SSBTEK, and a test shows it.
