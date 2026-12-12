## ADDED Requirements

### Requirement: A Refund Address refused by screening is shown beside the field
When exchange-service answers a Refund Address given on the status page with 400 `CSW-EXC-0048`, the page SHALL keep the address in the field and show exchange-service's message beside it, as it does for `CSW-EXC-0016`.

#### Scenario: Refund Address refused on the status page
- **WHEN** a Guest gives a Refund Address and exchange-service answers 400 `CSW-EXC-0048`
- **THEN** the page shows the answer's message beside the Refund Address field, and the address stays in the field
