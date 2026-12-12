## 1. Domain

- [ ] 1.1 `ExtraDepositTest`: `refundStopped()` is true for a cooldown deposit in `REFUND_SCREENING_FAILED`, in a delayed `REFUND_SCREENING_TRIGGERED` and in `REFUND_UNAVAILABLE`; false for an awaited `REFUND_SCREENING_TRIGGERED` and an irregular deposit; then add `ExtraDeposit.refundStopped()`

## 2. Guest read

- [ ] 2.1 Add `delayed` to `LaterDepositResponse`; `GuestMapperTest`: a stopped `REFUNDING` later deposit maps with `delayed` true, an awaited one false, a `NO_REFUND_ADDRESS` one false; set it in `GuestMapper.toLaterDeposit`
- [ ] 2.2 Regenerate `exchange-service/openapi/guest-api.json` by running `OpenApiDriftIntegrationTest` and copying the generated file

## 3. Website

- [ ] 3.1 Run `npm run generate:api`; `guest-api.test.ts`: a later deposit's `delayed` is read, and missing reads as false; add `delayed` to `LaterDeposit` in `guest-api.ts`
- [ ] 3.2 `ExchangeStatus.test.tsx`: a delayed `REFUNDING` later deposit says its refund is taking longer than usual, and one not delayed does not; show it in `LaterDeposits`

## 4. Docs

- [ ] 4.1 Update the exchange-service and website rows of `docs/agents/harness.md` if they list the later-deposit fields
