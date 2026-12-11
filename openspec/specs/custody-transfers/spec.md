# custody-transfers Specification

## Purpose

custody-service moves coins out of custody when exchange-service asks, through the custody vendor (ADR-0004), sending each request once and reporting one result for it; it also tells what a transfer would cost in network fees before it is asked.

## Requirements

### Requirement: Transfer requests are consumed from Kafka
custody-service SHALL consume transfer requests from its transfer request topic (ADR-0014). A request carries an idempotent reference, the purpose, the Asset, the amount, and, by purpose, the Exchange ID, the destination address, and the vendor's transfer ID and Deposit Address of the deposit to return.

#### Scenario: Sweep to the Venue
- **WHEN** a request to sweep 0.5 ETH for an Exchange to a Venue funding address arrives
- **THEN** the custody vendor is asked to send 0.5 ETH from the ETH wallet to that address

#### Scenario: Refund to a Guest
- **WHEN** a request to refund 0.01 BTC for an Exchange to a Refund Address arrives
- **THEN** the custody vendor is asked to send 0.01 BTC from the BTC wallet to that address

#### Scenario: Move to the holding wallet
- **WHEN** a request to move 100 USDT for an Exchange to the holding wallet arrives, with no destination address
- **THEN** the custody vendor is asked to send 100 USDT from the Ethereum wallet to the holding wallet's address configured for USDT

#### Scenario: Refund out of the holding wallet
- **WHEN** a request to refund 100 USDT for an Exchange out of the holding wallet to a Refund Address arrives
- **THEN** the custody vendor is asked to send 100 USDT from the holding wallet to that address

#### Scenario: Request that breaks the contract
- **WHEN** a request lacks a field its purpose needs, carries one its purpose forbids (a destination for a move to the holding wallet), or has an amount that is not positive or has more decimal places than its Asset
- **THEN** it is dead-lettered at once, nothing is recorded and the vendor is not called

### Requirement: A request is recorded before it is sent and sent once
custody-service SHALL record each request under its idempotent reference before asking the vendor to send, and SHALL give the vendor a dedupe key that is the same on every attempt for that request, so a redelivered or retried request is never sent twice. A delivery SHALL hold the transfer by a committed claim while it calls the vendor (ADR-0022); the claim SHALL outlast every vendor call one delivery can make, and the request's bounded retries SHALL span longer than the claim. Just before asking the vendor to send, custody-service SHALL commit that a send was attempted; a later delivery of a transfer whose send was attempted SHALL first ask the vendor for a send under its dedupe key. The HTTP client SHALL send a send once and never resend it by itself.

#### Scenario: Redelivered after it finished
- **WHEN** a request that already has a result is delivered again
- **THEN** the vendor is not called and no result is published by that delivery

#### Scenario: Redelivered after the vendor accepted the send
- **WHEN** a request whose send the vendor accepted, and that has not confirmed yet, is delivered again
- **THEN** the vendor is not asked to send and no claim is taken; the send is looked up under the request's dedupe key, and when the vendor reports it confirmed the completed result is published once, however often the request is delivered
- **AND** when the look-up finds the send unconfirmed, finds nothing, or finds a send that moved no coins or whose replacement cannot be resolved, nothing changes and nothing is published: a look-up under the dedupe key cannot tell that a dead send it finds is the one the transfer records, so only the webhook about that send fails it

#### Scenario: Redelivered while in flight
- **WHEN** a request whose send was attempted but not confirmed (the process stopped, or the vendor did not answer) is delivered again
- **THEN** custody-service first asks the vendor for a transfer with that request's dedupe key; when there is one, the transfer is taken from it as the vendor reports it (accepted, confirmed, failed or replaced) and nothing is sent

#### Scenario: Connection closed without an answer
- **WHEN** the vendor takes a send and closes the connection without answering
- **THEN** the vendor receives the send once, the outcome is treated as unknown and never as not sent, and the send attempt is kept
- **AND** the next attempt asks the vendor for the send under its dedupe key before it sends anything; when the vendor has it, the transfer is taken from it and the send is never repeated

#### Scenario: Answer whose body stalls
- **WHEN** the vendor answers a send with a status and headers and then stops sending the body while the connection stays open, a gzipped body that stops before its gzip header included
- **THEN** the call ends within the client's connect and read timeouts, the vendor receives the send once, the outcome is treated as unknown and never as not sent, and the send attempt is kept

