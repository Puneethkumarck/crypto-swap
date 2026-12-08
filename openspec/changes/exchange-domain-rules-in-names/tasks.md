## 1. Exchange aggregate

- [x] 1.1 Read the comments #149 deleted from `Exchange` (`git diff 89b37cf5 dd0dc69c`). For each one that stated a rule the code's names do not say, extract a private method or variable, or rename one. Run `ExchangeTest` and the other `domain.exchange.model.core` unit tests unchanged.

## 2. Command handler and signals

- [x] 2.1 Do the same for `ExchangeCommandHandler` and `ExchangeWorkflowSignals`. Run `ExchangeCommandHandlerTest` unchanged.

## 3. Workflow

- [x] 3.1 Do the same for `ExchangeWorkflowImpl`, keeping the order and number of Activity calls, timers and awaits. Run `ExchangeWorkflowImplTest` unchanged.

## 4. Unassigned deposit

- [x] 4.1 Do the same for `UnassignedDeposit`. Run `UnassignedDepositTest` unchanged.

## 5. Check

- [x] 5.1 `git diff origin/main -- '*/src/test*' '*/src/integration-test*' '*/src/business-test*' '*/src/testFixtures*'` is empty, and `make fast` passes.
