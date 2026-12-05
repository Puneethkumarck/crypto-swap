// The checks the form makes on the Guest's details before the review, matching what exchange-service refuses as
// malformed (exchange-creation spec). Whether an address is valid for its coin is exchange-service's to judge.

export type Details = { recipientAddress: string; refundAddress: string; email: string };
export type DetailField = keyof Details;
export type DetailErrors = Partial<Record<DetailField, string>>;

export const MAX_ADDRESS_LENGTH = 128;
const MAX_EMAIL_LENGTH = 254;
// exchange-service's CreateExchangeRequest.EMAIL_PATTERN: one plain address with a dotted domain (#41).
const EMAIL =
  /^(?=[^@]{1,64}@)[A-Za-z0-9!#$%&'*+/=?^_{|}~-]+(?:\.[A-Za-z0-9!#$%&'*+/=?^_{|}~-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}$/;

export const MESSAGES = {
  recipientMissing: "Enter the address that will receive your coins.",
  addressTooLong: `An address has at most ${MAX_ADDRESS_LENGTH} characters.`,
  notAnEmail: "This is not an email address.",
} as const;

// A pasted address often brings a space or a line break with it.
export function trimAddress(text: string): string {
  return text.trim();
}

export function checkDetails(details: Details): DetailErrors {
  const errors: DetailErrors = {};
  if (details.recipientAddress === "") {
    errors.recipientAddress = MESSAGES.recipientMissing;
  } else if (details.recipientAddress.length > MAX_ADDRESS_LENGTH) {
    errors.recipientAddress = MESSAGES.addressTooLong;
  }
  if (details.refundAddress.length > MAX_ADDRESS_LENGTH) {
    errors.refundAddress = MESSAGES.addressTooLong;
  }
  const email = details.email.trim();
  if (email !== "" && (!EMAIL.test(email) || email.length > MAX_EMAIL_LENGTH)) {
    errors.email = MESSAGES.notAnEmail;
  }
  return errors;
}
