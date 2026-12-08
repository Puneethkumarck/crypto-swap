## 1. Vendor read timeouts in the test profiles

- [x] 1.1 venue-service: Binance `read-timeout` 3000 in the `integration-test` and `business-test` profiles, the `venue-order` and `withdrawal` claims 11 s with the stated relation updated; the slowed stubs in `BinanceVenueAdapterIntegrationTest`, `BinanceOrderAdapterIntegrationTest` and `WithdrawalBusinessTest` answer after 4 s, and `WithdrawalBusinessTest`'s claim follows the profile. Run those classes and `VenueOrderBusinessTest`.
- [x] 1.2 custody-service: BitGo `read-timeout` 3000 in the `integration-test` profile; `BitGoWalletAdapterIntegrationTest`'s slowed stub answers after 4 s. Run the custody-service integration test classes that stub BitGo late or test a timeout.
- [x] 1.3 compliance-service: Didit `read-timeout` 3000 in the `integration-test` profile. Run the Didit adapter integration test classes.
- [x] 1.4 venue-service-client: `VenueServiceClientTest` reads with 4000. Run it.

## 2. Container start-up

- [x] 2.1 Each service's `TestcontainersConfiguration` gives Kafka, MySQL and (exchange-service) Temporal `STARTUP_TIMEOUT_ON_A_LOADED_MACHINE` (3 minutes). Run one integration test class per service.

## 3. Check

- [x] 3.1 `make fast` passes.
