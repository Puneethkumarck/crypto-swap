# Spec Delta

## ADDED Requirements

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

## MODIFIED Requirements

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
