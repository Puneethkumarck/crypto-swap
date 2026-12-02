# Spec Delta

## MODIFIED Requirements

### Requirement: A request is recorded before it is sent and sent once
custody-service SHALL record each request under its idempotent reference before asking the vendor to send, and SHALL give the vendor a dedupe key that is the same on every attempt for that request, so a redelivered or retried request is never sent twice. A delivery SHALL hold the transfer by a committed claim while it calls the vendor (ADR-0022); the claim SHALL outlast every vendor call one delivery can make, and the request's bounded retries SHALL span longer than the claim. Just before asking the vendor to send, custody-service SHALL commit that a send was attempted; a later delivery of a transfer whose send was attempted SHALL first ask the vendor for a send under its dedupe key. The HTTP client SHALL send a send once and never resend it by itself.

#### Scenario: Redelivered after it finished
- **WHEN** a request that already has a result is delivered again
- **THEN** the vendor is not called and no second result is published

#### Scenario: Redelivered while in flight
- **WHEN** a request whose send was attempted but not confirmed (the process stopped, or the vendor did not answer) is delivered again
- **THEN** custody-service first asks the vendor for a transfer with that request's dedupe key; when there is one, the result is published from it and nothing is sent

#### Scenario: Connection closed without an answer
- **WHEN** the vendor takes a send and closes the connection without answering
- **THEN** the vendor receives the send once, the outcome is treated as unknown and never as not sent, and the send attempt is kept
- **AND** the next attempt asks the vendor for the send under its dedupe key before it sends anything; when the vendor has it, the result is published from it and the send is never repeated

#### Scenario: Answer whose body stalls
- **WHEN** the vendor answers a send with a status and headers and then stops sending the body while the connection stays open, a gzipped body that stops before its gzip header included
- **THEN** the call ends within the client's connect and read timeouts, the vendor receives the send once, the outcome is treated as unknown and never as not sent, and the send attempt is kept

#### Scenario: Send answered with a redirect
- **WHEN** the vendor, or a proxy in front of it, answers a send with a redirect (301, 302, 303, 307 or 308) and a Location
- **THEN** the redirect is not followed and nothing is sent to its Location, the vendor receives the send once, and the outcome is treated as unknown and never as not sent or failed

#### Scenario: Redelivered while a dead delivery's claim is live
- **WHEN** a delivery died after asking the vendor to send and the request is delivered again before its claim ends
- **THEN** the attempts that meet the claim are retried, the first attempt after the claim ends asks the vendor for the send under its dedupe key and publishes the result from it, and the request is not dead-lettered

#### Scenario: Delivered twice at once
- **WHEN** the same request is published twice to the transfer request topic, or two deliveries of it run at the same moment
- **THEN** one delivery records and claims it and the other finds it settled or meets the claim and is retried; the vendor is asked to send once, one result is published and nothing is dead-lettered

#### Scenario: Settled by a delivery whose claim was taken
- **WHEN** a delivery settles a transfer that another delivery has claimed since this one last saved it
- **THEN** the save is refused on the transfer's version and retried, and the result is published once, by the delivery that holds the claim

#### Scenario: Vendor sends after the transfer failed
- **WHEN** the vendor reports a send accepted for a transfer whose failed result was already published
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
