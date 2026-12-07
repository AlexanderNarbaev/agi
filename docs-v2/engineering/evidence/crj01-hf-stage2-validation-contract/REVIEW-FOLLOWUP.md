# Stage 2 validation contract review follow-up

The validation reader now requires canonical assignments. The hold binds the exact active context and held assignments. Models with a durable served scope require the durable grammar to validate candidate identifiers and prediction bits before releasing a hold. Historical adaptation rows resolve through an unambiguous stored execution matching the episode, signal, assignment, case, environment and outcome.

Confirmation planning and activation share a durable count of executions and unmatched occurrences. The serial startup path reports exhausted budget when an outstanding confirmation has no remaining attempts. A crash after the measurement but before the execution record is durable can still leave an attempt uncounted. The normal acquisition path needs a durable budget reservation before external execution to make the cap hold across interruptions and concurrent requests.

The reviewed changes were overlaid on the merge tree of `7c598da0` and `develop` at `8f599436`. The targeted JUnit run recorded 155 executions, 154 passed and one opt-in RED diagnostic skipped. The local Quarkus bridge ran 30 assertions without failures. Historical compatibility was tested with a reconstructed record using the stored execution's instrument ID. An original historical database was not verified.

## Reservation and recovery update

A shared commitment selector now provides the latest row in the active context after the held partition declaration. A malformed replacement in that context keeps the hold closed. A later row from another context does not supersede it. The focused recovery run passed 26 tests.

The ordinary Stage 2 kernel now writes a durable reservation before its primary instrument call. Accounting charges a reservation and its corresponding execution once. The final unit cannot be reserved twice through the singleton store, and an incomplete reservation survives a database reopen. The focused reservation run passed 21 tests. Concurrency through two independent store handles in the same process remains outside this verification.

The updated packaged bridge passed 30 assertions. The separate laboratory passed 58 assertions. Its contradiction arm spent exactly 8 of 8 attempts and retained the refusal to promote. The laboratory used the approved research witness and left the ordinary packaged artifact byte-identical. Neither a sealed evaluation nor a production witness was part of the run.
