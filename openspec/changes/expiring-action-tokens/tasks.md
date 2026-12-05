## 1. Token lifetime

- [x] 1.1 `ActionTokenLifetime`, `NotifierProperties.actionTokenLifetime` (`ACTION_TOKEN_LIFETIME`, default `P7D`), its bean, `ActionTokenLifetimeTest` and `NotifierPropertiesIntegrationTest`
- [x] 1.2 `ActionTokenRepository.hashesIssuedAfter` and `ActionCredentials` asking for tokens issued within the lifetime; `ActionCredentialsTest`, `ActionTokenRepositoryAdapterIntegrationTest.shouldReadOnlyTheHashesOfTokensIssuedAfterTheInstant`, `GuestExchangeControllerIntegrationTest.shouldRefuseAnAnswerWithAnActionTokenPastItsLifetime`
- [x] 1.3 The token notices say the link works for a limited time (`NoticeComposerTest`)
- [x] 1.4 ADR-0009's token paragraph, the `harness.md` row, and #135's body
