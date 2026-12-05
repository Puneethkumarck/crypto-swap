## 1. Token lifetime

- [x] 1.1 `ActionTokenLifetime`, `NotifierProperties.actionTokenLifetime` (`ACTION_TOKEN_LIFETIME`, default `P7D`), its bean, `ActionTokenLifetimeTest` and `NotifierPropertiesIntegrationTest`
- [x] 1.2 `ActionTokenRepository.hashesIssuedAfter` and `ActionCredentials` asking for tokens issued within the lifetime; `ActionCredentialsTest`, `ActionTokenRepositoryAdapterIntegrationTest.shouldReadOnlyTheHashesOfTokensIssuedAfterTheInstant`, `GuestExchangeControllerIntegrationTest.shouldRefuseAnAnswerWithAnActionTokenPastItsLifetime`
- [x] 1.3 The token notices say the link works for a limited time (`NoticeComposerTest`)
- [x] 1.4 ADR-0009's token paragraph, the `harness.md` row, and #135's body

## 2. Review fixes

- [x] 2.1 A lifetime from one minute to one year (a bare number binds as milliseconds); `ActionTokenLifetimeTest`, `NotifierPropertiesIntegrationTest.shouldNotStartWithATokenLifetimeOutsideOneMinuteToOneYear`
- [x] 2.2 Refund Address route: an expired token refused with the Exchange unchanged, and the secret admitted when every token has expired (`GuestExchangeControllerIntegrationTest`)
- [x] 2.3 The `exchange-notices` delta for the limited-time sentence; ADR-0009 says #42 and #43 are not built yet and that a retry after expiry is refused
