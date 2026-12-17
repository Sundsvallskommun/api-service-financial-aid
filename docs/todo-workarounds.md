# Temporary workarounds

## FK `BT/403` reported as `NO_DATA`

- **What:** FK's "Fel uppstod när aktörsinformation skulle hämtas." (`BT/403`) is reported as `NO_DATA` in `status`
  and on the log's status line, so the caller's flow goes on while Försäkringskassan troubleshoots it
  ([0011](adr/0011-fk-actor-information-error-as-no-data.md)).
- **Where:** `FK_ACTOR_INFORMATION_FAILURE` in
  `src/main/java/se/sundsvall/financialaid/integration/ssbtek/SSBTEKIntegration.java`, its two tests in
  `SSBTEKIntegrationTest`, the FK error in `FinancialAidIT` test12 (its response XML, `expected-response.json` and the
  logged line), the `result` description in `AgencyStatus` and the OpenAPI specification, the `NO_DATA`
  row in [architecture.md](architecture.md), the agency error item in [ssbtek.md](ssbtek.md), and the last
  consequence in [0009](adr/0009-agency-status-in-the-response.md).
- **Done when:** FK no longer answers with `BT/403`. Remove it by hand rather than with `git revert`, which would
  delete 0011 and clash with the later edits to the same files:
  1. Remove `FK_ACTOR_INFORMATION_FAILURE` and pass `NO_ERROR_MEANS_NO_DATA` for FK in both `createAgencyStatuses`
     and `logAgencyOutcomes`.
  2. Remove its tests, and drop the FK wording from every place listed under **Where**.
  3. Mark 0011 superseded by the record that removes it, and drop 0011 from 0009's status.
  4. Add a line to `CHANGELOG.md`, and delete this file and its line in [README.md](README.md).

