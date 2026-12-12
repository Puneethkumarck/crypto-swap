## 1. Domain

- [ ] 1.1 `ExtraDeposit.dropLoss()`: a `RecordWriteOff` (`LOSSES` debit, `CUSTODY` credit, deposit amount, Exchange ID, origin `{exchangeId}:X{hash}:DROPPED`) when `droppedAt` is set and the return completed; empty when the return is requested, failed or absent, or no drop is reported. Unit tests in `ExtraDepositTest`
- [ ] 1.2 `UnassignedDeposit.dropLoss()`: the same for its Deposit Address with origin `{key}:DROPPED`, present only in `RETURN_COMPLETED` and `RETURN_POSTING_*` with a drop reported. Unit tests in `UnassignedDepositTest`

## 2. Handlers

- [ ] 2.1 `ExchangeCommandHandler.dropExtraDeposit` records the write-off when the dropped record's return went out, and logs the drop at ERROR naming the write-off; `applyExtraDepositTransfer` records it when a completed return is applied to a record already dropped. Tests in `ExchangeCommandHandlerTest`: each path, a requested return dropped then failed (no write-off), and each path run twice
- [ ] 2.2 `UnassignedDepositDroppedHandler` and `UnassignedDepositReturnSettledHandler` record it the same way. Tests in their handler tests: each path, a failed return (no write-off), and each path run twice

## 3. Integration and business tests

- [ ] 3.1 Integration test through the deposit-dropped consumer: a returned unassigned deposit dropped leaves one pending write-off for its Deposit Address
- [ ] 3.2 Business test in `ExtraDepositBusinessTest`: a returned extra deposit is dropped, the pending write-off is listed at `GET /ops/v1/write-offs` and approved at `/approval`, the Posting request debits `LOSSES` and credits `CUSTODY` keyed by the Exchange ID, and after `POSTED` the write-off reads `POSTING_COMPLETED`

## 4. Docs

- [ ] 4.1 `harness.md`'s exchange-service row and `CONTEXT.md` if a term changes: the drop after a sent return records a pending write-off