#### Scenario: Send answered with a redirect
- **WHEN** the vendor, or a proxy in front of it, answers a send with a redirect (301, 302, 303, 307 or 308) and a Location
- **THEN** the redirect is not followed and nothing is sent to its Location, the vendor receives the send once, and the outcome is treated as unknown and never as not sent or failed

#### Scenario: Redelivered while a dead delivery's claim is live
- **WHEN** a delivery died after asking the vendor to send and the request is delivered again before its claim ends
- **THEN** the attempts that meet the claim are retried, the first attempt after the claim ends asks the vendor for the send under its dedupe key and takes the transfer from it, and the request is not dead-lettered

#### Scenario: Delivered twice at once
- **WHEN** the same request is published twice to the transfer request topic, or two deliveries of it run at the same moment
- **THEN** one delivery records and claims it and the other finds it accepted or settled, or meets the claim and is retried; the vendor is asked to send once, at most one result is published and nothing is dead-lettered

#### Scenario: Settled by a delivery whose claim was taken
- **WHEN** a delivery settles a transfer that another delivery has claimed since this one last saved it
- **THEN** the save is refused on the transfer's version and retried, and the result is published once, by the delivery that holds the claim

#### Scenario: Vendor sends after the transfer failed
- **WHEN** the vendor reports a send accepted or confirmed for a transfer whose failed result was already published
- **THEN** nothing more is published and the transfer is logged at ERROR for an operator: coins left custody after a failed result

#### Scenario: Vendor holds the send for an approval
- **WHEN** the vendor answers a send with a pending approval and no transfer
- **THEN** the approval's ID is recorded, no result is published, and the vendor is never asked to send that request again: later deliveries only look the send up by its dedupe key, and the request is dead-lettered for an operator until the look-up finds the transfer

#### Scenario: Vendor does not take the send
- **WHEN** the vendor cannot be connected to (the connection is refused), or limits us (429, 418), when asked for the first send of a request
- **THEN** no result is published, the send attempt is forgotten, and the next attempt is a first attempt again

#### Scenario: Retried after the vendor had not sent
- **WHEN** a redelivered request in flight finds no transfer at the vendor under its dedupe key
- **THEN** it is sent once with the same dedupe key as before

#### Scenario: Reference reused for another transfer
- **WHEN** a request arrives with the idempotent reference of an earlier request but a different purpose, Exchange, Asset, amount or destination
- **THEN** it is dead-lettered, the vendor is not called and nothing is published

#### Scenario: Other vendor calls on the same client
- **WHEN** custody-service issues or checks an address, reads a transfer, looks a send up by its dedupe key, estimates a fee, or lists, adds or removes a wallet's webhooks through the same HTTP client
- **THEN** each call sends the same request and reads the vendor's answers and failures as before

### Requirement: Each request has one result
custody-service SHALL publish exactly one result, completed or failed, for each recorded request once it settles; a request in flight, an accepted send not yet confirmed included, has none. A completed result SHALL be published only once the vendor reports the send confirmed on chain, with the vendor's transfer ID, the hash, the address the coins went to and the fee paid, in the Asset it is paid in. A failed result SHALL carry the reason, at most 255 characters.

#### Scenario: Vendor sends
- **WHEN** the vendor accepts the send and answers with its transfer ID and the transaction hash
- **THEN** no result is published yet: the transfer records the vendor's transfer ID and hash and stays in flight until the send confirms on chain

#### Scenario: Vendor reports the send confirmed when it is looked up
- **WHEN** a redelivered request in flight finds its send under its dedupe key already confirmed on chain
- **THEN** a completed result is published with the reference, the purpose, the Asset, the amount, the destination, the vendor's transfer ID, the hash and the fee of the confirmed transfer

#### Scenario: Move to the holding wallet completes
- **WHEN** a move to the holding wallet, which names no destination, completes
- **THEN** the result's destination is the holding wallet's address the coins were sent to

#### Scenario: Vendor reports no fee
- **WHEN** the vendor reports the send confirmed but reports no fee, or one that is not a whole number of base units
- **THEN** a completed result is published without a network fee and a WARN is logged

#### Scenario: Fee of an ERC-20 transfer
- **WHEN** a USDT transfer completes and the vendor reports its fee in wei
- **THEN** the result's network fee is in ETH

