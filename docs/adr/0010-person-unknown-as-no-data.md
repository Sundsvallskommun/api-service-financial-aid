# 0010 An agency that does not know the person is NO_DATA

## Status

Accepted

## Context

[0009](0009-agency-status-in-the-response.md) reports every agency `error` as `ERROR`. Production shows that two
agencies answer with an error when they hold nothing on the person:

- AF: `kalla` `BT`, `felkod` `500`, "Det finns inga uppgifter om den efterfrågade personen hos Arbetsförmedlingen."
- MIV: `kalla` `SSBT`, `felkod` `200`, "Det finns inga uppgifter om det efterfrågade personnumret … hos
  Migrationsverket".

A caller that sees `ERROR` there reads it as a missing answer, though the agency answered that it has nothing.

## Decision

- `status` reports these two errors as `NO_DATA`, without `errorSource` or `errorCode`. The match is on the agency,
  `kalla`, `felkod` and a message that starts with "Det finns inga uppgifter". The same code with another message stays
  `ERROR`: a missing answer that shows is safer than missing income that does not.
- The status line in the log shows them as `NO_DATA(kalla/felkod: felmeddelande)`, so it says what the caller got and
  still carries the message.

## Consequences

- The caller can count on AF and MIV with `NO_DATA` as "the person has nothing there".
- The codes and messages are known only from production, not from a contract. If AF or MIV rewords the message, the
  answer turns `ERROR` again until the match is updated.
- TODO: whether CSN, FK, SKV, SO or TNS also answer with an error for an unknown person.

