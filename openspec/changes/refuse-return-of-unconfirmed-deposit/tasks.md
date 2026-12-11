## 1. Refuse the return

- [x] 1.1 `TransferServiceTest`: a dropped deposit and an unconfirmed deposit (11 of 12 ETH) fail with their reasons, the deposit is not held and nothing is sent; a deposit at exactly its count is held and sent; the existing return tests use a confirmed deposit
- [x] 1.2 `TransferService.refusalOfReturn` checks drop then confirmations through `ConfirmationThresholds`

## 1b. Review fixes

- [x] 1.3 `Deposit.requiredConfirmations` kept at creation (V7), used by the return check; older rows use the configured count; repository read-back of an older row
- [x] 1.4 Unit tests: a count raised after the deposit was seen still sends; an attempted redelivery of a now-unreturnable deposit stays in flight; a confirmed-then-dropped deposit is refused

## 2. Business tests

- [x] 2.1 `TransferBusinessTest`: the existing returns use the Asset's required confirmations; a return of an unconfirmed deposit, and one of a dropped deposit, publish a failed result and BitGo is not asked to send

## 3. Docs and checks

- [x] 3.1 `docs/agents/harness.md` custody-service row: a return is refused for a dropped or unconfirmed deposit (#176)
- [x] 3.2 `make fast`
