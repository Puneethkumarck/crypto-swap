## 1. Email check at creation

- [x] 1.1 Add `CreateExchangeRequest.EMAIL_PATTERN` and use it as `@Pattern(message = "must be a well-formed email address")` in place of `@Email`; extend `InvalidCreateExchangeRequestProvider` with `guest@gmail`, `"guest"@example.com`, a local part of 65 characters and `guest@example.c`, so `GuestExchangeControllerIntegrationTest.shouldRefuseAMalformedRequestNamingTheFieldAndAskingNoOne` refuses each
- [x] 1.2 Website: the same pattern in `website/src/exchange/details.ts`, with `details.test.ts` refusing `guest@gmail` and accepting `first.last+tag@mail.example.co.uk`

## 2. Notices and records

- [x] 2.1 `PostmarkEmailAdapterIntegrationTest`: a 422 with `ErrorCode` 300 is a refusal (`EmailRefusedException`), not undeliverable
- [x] 2.2 ADR-0028: a 422 that does not name the recipient (code 300) stays a refusal; ADR-0009: why action tokens do not expire, are not single-purpose and are not used up

## Workflow follow-up

- Review, archive and pull request as for any change; `make check` before the merge.
