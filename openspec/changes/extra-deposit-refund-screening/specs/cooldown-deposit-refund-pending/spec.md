## MODIFIED Requirements

### Requirement: One Refund Address serves every waiting deposit
The Exchange's Refund Address, once given by the Guest (exchange-refund) or set by an operator, SHALL be the one Refund Address for every record waiting on it. In the transaction that puts it on file, exchange-service SHALL tell the Workflow of each waiting record through the outbox, and tell the Exchange's own Workflow only when its Stage waits for an address. Each told record SHALL then have the address screened (refund-screening) and, once screening proceeds, be refunded to it: a record not yet moved from the Deposit Address as a screened cooldown deposit is (extra-deposits), a moved one from the holding wallet. An operator SHALL also be able to set another Refund Address while a record's refund screening is in `REFUND_SCREENING_FAILED` or a delayed `REFUND_SCREENING_TRIGGERED`, unless the Exchange's own refund is under way for the address on file; the same transaction SHALL tell the Workflow of each record in `REFUND_SCREENING_TRIGGERED` or `REFUND_SCREENING_FAILED`.

#### Scenario: Two deposits waiting
- **WHEN** a Guest gives Refund Address `bc1qguest` with the action secret to a Finished Exchange with two cooldown deposits in `REFUND_ADDRESS_MISSING`, and both screenings proceed
- **THEN** the answer is 200, `bc1qguest` is on file, both records' Workflows are told, and two returns to `bc1qguest` are requested

#### Scenario: Address given by an operator
- **WHEN** an operator sets Refund Address `bc1qops` on an Expired Exchange with one cooldown deposit waiting, and its screening proceeds
- **THEN** the answer is 200, the record's Workflow is told, and its return to `bc1qops` is requested

#### Scenario: Deposit after the address
- **WHEN** a cooldown deposit is screened after the Exchange's Refund Address was given for an earlier one
- **THEN** that address is screened afresh and the deposit is refunded to it without waiting for an address

#### Scenario: Another address after a refused screening
- **WHEN** a record's refund screening of `bc1qold` stopped it in `REFUND_SCREENING_FAILED` and an operator sets Refund Address `bc1qnew` on its Finished Exchange
- **THEN** the answer is 200, `bc1qnew` is on file, the record's Workflow is told, and `bc1qnew` is screened under the next number

#### Scenario: No other address while the Exchange's own refund is under way
- **WHEN** a record's refund screening stopped it and the Exchange's own refund to the address on file is under way
- **THEN** an operator's Refund Address is refused as it was before

### Requirement: A claim after the move is refunded from the holding wallet
When a Refund Address reaches a record in `HOLDING_POSTING_COMPLETED`, the record SHALL have the address screened (refund-screening) first. Once screening proceeds, the Activity that applies it SHALL read the fee estimate for BTC and ETH and request `REFUND_FROM_HOLDING` of the amount moved less it to the screened address with reference `{exchangeId}:X{hash}:CLAIM:{N}`, moving the record to `HOLDING_REFUND_TRIGGERED` with no Status change. An amount moved no larger than the fee SHALL settle the record in `NOTHING_TO_REFUND`. A fee read refused, unusable or unreachable SHALL stop it in `HOLDING_REFUND_FAILED` at ERROR. The result SHALL be applied once: completed moves it to `HOLDING_REFUND_COMPLETED` and requests the Posting `{exchangeId}:X{hash}:CLAIMED:{N}` with unclaimed-funds' refund-from-holding entries; failed moves it to `HOLDING_REFUND_FAILED` at ERROR, and an operator's retry screens the address again before the next `CLAIM`; past `EXCHANGE_REFUND_TIMEOUT` with no result it stays `HOLDING_REFUND_TRIGGERED`, delayed with a retry offered (#39), and a late result is still applied. The Posting recorded SHALL settle the record (`HOLDING_REFUND_POSTING_COMPLETED`); refused SHALL stop it in `HOLDING_REFUND_POSTING_FAILED` at ERROR; past the Posting timeout it stays `HOLDING_REFUND_POSTING_TRIGGERED`, delayed with a retry offered, and a late recorded result settles it. A refund posted SHALL NOT restart the cooldown again.

#### Scenario: Refund from the holding wallet
- **WHEN** a Refund Address is given for a record whose 0.0099 BTC is in the holding wallet, its screening proceeds, the fee estimate is 0.0001 BTC, and custody-service confirms the 0.0098 BTC refund with a fee of 0.00008 BTC
- **THEN** one transfer request with purpose `REFUND_FROM_HOLDING` for 0.0098 BTC to that address and reference `{exchangeId}:X{hash}:CLAIM:1` was published, and the Posting request holds `OWED_TO_GUESTS` debit 0.0099, `HOLDING_WALLET` credit 0.0098, `NETWORK_FEES` credit 0.0001, `NETWORK_FEES` debit 0.00008 and `HOLDING_WALLET` credit 0.00008, all in BTC

#### Scenario: Ledger nets to zero for the Guest
- **WHEN** the deposit, move and refund Postings of one cooldown deposit are summed
- **THEN** `OWED_TO_GUESTS` for that deposit is zero

#### Scenario: Nothing left after the move
- **WHEN** a Refund Address is given for a record whose 0.0001 BTC is in the holding wallet, its screening proceeds, and the fee estimate is 0.0001 BTC
- **THEN** no transfer request is published and the record is `NOTHING_TO_REFUND`
