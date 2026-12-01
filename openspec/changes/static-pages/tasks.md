# Tasks

## 1. Footer and pages

- [x] 1.1 Add `SiteFooter` with the six links and render it in the root layout; verify with a footer test asserting each link by name and href, and the layout test showing the footer
- [x] 1.2 Add the How it works page; verify with a test for its heading, the no-sign-up-not-no-checks statement and the network warning
- [x] 1.3 Add the FAQ page; verify with a test for its heading, the no-sign-up-not-no-checks answer and the network warning
- [x] 1.4 Add `LegalPlaceholder` and the Terms of Service, Privacy Policy and AML/KYC policy pages; verify with a test that each page has its heading and the placeholder note above its text
- [x] 1.5 Add footer and page styles in `globals.css` that keep the 360-pixel layout without horizontal scrolling; verify with `make fast`

## 2. Support

- [x] 2.1 Add `supportEmail` and `SUPPORT_EMAIL`; verify with unit tests for unset, blank, padded and configured values
- [x] 2.2 Add `supportMailto`; verify with unit tests for the subject and body with and without an Exchange ID, URI-component encoding (spaces as `%20`, `&`, `?`, `#`, non-ASCII) and CRLF line breaks
- [x] 2.3 Add the client `SupportForm`; verify with tests that sending opens the expected `mailto:` link through the injected opener, that a blank message shows the inline error, keeps the Exchange ID and opens nothing, and that `fetch` is never called
- [x] 2.4 Add the Support page with the address as a mail link and the form; verify with a test for the heading, the `mailto:` link and the form, rendered with a `fetch` stub that is never called
- [x] 2.5 Declare `NEXT_PUBLIC_SUPPORT_EMAIL` as an input of `nextBuild` in `website/build.gradle` and name it in the website row of `docs/agents/harness.md`; verify by running `./gradlew :website:nextBuild` again unchanged (up to date) and with a different `NEXT_PUBLIC_SUPPORT_EMAIL` (runs again and inlines the address)

## 3. Integration

- [x] 3.1 Run `make check` and verify it exits 0