#### Scenario: Vendor refuses
- **WHEN** the vendor refuses the first send of a request with 400 or 422 (for example insufficient funds)
- **THEN** a failed result is published whose reason carries the status and the vendor's error code (`name`, such as `InsufficientBalance`) but none of its free text, and the request is not sent again

#### Scenario: First send refused after an earlier delivery stopped before sending
- **WHEN** an earlier delivery of a request stopped before it asked the vendor to send (the address check answered 503, or the database failed while holding the deposit), and the vendor refuses this delivery's send with 400 or 422
- **THEN** the vendor is not asked for a send under the dedupe key, and a failed result is published

#### Scenario: Vendor answers another 4xx
- **WHEN** the vendor answers a send with 401, 403 or 404 (our configuration, ADR-0019), 408 or 409 (the answer does not say whether it was sent), or any other 4xx but 400, 422, 429 and 418
- **THEN** no result is published: the request stays in flight, is tried again within the bounded attempts and is then dead-lettered for an operator

#### Scenario: Vendor refuses a send an earlier attempt may have made
- **WHEN** the vendor has no transfer under the dedupe key of a request whose send an earlier delivery attempted, and refuses the resend with an error code naming the sequenceId, or with none it can be read by
- **THEN** no failed result is published: the request stays in flight, is tried again within the bounded attempts and is then dead-lettered for an operator

#### Scenario: Vendor refuses a resend for another reason
- **WHEN** the vendor has no transfer under the dedupe key of a request whose send an earlier delivery attempted, and refuses the resend with 400 or 422 and an error code that does not name the sequenceId (for example insufficient funds)
- **THEN** nothing was sent, and a failed result is published with the status and the error code

#### Scenario: A check refuses a transfer whose send was attempted
- **WHEN** a request whose send an earlier delivery attempted finds no transfer at the vendor under its dedupe key, and a check of custody-service now refuses it (the address check, or another return of its deposit in flight)
- **THEN** no failed result is published and a returned deposit stays held: the request stays in flight, is tried again and is then dead-lettered for an operator

#### Scenario: Vendor reports the send moved no coins
- **WHEN** the vendor reports the send under the request's dedupe key, or in its answer to a send, as `rejected`, `failed` or `removed`
- **THEN** a failed result is published with the reason "The custody vendor reports the send as" and the state, and a returned deposit is let go

#### Scenario: Vendor reports the send replaced
- **WHEN** the vendor reports the send under the request's dedupe key as `replaced`
- **THEN** the replacement is followed as for a webhook, and the transfer is taken from the replacement; when the replacement cannot be read, the request stays in flight and is dead-lettered for an operator

#### Scenario: Long failure reason
- **WHEN** the reason a transfer fails is longer than 255 characters
- **THEN** it is cut to 255 characters, ending in "...", so the failed result is always stored and published

#### Scenario: Destination address is not valid
- **WHEN** a request's destination is not a valid address for its Asset's network
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Vendor unavailable
- **WHEN** the vendor times out, cannot be reached, answers 5xx or limits us (429, 418), or answers without a transaction hash
- **THEN** no result is published, the request stays in flight and is tried again within the consumer's bounded attempts, after which it is dead-lettered and alerted on (ADR-0019); only a send the vendor did not take at all lets the next attempt be a first one

### Requirement: One deposit can be returned by its vendor transfer ID
A request to return one deposit SHALL name the deposit by the vendor's transfer ID and its Deposit Address, and SHALL work for a deposit no Exchange holds. custody-service SHALL send it only when it has recorded that deposit, in the request's Asset, for the request's Exchange (or none), the deposit is not dropped and has at least the confirmations its Asset required when custody-service first saw it (`application.deposit-confirmations`, or the count configured now for a deposit recorded before that count was kept), the amount is no larger than the deposit, and no other return of it has been sent or is in flight.

#### Scenario: Deposit no Exchange holds
- **WHEN** a request with no Exchange ID asks to return 0.4 ETH of a recorded 0.5 ETH deposit that no Exchange held, to an address
- **THEN** the vendor is asked to send 0.4 ETH to that address, and the result is keyed by the Deposit Address

#### Scenario: Deposit of an Exchange
- **WHEN** a request for an Exchange asks to return a recorded deposit that Exchange held
- **THEN** it is sent, and the result is keyed by the Exchange ID

