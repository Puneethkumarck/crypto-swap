# Proposal

## Why

A deposit that does not fit its Exchange is logged and left in custody today (`TODO(#39)`): USDT or USDC sent to an ETH Deposit Address (they share one wallet), or a second transfer while the Exchange is in progress. Nobody owns it, so the funds are effectively lost to the sender. #39 gives every such deposit a record, a Verifying Status the Guest can see, a Ledger Posting, and an operator's return to an address the operator chooses, as decided on the issue (10 Dec, and the consolidated decision of 11 Dec).

## What Changes

- **Extra deposit record.** Each irregular deposit becomes its own record on the Exchange (`exchange_extra_deposit`), with its own state machine, status history and confirmations fixed at first sight. Its required confirmations and its "below the minimum returnable amount" verdict are fixed when it is first recorded.
- **When a transfer is irregular.**
  - One in another Asset than the Exchange's is irregular on arrival, in any Stage.
  - One in the Exchange's own Asset is irregular only once the Exchange's own deposit is confirmed, while the Stage's own Status is in progress (Confirming through Sending, Awaiting Approval, Verifying, Failed, Refund Pending).
  - Same-Asset transfers seen before the confirmation are kept on the Exchange row as candidates, and become records in the transaction that confirms the deposit.
  - A transfer that has a record is never taken as the Exchange's deposit.
  - A same-Asset deposit once the Stage's own Status is Finished, Refunded or Expired after the late window keeps today's behaviour (address kept, ERROR), left for #168.
- **A Workflow per extra deposit.** `ExtraDepositWorkflow`, ID `extra-deposit-{exchangeId}-{12-hex hash}`, started by signal-with-start through the outbox, whether or not the Exchange's own Workflow runs. It waits for the confirmations, requests the deposit-received Posting, then the operator's return or close, and runs the return and its Posting as triplets with `EXCHANGE_REFUND_TIMEOUT` and `EXCHANGE_POSTING_TIMEOUT`. Past a timeout it waits for an operator's retry, and it never closes while its record can still move funds.
- **Drops.** A drop of a recorded transfer goes to its record: before confirmation the record closes, and after the deposit Posting a reversing Posting is requested. A drop after a return was sent is logged at ERROR.
- **The Exchange is not paused.** It carries on with, or expires on, its own deposit. While any record counts as open, the Exchange's Status reads Verifying (`verifyingReason` `IRREGULAR_DEPOSIT`) and the guest read also answers `ownStatus`, so the Guest can still approve, give a Refund Address or follow the payout. The Notifier decides from the Exchange's own Status. The Status topic gets a record when the first record opens and when the last closes.
- **Minimum returnable amount** per Asset (`EXTRA_DEPOSIT_MINIMUM_RETURN_*`). A deposit below it is posted, opens no overlay and does not keep the address, and stays returnable.
- **Ops Console.** The Exchange view lists its extra deposits. Operators return one (`POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/return`), close one without a return (`.../close`), and retry a step after a timeout or refusal (`.../retry`). Each is recorded in the operator audit trail with its `Idempotency-Key` (`RETURN_EXTRA_DEPOSIT`, `CLOSE_EXTRA_DEPOSIT`, `RETRY_EXTRA_DEPOSIT_STEP`). Searching by Status Verifying finds Exchanges under the overlay.
- **Deposit Address.** The cooldown holds the address while a record counts as open. A new transition releases an address held for a record once no record is open and the cooldown has ended, run by the deposit's Workflow when it closes the last record. Holds made for #168's transfers are never undone.
- **References** fit custody-service's 64 characters: `{exchangeId}:X{10 hex}:{STEP}:{N}` with step tokens `DEPOSIT`, `RETURN`, `RETURNED`, `DROPPED`, `FEE`.
- **Docs.** ADR-0005, ADR-0024 and ADR-0030 admit a second Workflow type for a separate lifecycle. ADR-0011 and CONTEXT.md get the overlay rule. ADR-0029 covers the release by the deposit's Workflow. The `harness.md` Layout row is updated too.

## Capabilities

### New Capabilities
- `extra-deposits`: deposits an Exchange did not take as its own (wrong Asset, or a second transfer while in progress): their record, Workflow, Postings, the operator's return or close, and the Verifying overlay. #168 to #170 extend it.

### Modified Capabilities
- `exchange-deposit`: the requirement "Deposits that do not fit the Exchange change nothing yet" is replaced. Such deposits now go to `extra-deposits`.
- `deposit-address-cooldown`: another transfer keeps the address only for #168's case. An open extra deposit holds the address, and its release follows the last close.
- `exchange-workflow`: the Guest-facing Status is the Stage's Status unless an extra deposit counts as open.
- `exchange-notices`: notices are decided from the Exchange's own Status.
- `exchange-status-page`: under the overlay the page shows the Verifying notice for an irregular deposit and keeps the Guest's actions.
- `ops-console-exchanges`: the view lists extra deposits; search by Verifying includes the overlay.
- `operator-audit-trail`: three new actions on subject type `EXCHANGE`.

## Impact

- **exchange-service:**
  - domain: the Exchange aggregate with its `ExtraDeposit` children and candidates, and a new state machine;
  - a new Workflow type with its Activities, starter and signals, and changes to the Exchange Workflow's report follower;
  - routing in the deposit, drop, transfer-result and Posting-result consumers;
  - three Ops Console routes, migrations and configuration.
- **exchange-service-api** gains new request records, the `VerifyingReason` value, the `ownStatus` field, and extra-deposit fields on the Ops Exchange response. The OpenAPI document and the website's generated client change with them.
- **website:** the status page copy, and panels gated by `ownStatus`.
- **No change** to custody-service or ledger-service. custody-service already returns a deposit carrying its Exchange ID and refuses a dropped or unconfirmed one (#176). ledger-service accepts any balanced Posting under a new reference.
- **The return sends funds out**, so the pull request waits for a human merge (step 8.3).
