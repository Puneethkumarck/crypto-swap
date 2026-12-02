# venue-withdrawals Specification

## Purpose

Lets exchange-service pay an Exchange out from the Venue. venue-service withdraws each requested amount from Binance to the given address at most once, and reports the confirmed outcome with the transaction hash and fee, or the reason it failed (ADR-0002, ADR-0021, ADR-0022).

## Requirements

### Requirement: Withdrawal requests are consumed from Kafka
venue-service SHALL consume `WithdrawCommand` from `${prefix}venue-withdraw-commands`. Each command carries the Exchange ID, an idempotent reference of at most 64 characters, the Asset, a positive amount with no more decimal places than the Asset, and the address: 1 to 128 printable ASCII characters with no space.

#### Scenario: Withdraw to an address
- **WHEN** a request to withdraw 0.5 ETH to address `A` arrives
- **THEN** Binance is asked once to withdraw coin ETH on network ETH, amount 0.5, to address `A`, with the withdrawal's public ID as `withdrawOrderId`

#### Scenario: Request that breaks the contract
- **WHEN** a request lacks a field, has an amount that is not positive or has more decimal places than its Asset, has an address that is blank, longer than 128 characters or holds a space or a character outside printable ASCII, or has a body that is not JSON
- **THEN** it is dead-lettered after a single attempt, nothing is recorded and Binance is not called

### Requirement: Each request is recorded under its reference and sent at most once
venue-service SHALL record each request under its reference before Binance is asked, and hold it by a committed claim while it calls Binance (ADR-0022). It SHALL commit that a send was attempted just before sending. After an attempt, a delivery SHALL look the withdrawal up in Binance's withdrawal history by its `withdrawOrderId` and send again only when Binance has no record of it. The HTTP client SHALL send a withdrawal once and never resend it by itself.

#### Scenario: Redelivered after Binance accepted it
- **WHEN** a request whose withdrawal Binance accepted, or that has a result, is delivered again
- **THEN** Binance is not called, nothing is published by the delivery, and no second withdrawal is sent

#### Scenario: Delivered twice at once
- **WHEN** the same request is published twice in a row
- **THEN** Binance is asked to withdraw once and nothing is dead-lettered

#### Scenario: Reference reused for another withdrawal
- **WHEN** a request arrives with the idempotent reference of an earlier request but a different Exchange, Asset, amount or address
- **THEN** it is dead-lettered, Binance is not called and nothing is published

#### Scenario: Found in the history after an attempt
- **WHEN** a request whose send was attempted with an unknown outcome is delivered again, and Binance's history lists a withdrawal under its `withdrawOrderId`
- **THEN** no withdrawal is sent, and the withdrawal is confirmed from that record by the confirmation poll

#### Scenario: Not in the history after an attempt
- **WHEN** a request whose send was attempted with an unknown outcome is delivered again after its claim ended, and Binance's history shows no withdrawal under its `withdrawOrderId`
- **THEN** the withdrawal is sent again with the same `withdrawOrderId`

#### Scenario: Look-up fails
- **WHEN** a request whose send was attempted is delivered again, and the history look-up times out, answers 5xx or 4xx, gives an answer that cannot be read, lists more than one withdrawal, or lists one under another `withdrawOrderId`
- **THEN** no withdrawal is sent and nothing is published, and the request stays in flight and is dead-lettered for an operator after its bounded attempts

#### Scenario: Too late to resend
- **WHEN** a request whose send was attempted more than one day ago is delivered again, and Binance's history shows no withdrawal under its `withdrawOrderId`
- **THEN** no withdrawal is sent, and the request stays in flight and is dead-lettered for an operator, since the history window can no longer cover every attempt

#### Scenario: Connection closed without an answer
- **WHEN** Binance takes the withdrawal and closes the connection without answering
- **THEN** the withdrawal is sent once, nothing is published and the send attempt is kept