#### Scenario: Unknown or mismatched deposit
- **WHEN** a return names a transfer ID and Deposit Address custody-service has not recorded, a deposit of another Asset or another Exchange, or more than the deposit's amount
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Deposit returned already
- **WHEN** a return, under a new reference, names a deposit that another return has sent or is sending, including one checked at the same moment (a unique index lets one return at a time hold a deposit)
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Dropped deposit
- **WHEN** a return names a recorded deposit that the chain has since dropped (status `DROPPED`)
- **THEN** a failed result is published with the reason "The deposit was dropped from the chain", the deposit is not held, and the vendor is not asked to send

#### Scenario: Deposit not yet confirmed
- **WHEN** a return names a recorded 0.5 ETH deposit with 11 confirmations, and ETH requires 12
- **THEN** a failed result is published with the reason "The deposit has 11 of the 12 confirmations ETH requires", the deposit is not held, and the vendor is not asked to send

#### Scenario: Deposit just confirmed
- **WHEN** a return names a recorded deposit with exactly the confirmations its Asset requires
- **THEN** it is sent

#### Scenario: Required count raised after the deposit was seen
- **WHEN** a return names an ETH deposit with 12 confirmations, first seen while ETH required 12, and `DEPOSIT_CONFIRMATIONS_ETH` has since been raised to 20
- **THEN** it is sent, as exchange-service, which also kept 12, expects

#### Scenario: Deposit recorded before the count was kept
- **WHEN** a return names a deposit recorded with no required count, with 11 confirmations, and ETH requires 12 now
- **THEN** a failed result is published with the reason "The deposit has 11 of the 12 confirmations ETH requires"

#### Scenario: Return attempted before the deposit stopped being returnable
- **WHEN** a redelivered return, whose earlier delivery attempted the send but which the vendor does not show as sent, names a deposit that is now dropped or below its count
- **THEN** the return is left in flight and not sent again

### Requirement: Results go through the outbox, keyed by the Exchange
custody-service SHALL write each result through its outbox in the same commit as the transfer's change, keyed by the Exchange ID, or by the Deposit Address for a return with no Exchange (ADR-0014), and send it to the transfer result topic after commit.

#### Scenario: Result published
- **WHEN** a transfer completes
- **THEN** a record keyed by its Exchange ID with the result's fields arrives on the transfer result topic

### Requirement: Consumed topics have bounded retries and a dead-letter topic
Each topic custody-service consumes SHALL be retried a bounded number of times on a transient failure, and a record that cannot be processed SHALL go to that topic's dead-letter topic, where each record is logged at ERROR and counted on `messaging.dlq.messages` tagged with the original topic, the metric the alert watches.

#### Scenario: Unreadable record
- **WHEN** a record on the transfer request topic is not JSON
- **THEN** it reaches the dead-letter topic without retries and `messaging.dlq.messages` counts it

#### Scenario: Vendor stays unavailable
- **WHEN** the vendor answers 503 to every attempt of a request
- **THEN** the request is tried five times in all over more than the claim (waits of 1, 3, 9 and 27 s), each attempt with the same dedupe key, then dead-lettered and counted

#### Scenario: Dead letter keeps its key's partition
- **WHEN** a record read from one partition of a consumed topic is dead-lettered
- **THEN** it is written to the partition of the dead-letter topic its key selects, so one Exchange's dead letters stay in order

#### Scenario: Release fails for a while
- **WHEN** a Deposit Address release fails with a transient error on every attempt
- **THEN** it is tried three times in all, then dead-lettered and counted

### Requirement: The network fee of a transfer can be estimated
custody-service SHALL answer on an internal route (`/internal/v1/**`, ADR-0017) the custody vendor's current network fee estimate for one transfer of an Asset, with the Asset the fee is paid in.

#### Scenario: Estimate for BTC
- **WHEN** the fee estimate for BTC is asked and the vendor's rate is 20000 satoshi per kB, with an estimate size of 250 bytes
- **THEN** the answer is a fee of 0.00005 in BTC

#### Scenario: Estimate for an ERC-20 Asset
- **WHEN** the fee estimate for USDC is asked
- **THEN** the answer's fee is in ETH, from the vendor's gas price times the gas configured for USDC

