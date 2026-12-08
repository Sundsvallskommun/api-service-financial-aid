# Tests

## `FinancialAidResource` has no failure test

`src/test/java/se/sundsvall/financialaid/api/FinancialAidResourceTest.java` covers only successful calls. Nothing
shows that a missing `personalNumber`, `fromDate` or `toDate`, or a date that is not ISO, gives 400 without a call to
`SSBTEKIntegration`. Done when `FinancialAidResourceFailureTest` covers those cases.