#### Scenario: Binance does not take the send
- **WHEN** Binance provably acted on nothing, because it answered 429, 418, 401, 403, or 400 with code -1021 (a stale timestamp), -1022 (our signature) or a rate limit (-1003, -4005, -4015, -4041), or the connection was refused
- **THEN** nothing is published, and the claim is given up
- **AND** when this was the first attempt, the attempt is forgotten and the next delivery sends without a look-up

### Requirement: The claim outlasts a send whose outcome is unknown
A delivery that asked Binance to send SHALL keep its claim until it ends, unless it recorded Binance's answer or Binance provably took nothing, so the next delivery looks the withdrawal up only after the claim, and Binance's history has had that long to list it (ADR-0022, Binance withdrawals). A delivery that sent nothing SHALL give its claim up.

#### Scenario: Binance's answer cannot be recorded
- **WHEN** Binance accepts a send and recording its answer fails
- **THEN** the claim is kept until it ends, and the next delivery after it looks the withdrawal up instead of sending it again

#### Scenario: Redelivered while an unknown send's claim is live
- **WHEN** a send times out and Binance's history shows no withdrawal under its `withdrawOrderId`
- **THEN** the attempts that meet the claim are retried without calling Binance
- **AND** the first attempt after the claim ends looks the withdrawal up before any second send
- **AND** the request is not dead-lettered for meeting the claim

### Requirement: A refused first send fails with its reason
When Binance refuses the first send with 400 and a code that refuses the withdrawal itself, venue-service SHALL publish one failed result, as Binance saying it failed; any other code leaves the outcome open. The reason SHALL name the status and code, none of Binance's text, in at most 255 characters. A refused later send SHALL publish nothing, since Binance may refuse a repeated `withdrawOrderId`.

#### Scenario: The codes that refuse a withdrawal
- **WHEN** Binance refuses the first send with 400 and code -1100, -1102, -1111, -1130 (a parameter it cannot read), -4007, -4008, -4033, -4034, -4035, -4036, -4106 (an address it will not send to), -4018, -4019 (an Asset it will not withdraw), -4021, -4022, -4023, -4028 (an amount it refuses) and -4024, -4025, -4026, -4060 (a balance too small)
- **THEN** a failed result is published

#### Scenario: Refused first send
- **WHEN** Binance refuses the first send with 400 and code -4026
- **THEN** a failed result is published whose reason names 400 and -4026, and the withdrawal is not sent again

#### Scenario: Refused resend
- **WHEN** Binance's history shows no withdrawal after an unknown first send, and Binance refuses the second send with 400
- **THEN** nothing is published and the withdrawal stays in flight

### Requirement: An unknown send outcome is never guessed
When Binance's answer to a send says neither that it accepted the withdrawal nor that it refused it, venue-service SHALL publish nothing, keep the send attempt and let the consumer try again, which looks the withdrawal up first. After its bounded attempts the request SHALL be dead-lettered for an operator.

#### Scenario: Answers that do not say whether the withdrawal was taken
- **WHEN** Binance answers a send with a timeout, a 5xx, a 4xx other than those listed as a refusal or as not taken (such as 408, 404, or 400 with -1000, -1006, -1007 or a code not listed), or a 2xx without a withdrawal ID
- **THEN** no result is published, the send attempt is kept, and a later attempt looks the withdrawal up before any send

#### Scenario: Venue unavailable
- **WHEN** Binance answers 503 to every send and every look-up of a request
- **THEN** the request is tried five times in all over more than the claim
- **AND** it is sent once, and every later attempt only looks it up
- **AND** it is then dead-lettered and counted, and no result is published

### Requirement: Accepted withdrawals are polled until Binance reports them final
A scheduled job SHALL ask Binance's withdrawal history, on one replica at a time, about each withdrawal Binance accepted, by its `withdrawOrderId`, in a window from one minute before its first send attempt and less than seven days long. Each run SHALL go on after the last withdrawal Binance answered about, so none holds the head of the queue (ADR-0021).

#### Scenario: Pending past the window's start
- **WHEN** an accepted withdrawal is still processing eight days after it was sent
- **THEN** the poll still asks for it in the same window, and reports it once Binance shows it completed