#### Scenario: Unknown Asset
- **WHEN** the fee estimate of an Asset that is not supported is asked
- **THEN** it is refused with 400 and error code `CSW-CUS-0001`

#### Scenario: Vendor unavailable
- **WHEN** the vendor times out, cannot be reached or answers 5xx while the estimate is asked
- **THEN** it is answered 503 with error code `CSW-CUS-0006` (ADR-0019)

#### Scenario: Vendor refuses or breaks the estimate
- **WHEN** the vendor answers the estimate with another 4xx, or with a body that cannot be read or without the rate the Asset's network needs
- **THEN** a 4xx is answered with a sanitised 500 and error code `CSW-CUS-0004`; an answer that cannot be used is answered 503 with error code `CSW-CUS-0006` (ADR-0019: an answer we cannot use is unavailable)

### Requirement: Business tests drive transfers through Kafka
Transfers SHALL be covered by business tests that publish requests to the transfer request topic, deliver the custody vendor's signed transfer webhooks to the webhook route, stub the custody vendor with WireMock, and assert on the vendor calls made and the results published.

#### Scenario: Transfer flows end to end
- **WHEN** the business tests publish a sweep, a refund, a move to and a refund out of the holding wallet, a return of a deposit no Exchange holds, a redelivered request, a request delivered twice at once, a request whose dead delivery's claim is live, and a refused send, and deliver the vendor's webhooks for the accepted sends
- **THEN** each produces the vendor calls and the result the scenarios above describe, the redelivered request is sent once, every send and look-up of a request carries the same dedupe key, and no redelivery is dead-lettered

#### Scenario: Outgoing transfer webhooks end to end
- **WHEN** the business tests deliver the vendor's webhooks for accepted sends that confirm, fail on chain, are replaced by a transfer that confirms, are replaced by one that cannot be read, are removed after their completed result, and are delivered twice
- **THEN** each publishes the result, or nothing, that the scenarios of this capability describe

### Requirement: Transfer and release contracts live in the -api module
The transfer request, the transfer result and the Deposit Address release request SHALL be contracts in `custody-service-api`, each on a topic whose name carries its version, and SHALL be checked for binary compatibility by japicmp against the published baseline (ADR-0014).

#### Scenario: Contracts compiled against by both sides
- **WHEN** exchange-service depends on `custody-service-api`
- **THEN** it finds the three contracts and the names of their topics there, and `make check` runs japicmp on the module

### Requirement: An accepted send completes when it confirms on chain
custody-service SHALL publish the completed result of a transfer whose send the vendor accepted when the vendor's transfer webhook, fetched from the vendor's API (ADR-0012), reports that send `confirmed`. The webhook's transfer SHALL be matched to the transfer by its `sequenceId`, or by the vendor transfer ID or hash custody-service recorded for the send. A send of our wallet that matches no transfer SHALL publish nothing.

#### Scenario: Sweep confirms
- **WHEN** the vendor accepted a sweep of 0.5 ETH, and a webhook names its transfer, which the vendor's API reports `confirmed` with fee 21000000000000 wei
- **THEN** a completed result is published with the vendor's transfer ID, the hash and a network fee of 0.000021 ETH, and the webhook is answered 200

#### Scenario: Refund out of the holding wallet confirms
- **WHEN** the vendor accepted a refund out of the holding wallet, and a webhook from the holding wallet names its transfer, which the vendor's API reports `confirmed`
- **THEN** a completed result is published for the refund

#### Scenario: Webhook while the send is still unconfirmed
- **WHEN** a webhook names an accepted send that the vendor's API reports `unconfirmed`
- **THEN** nothing is published and the transfer stays in flight

#### Scenario: Confirmed before the delivery recorded the acceptance
- **WHEN** a webhook names a send, matched by its `sequenceId`, that the vendor reports `confirmed` while the transfer still waits for its delivery to record the vendor's answer
- **THEN** the completed result is published once, and the delivery that later records the vendor's answer publishes nothing

#### Scenario: Send that is none of ours
- **WHEN** a webhook names a send out of our wallet that matches no transfer
- **THEN** it is answered 200 and nothing is published

#### Scenario: Vendor unavailable while the send is fetched
- **WHEN** the vendor times out, cannot be reached or answers 5xx while a send's webhook is handled
- **THEN** the webhook is answered 503 with error code `CSW-CUS-0006`, nothing changes, and the vendor may deliver it again (ADR-0019)

