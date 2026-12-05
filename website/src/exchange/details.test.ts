import { checkDetails, MESSAGES, trimAddress } from "./details";

const VALID = { recipientAddress: "0xRecipient", refundAddress: "", email: "" };

describe("checkDetails", () => {
  it("accepts a Recipient Address alone", () => {
    expect(checkDetails(VALID)).toEqual({});
  });

  it("accepts every field given", () => {
    expect(
      checkDetails({ recipientAddress: "0xRecipient", refundAddress: "bc1qrefund", email: "guest@example.com" }),
    ).toEqual({});
  });

  it("needs a Recipient Address", () => {
    expect(checkDetails({ ...VALID, recipientAddress: "" })).toEqual({ recipientAddress: MESSAGES.recipientMissing });
  });

  it("refuses addresses longer than 128 characters", () => {
    const long = "a".repeat(129);

    expect(checkDetails({ ...VALID, recipientAddress: long, refundAddress: long })).toEqual({
      recipientAddress: MESSAGES.addressTooLong,
      refundAddress: MESSAGES.addressTooLong,
    });
  });

  it("accepts a plain address with a tag and a dotted domain", () => {
    expect(checkDetails({ ...VALID, email: "first.last+tag@mail.example.co.uk" })).toEqual({});
  });

  it("accepts an address of 128 characters", () => {
    expect(checkDetails({ ...VALID, refundAddress: "a".repeat(128) })).toEqual({});
  });

  it.each([
    "guest.example.com",
    "guest@",
    "@example.com",
    "gu est@example.com",
    `${"a".repeat(250)}@b.cd`,
    "guest@gmail",
    '"guest"@example.com',
    `${"a".repeat(65)}@example.com`,
    "guest@example.c",
    "guest..x@example.com",
  ])("refuses the email %s", (email) => {
    expect(checkDetails({ ...VALID, email })).toEqual({ email: MESSAGES.notAnEmail });
  });
});

describe("trimAddress", () => {
  it("removes spaces and line breaks around a pasted address", () => {
    expect(trimAddress(" bc1qrecipient \n")).toBe("bc1qrecipient");
  });
});