#### Scenario: Paging through open withdrawals
- **WHEN** more withdrawals await confirmation than one run asks about
- **THEN** the next run asks about the ones after the last withdrawal Binance answered about, and starts again from the oldest once none is left

### Requirement: A completed withdrawal reports its transaction hash and fee
When Binance's history lists the withdrawal with status 6 (completed), its transaction hash and its fee, venue-service SHALL publish one completed result carrying Binance's withdrawal ID, the transaction hash and the fee in the withdrawn Asset, rounded up to the Asset's decimals.

#### Scenario: Completed
- **WHEN** Binance lists the withdrawal of 0.5 ETH with status 6, txId `0xabc` and transactionFee 0.00123
- **THEN** a completed result is published with Binance's withdrawal ID, transaction hash `0xabc` and fee 0.00123 ETH

#### Scenario: Fee finer than the Asset
- **WHEN** Binance reports a fee of 0.000000001 BTC for a completed BTC withdrawal
- **THEN** the result's fee is 0.00000001 BTC

### Requirement: A withdrawal Binance reports failed fails with its reason
When Binance's history lists the withdrawal with status 1 (cancelled), 3 (rejected) or 5 (failure), venue-service SHALL publish one failed result whose reason names the status, and none of Binance's text. It SHALL publish "failed" for an accepted withdrawal in no other case (ADR-0021).

#### Scenario: Rejected by Binance
- **WHEN** Binance lists the withdrawal with status 3
- **THEN** a failed result is published whose reason names status 3 (rejected)

#### Scenario: Cancelled or failed
- **WHEN** Binance lists the withdrawal with status 1 or 5
- **THEN** a failed result is published whose reason names that status