### Requirement: An accepted send that fails on chain publishes a failed result
custody-service SHALL publish a failed result, and log the transfer at ERROR for an operator, when the vendor reports the send it accepted, as the transfer records it (its vendor transfer ID or hash), as `failed`, `rejected` or `removed` before the transfer's completed result was published. A dead send the transfer no longer records, and a dead send that replaced another, SHALL fail nothing (ADR-0022). A returned deposit SHALL be let go.

#### Scenario: Accepted send fails on chain
- **WHEN** the vendor accepted a refund, and a webhook names its transfer, which the vendor's API reports `failed`
- **THEN** a failed result is published with the reason "The custody vendor reports the send as failed", the vendor's transfer ID, the hash and the fee the vendor reported, and an ERROR is logged with the transfer's public ID

#### Scenario: Return of a deposit fails on chain
- **WHEN** an accepted return of a deposit is reported `failed`
- **THEN** its deposit is let go, so another return of it may be sent

#### Scenario: Move to the holding wallet fails on chain
- **WHEN** an accepted move to the holding wallet is reported `failed`
- **THEN** its failed result names no destination, as for a move to the holding wallet that was never sent

#### Scenario: A send the transfer no longer records is reported dead
- **WHEN** an accepted transfer records the transfer that replaced its first send, and a webhook names that first send, which the vendor reports `failed`, `rejected` or `removed` rather than `replaced`
- **THEN** nothing is published, the transfer stays in flight with the replacement recorded, an ERROR is logged with the transfer's public ID, and the webhook is answered 200

### Requirement: A replaced send follows its replacement
custody-service SHALL treat a send the vendor reports `replaced` as moved by the transfer that replaced it: it SHALL read the replacement through `replacedBy` and take the transfer from it, its vendor transfer ID, hash and fee included, following a replacement that is itself replaced at most a bounded number of times. It SHALL never publish a failed result for a replaced send (ADR-0022). When the replacement cannot be read, the transfer SHALL stay in flight and be logged at ERROR.

#### Scenario: Replaced by a transfer that confirms
- **WHEN** a webhook names an accepted send the vendor reports `replaced`, whose `replacedBy` names a transfer the vendor reports `confirmed`
- **THEN** a completed result is published with the replacement's transfer ID, hash and fee

#### Scenario: Replaced by a transfer not yet confirmed
- **WHEN** the replacement is `unconfirmed`
- **THEN** nothing is published, the transfer records the replacement's transfer ID and hash, and the replacement's own confirmation webhook completes it

#### Scenario: Replacement's webhook comes first
- **WHEN** a webhook names a transfer that the vendor reports as replacing the send of an accepted transfer, before any webhook about the replaced send
- **THEN** it is matched to that transfer through the transfer it replaces, and the transfer is taken from it

#### Scenario: Replacement cannot be read
- **WHEN** a replaced send names no replacement, the replacement is in a state that moved no coins (reached through `replacedBy`, or named by its own webhook as a transfer that replaces another), or the chain of replacements is longer than the bound
- **THEN** nothing is published, the transfer stays in flight, an ERROR is logged with the transfer's public ID, and the webhook is answered 200
- **AND** when the transfer's failed result was already published, nothing more is logged at ERROR about it

#### Scenario: Vendor refuses or breaks the replacement's read
- **WHEN** the vendor answers the replacement's read with a 4xx, with 2xx and a body that cannot be read or no transfer, or with 3xx
- **THEN** the webhook is answered as a failed read of the webhook's own transfer is (ADR-0019): a 4xx with a sanitised 500 and error code `CSW-CUS-0004`, an answer that cannot be used with 503 and error code `CSW-CUS-0006`; nothing changes, and the vendor delivers it again
- **AND** a redelivered request whose look-up meets a 4xx on the replacement's read stays in flight, is not sent again and is dead-lettered for an operator; one that meets an answer that cannot be used is tried again, as "Broken answer about a replacement found by the look-up" says

#### Scenario: Broken replacement read settled on redelivery
- **WHEN** a webhook about a replaced send is answered 503 because the replacement's read could not be used, and the vendor delivers it again once the replacement reads as `confirmed`
- **THEN** the redelivery is answered 200 and one completed result is published, with the replacement's transfer ID, hash and fee

