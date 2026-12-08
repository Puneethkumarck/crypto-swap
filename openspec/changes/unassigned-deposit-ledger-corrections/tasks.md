# Tasks

## 1. Domain

- [x] 1.1 In `UnassignedDepositTest`, test-first, add the `DROP_POSTING_*` statuses, their transitions and the mirror Posting request:
  - a drop of a `DEPOSIT_POSTING_COMPLETED` deposit gives `DROP_POSTING_TRIGGERED`, with reference `{key}:DEPOSIT_DROPPED`, `DEBIT OWED_TO_UNKNOWN_SENDERS` and `CREDIT CUSTODY` for the full amount;
  - `POSTED` and `REFUSED` give `DROP_POSTING_COMPLETED` and `DROP_POSTING_FAILED`;
  - the `DROP_POSTING_*` statuses are not returnable, and `awaitedReference()` covers `DROP_POSTING_TRIGGERED`.

  Verify with `test --tests '*UnassignedDepositTest'`.
- [x] 1.2 In `UnassignedDepositTest`, test-first: a failed return with a fee above zero moves on to `RETURN_FEE_POSTING_TRIGGERED` and publishes the fee Posting request (`{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}`, `DEBIT NETWORK_FEES`, `CREDIT CUSTODY`, in BTC, and in ETH for a USDT deposit); without a fee it stays `RETURN_FAILED` and publishes nothing; `POSTED` and `REFUSED` give `RETURN_FEE_POSTING_COMPLETED` and `RETURN_FEE_POSTING_FAILED`, both returnable. Verify with the same test class.
- [x] 1.3 Add the three `DROP_POSTING_*` and the three `RETURN_FEE_POSTING_*` statuses to `UnassignedDepositStatus` in `exchange-service-api`, and verify that `compileJava` passes.

## 2. Handlers

- [x] 2.1 In `UnassignedDepositDroppedHandlerTest`, test-first:
  - a drop of a `DEPOSIT_POSTING_COMPLETED` deposit saves `DROP_POSTING_TRIGGERED` and publishes the mirror;
  - a drop of a `DEPOSIT_POSTING_TRIGGERED` deposit records `droppedAt` and publishes nothing;
  - a drop of `DEPOSIT_POSTING_FAILED` or a returned deposit keeps today's ERROR behaviour;
  - a redelivered drop does nothing.

  Verify the class passes.
- [x] 2.2 In `UnassignedDepositPostedHandlerTest`, test-first:
  - `POSTED` for a dropped deposit in `DEPOSIT_POSTING_TRIGGERED` saves `DEPOSIT_POSTING_COMPLETED` then `DROP_POSTING_TRIGGERED`, and publishes the mirror;
  - `REFUSED` gives `DEPOSIT_POSTING_FAILED` and publishes nothing;
  - the mirror's `POSTED` and `REFUSED` give `DROP_POSTING_COMPLETED` and `DROP_POSTING_FAILED`;
  - the fee Posting's `POSTED` and `REFUSED` give `RETURN_FEE_POSTING_COMPLETED` and `RETURN_FEE_POSTING_FAILED`, and a result for an earlier attempt changes nothing.

  Verify the class passes.
- [x] 2.3 In `UnassignedDepositReturnSettledHandlerTest`, test-first: a `FAILED` result with a fee publishes the fee Posting and no longer logs it as unrecorded. Verify the class passes.

## 3. Adapters and business test

- [x] 3.1 In `UnassignedDepositConsumersIntegrationTest`, add:
  - a drop of a posted deposit that publishes the mirror on the Posting request topic, keyed by the Deposit Address;
  - the mirror's `POSTED` result moving the deposit to `DROP_POSTING_COMPLETED`;
  - a failed return with a fee that publishes the fee Posting;
  - the fee Posting's `REFUSED` result being neither applied nor dead-lettered.

  In `UnassignedDepositControllerIntegrationTest`, a return of a `DROP_POSTING_COMPLETED` deposit answers 409 `CSW-EXC-0024`, and the list shows the status. Verify with `integrationTest --tests` on both classes.
- [x] 3.2 In `UnassignedDepositBusinessTest`, drive a deposit through its Posting and a drop, then publish the mirror's result. Check that the list shows `DROP_POSTING_COMPLETED` with when it was dropped, and that the mirror request is on its topic. Verify with `businessTest --tests UnassignedDepositBusinessTest`.
- [x] 3.3 Run `make fast` and verify it exits 0.

## Workflow follow-up

- Review, learnings and archive follow `/issue-to-pr` steps 4 to 6, and `make check` is the gate of step 7.
