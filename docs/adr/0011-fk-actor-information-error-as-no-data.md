# 0011 FK's actor information error is NO_DATA, for now

## Status

Accepted

## Context

FK answers with `kalla` `BT`, `felkod` `403`, "Fel uppstod när aktörsinformation skulle hämtas." The error does not
look like it depends on the person, and Försäkringskassan is asked to troubleshoot it. Until it is fixed, every call
has FK as `ERROR`, and the caller's flow stops on it.

## Decision

- This amends [0009](0009-agency-status-in-the-response.md) the same way
  [0010](0010-person-unknown-as-no-data.md) does for AF and MIV: `status` reports FK's `BT/403` with a message
  starting "Fel uppstod när aktörsinformation skulle hämtas" as `NO_DATA`, without `errorSource` or `errorCode`.
- The status line in the log shows it as `fk=NO_DATA(BT/403: felmeddelande)`.

## Consequences

- The caller's flow goes on without FK. A person's FK income is missing from the calculation while the error lasts,
  and the response does not say so. Only the log does.
- Once Försäkringskassan has fixed the error, this is removed by hand, not by reverting the commit, and this record
  is marked superseded. The steps are in [todo-workarounds.md](../todo-workarounds.md).