### Requirement: Pending answers and Venue-wide failures count nothing
A history answer with status 0 (email sent), 2 (awaiting approval) or 4 (processing), or that does not list the withdrawal yet, SHALL count nothing. A Venue-wide failure (a timeout, a 5xx, 429, 418, 401, 403, a 400 not about the query's own parameters, such as -1021 or -1022, or a 2xx that names no withdrawal: an empty body, `null`, a null entry, or a body that cannot be read as a list of records) SHALL count against no withdrawal and end the run. A withdrawal has no deadline (ADR-0021).

#### Scenario: Still processing
- **WHEN** Binance lists the withdrawal with status 4 on every poll
- **THEN** nothing is published and the withdrawal is never parked

#### Scenario: Not listed yet
- **WHEN** Binance's history does not yet list an accepted withdrawal
- **THEN** nothing is counted and the withdrawal is asked about again on the next run

#### Scenario: Venue down
- **WHEN** Binance answers 503 to the history query of the first withdrawal in a run
- **THEN** the run asks about no other withdrawal, nothing is counted, and the next run starts with that withdrawal

#### Scenario: An answer that names no withdrawal
- **WHEN** Binance answers the history query with 200 and an empty body, `null`, a list with a null entry, or a page that is not a list of records
- **THEN** the run ends as for a Venue down and nothing is counted against the withdrawal

### Requirement: Failures specific to a withdrawal park it at the limit
An answer about one withdrawal that cannot be used SHALL count against that withdrawal alone. At `application.schedule.withdrawal-confirmation-poll.max-attempts` the withdrawal SHALL be PARKED for an operator, logged at ERROR, and publish nothing (ADR-0021).

#### Scenario: Answers that cannot be used
- **WHEN** Binance lists the withdrawal with status 6 without a transaction hash or a usable fee, with an unknown status or one that cannot be read, or in another coin, lists more than one withdrawal or one under another `withdrawOrderId`, or refuses its query with 400 and a code about the query's own parameters (-1100, -1102, -1105, -1127, -1128, -1130, -4047)
- **THEN** one failure is counted against that withdrawal and nothing is published

#### Scenario: Completed without a hash
- **WHEN** Binance lists the withdrawal with status 6 and no txId on every poll
- **THEN** each poll counts one failure, nothing is published, and at max-attempts the withdrawal is PARKED and no longer polled

#### Scenario: One unusable withdrawal does not stop the others
- **WHEN** one withdrawal's answer cannot be used and another's is completed
- **THEN** the first is counted and the second's completed result is published in the same run

### Requirement: The withdrawal is the standard aggregate
A withdrawal SHALL be the Architecture standard's aggregate (ADR-0020): an internal and a public ID made in the domain, changes only through named methods returning the changed withdrawal and its event, a static state machine, an append-only status history and one external status per internal status (ADR-0011). Its transitions SHALL be exactly SEND_TRIGGERED to SEND_FAILED or CONFIRMATION_TRIGGERED, and CONFIRMATION_TRIGGERED to CONFIRMATION_COMPLETED, CONFIRMATION_FAILED or CONFIRMATION_PARKED.

#### Scenario: Allowed transitions
- **WHEN** the withdrawal's state machine is asked for its transitions
- **THEN** it allows exactly the five listed, and SEND_FAILED, CONFIRMATION_COMPLETED and CONFIRMATION_FAILED publish the result while the others publish nothing

#### Scenario: Undeclared transition
- **WHEN** a settled withdrawal is completed or failed again
- **THEN** `WithdrawalStateMachineException` is thrown and nothing changes

#### Scenario: External status
- **WHEN** a withdrawal's status is shown outside venue-service
- **THEN** SEND_TRIGGERED, CONFIRMATION_TRIGGERED and CONFIRMATION_PARKED show as PROCESSING, CONFIRMATION_COMPLETED as COMPLETED, and SEND_FAILED and CONFIRMATION_FAILED as FAILED

### Requirement: Results leave through the outbox, keyed by the Exchange ID
venue-service SHALL write `WithdrawalSettledEvent` to its outbox in the same transaction that settles the withdrawal, and send it to `${prefix}venue-withdrawal-status-notifications` only after that commit, with the Exchange ID as the record key (ADR-0014).

#### Scenario: Result keyed by the Exchange ID
- **WHEN** a withdrawal for Exchange `X` settles
- **THEN** one record keyed `X` with the result's fields arrives on the result topic

### Requirement: Bounded retries and a dead-letter topic that raises an alert
The consumer SHALL try a record that fails transiently at most five times, with waits that together outlast the claim. It SHALL then move the record to `${prefix}venue-withdraw-commands-dlq`, on the partition its key selects. A record that can never succeed SHALL go there at once. Every dead letter SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged `queue` with the original topic.

#### Scenario: Dead letter counted
- **WHEN** a record has been moved to the withdrawal dead-letter topic
- **THEN** `messaging.dlq.messages` for the withdraw commands topic counts at least one

### Requirement: Withdrawal contracts live in the -api module
`WithdrawCommand`, `WithdrawalSettledEvent`, `WithdrawalOutcome` and the topic names SHALL live in `venue-service-api`, change only by adding optional fields, and be checked by japicmp against the published baseline (ADR-0014).

#### Scenario: Contracts in the api module
- **WHEN** `venue-service-api` is built
- **THEN** it contains the withdrawal contracts and the names of their topics, and depends on no venue-service domain class

### Requirement: The Binance stub can script withdrawals
venue-service's test fixtures SHALL stub Binance's withdraw and withdrawal-history endpoints as signed requests shaped like Binance's documented answers. A test SHALL be able to script an accepted withdrawal, a refused one (400 with a Binance error code), a send that times out or closes without an answer, an unavailable Venue, and each history status, including a failed withdrawal.

#### Scenario: Business tests drive withdrawals through Kafka
- **WHEN** the business tests publish:
  - withdrawals Binance completes, refuses at the send, and reports cancelled, rejected or failed;
  - a redelivered withdrawal and one delivered twice;
  - a withdrawal whose send times out, before and after its claim ends;
  - a withdrawal with an unavailable Venue;
  - an invalid command
- **THEN** each produces the Binance calls and the result the scenarios above describe, and every send and look-up of one withdrawal carries the same `withdrawOrderId`