#### Scenario: Vendor unavailable while the replacement is read
- **WHEN** the vendor times out or answers 5xx while the replacement is read
- **THEN** the webhook is answered 503 and nothing changes, so the vendor delivers it again

### Requirement: A send undone after its completed result publishes nothing more
custody-service SHALL publish nothing more for a transfer whose completed result was published when the vendor later reports its send `removed` (a re-org), `failed` or `rejected`, and SHALL log it at ERROR for an operator, so each request keeps one result.

#### Scenario: Removed after it completed
- **WHEN** a webhook names a send whose completed result was published, and the vendor's API reports it `removed`
- **THEN** nothing is published, an ERROR is logged with the transfer's public ID, and the webhook is answered 200

### Requirement: An accepted send that does not confirm in time is alerted on
custody-service SHALL, in a scheduled job that runs on one replica at a time, log at ERROR once each transfer whose send the vendor accepted longer ago than `application.transfer.confirmation-deadline` and that has not confirmed. The job SHALL call no vendor and SHALL change no transfer's status: the transfer stays in flight.

#### Scenario: Overdue send
- **WHEN** a send was accepted three hours ago, the deadline is two hours and the send has not confirmed
- **THEN** an ERROR is logged with the transfer's public ID, and the transfer stays in flight with no result

#### Scenario: Alerted once
- **WHEN** the job runs again, or on another replica, after it alerted on a transfer
- **THEN** it logs nothing more about that transfer

#### Scenario: Confirmed in time
- **WHEN** a send confirms before the deadline
- **THEN** the job never alerts on it

#### Scenario: Default deadline
- **WHEN** the environment sets no confirmation deadline
- **THEN** the deadline is two hours

#### Scenario: Transfer settled after the job read it
- **WHEN** a webhook settles an overdue transfer, or another run alerts on it, after the job read it and before it alerts on it
- **THEN** the job logs nothing at ERROR about it and goes on with the next transfer

#### Scenario: Alert that cannot be recorded
- **WHEN** recording the alert on one transfer fails
- **THEN** the failure is counted on that transfer and the job goes on with the next ones, each tried once a run, so no transfer holds the others back
- **AND** at `application.schedule.transfer-confirmation-overdue.max-attempts` (default 5) failures, the job logs the transfer at ERROR for an operator and alerts on it no more; it stays in flight with no result

### Requirement: Each vendor event about a send is handled once
Processing the same webhook about a send again, or concurrently, SHALL change the transfer once: a replay SHALL publish nothing new.

#### Scenario: Replayed confirmation
- **WHEN** the webhook that completed a transfer is delivered again and the vendor still reports the send `confirmed`
- **THEN** exactly one completed result is published

#### Scenario: Concurrent confirmations
- **WHEN** two webhooks about the same confirmed send are handled at the same moment
- **THEN** exactly one completed result is published, and a webhook whose change lost the race is answered 409 with error code `CSW-CUS-0008` so the vendor delivers it again

### Requirement: A broken vendor answer to a transfer request is tried again
custody-service SHALL treat a vendor answer it cannot use (2xx with a body that cannot be read or lacks a field it needs, or 3xx) while it handles a transfer request as it treats an unavailable vendor (ADR-0019): no result is published, the transfer is not failed, and the request is tried again within the consumer's bounded attempts, then dead-lettered.

#### Scenario: Broken answer to the address check
- **WHEN** the vendor answers the check of a request's destination address with a body that cannot be read or without `isValid`, and answers it on the next attempt
- **THEN** no failed result is published, the request is tried again, and the transfer is sent once and completes

#### Scenario: Broken answer about a replacement found by the look-up
- **WHEN** a redelivered request's look-up under its dedupe key finds a send the vendor reports `replaced`, and the vendor's answer to the read of the replacement cannot be read
- **THEN** no result is published, the transfer stays in flight and is not sent again, and the request is tried again within its bounded attempts, then dead-lettered for an operator

#### Scenario: The send's own answer cannot be read
- **WHEN** the vendor answers a send with 2xx and a body that cannot be read
- **THEN** the send's outcome is unknown, never "not sent" (ADR-0022): no failed result is published, the transfer keeps its recorded send attempt, and the next attempt looks the send up by its dedupe key and settles the transfer from what the vendor reports, without sending again
