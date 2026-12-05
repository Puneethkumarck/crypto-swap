## ADDED Requirements

### Requirement: Awaiting Approval shows the original and the new Estimate side by side
When exchange-service answers Awaiting Approval, the page SHALL show the original Estimate (the amount to send and the Estimate) beside the new one (the amount received and the new receive amount), each with its Asset, say the rate moved against the Guest since they saw it, and show the deadline for the answer, and that no answer by then refunds the deposit. The copy SHALL state no threshold or timeout figure.

#### Scenario: Both Estimates shown
- **WHEN** exchange-service answers Awaiting Approval for an Exchange of 1 BTC with an Estimate of 60000 USDT and `approval` with 1 BTC received and a new receive amount of 58700 USDT
- **THEN** the page shows the Status Awaiting Approval, the original 1 BTC for 60000 USDT beside the new 1 BTC for 58700 USDT, and the deadline for the answer

#### Scenario: No figure of configuration
- **WHEN** the Awaiting Approval section is rendered
- **THEN** its text holds no percentage and no number of hours

#### Scenario: Not Awaiting Approval
- **WHEN** the Exchange is Exchanging
- **THEN** the page shows no Estimates side by side and no approve or decline button

### Requirement: Approve and decline need the action secret
With the action secret, the page SHALL show an approve and a decline button while no answer is given. Opened with the Exchange ID alone, it SHALL show no button and say the saved private link or the link in our email is needed to answer. Once exchange-service answers an `approval` answer, the page SHALL say which was given and show no button.

#### Scenario: Buttons with the action secret
- **WHEN** a Guest opens the private link of an Exchange in Awaiting Approval with no answer
- **THEN** the page shows an approve and a decline button

#### Scenario: Exchange ID alone
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for that Exchange in a browser that holds no action secret for it
- **THEN** the page shows both Estimates, no button, and says the saved private link or the link in our email is needed to answer

#### Scenario: Answer given
- **WHEN** exchange-service answers Awaiting Approval with `approval` answer `APPROVED`
- **THEN** the page says the new Estimate was approved and the Exchange continues, and shows no button

### Requirement: The answer is sent with the action secret
Pressing approve or decline SHALL send that answer with the action secret and an `Idempotency-Key` the browser makes for that answer and sends again unchanged on every retry of it, straight to exchange-service's guest route, and SHALL show the Exchange it answers. A read sent before the answer SHALL NOT replace that answer when it arrives after it. While the request is in flight both buttons SHALL be disabled.

#### Scenario: Approved
- **WHEN** the Guest presses approve and exchange-service answers 200 with `approval` answer `APPROVED`
- **THEN** the request carries `APPROVE`, the action secret and a random `Idempotency-Key`, and the page says the new Estimate was approved

#### Scenario: Retry of the same answer
- **WHEN** the Guest presses the same button again after an answer that asked to try again
- **THEN** the request carries the same `Idempotency-Key` as before; the other answer carries a new one

#### Scenario: Older read answers late
- **WHEN** a read sent before the answer answers Awaiting Approval with no answer after exchange-service answered the approval
- **THEN** the page keeps saying the new Estimate was approved and shows no button

#### Scenario: Wrong secret
- **WHEN** exchange-service answers 403 with `CSW-EXC-0030`
- **THEN** the page says this link cannot act on the Exchange and that the saved private link or the link in our email is needed

#### Scenario: No answer wanted any more
- **WHEN** exchange-service answers 409 with `CSW-EXC-0032`, as when the deadline passed or another tab answered first
- **THEN** the page reads the Exchange again and shows what it answers

#### Scenario: Unavailable or refused
- **WHEN** exchange-service answers 503, any other refusal, or no answer arrives
- **THEN** the page says the answer could not be sent and to try again, and the buttons can be pressed again

### Requirement: A refund after Awaiting Approval says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `ESTIMATE_DECLINED` SHALL read that the Guest declined the new Estimate, and `APPROVAL_TIMED_OUT` that no answer to the new Estimate came in time, with the refund's state shown as for any refund.

#### Scenario: Declined, refund in flight
- **WHEN** exchange-service answers Refund Pending with `failedReason` `ESTIMATE_DECLINED` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page says the Guest declined the new Estimate and that the refund is being sent, and shows no form

#### Scenario: No answer in time, no Refund Address
- **WHEN** exchange-service answers Refund Pending with `failedReason` `APPROVAL_TIMED_OUT` and a refund `NO_REFUND_ADDRESS`, opened with the private link
- **THEN** the page says no answer to the new Estimate came in time and shows the Refund Address form

#### Scenario: Declined, refund failed
- **WHEN** exchange-service answers Failed with `failedReason` `ESTIMATE_DECLINED`
- **THEN** the page says the Guest declined the new Estimate
