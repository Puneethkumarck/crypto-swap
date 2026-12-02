import { isFinalStatus, statusLabel } from "./status-label";

describe("statusLabel", () => {
  it.each([
    ["WAITING", "Waiting"],
    ["CONFIRMING", "Confirming"],
    ["EXCHANGING", "Exchanging"],
    ["SENDING", "Sending"],
    ["FINISHED", "Finished"],
    ["AWAITING_APPROVAL", "Awaiting Approval"],
    ["VERIFYING", "Verifying"],
    ["FAILED", "Failed"],
    ["REFUND_PENDING", "Refund Pending"],
    ["REFUNDED", "Refunded"],
    ["EXPIRED", "Expired"],
  ])("names %s as %s", (status, label) => {
    expect(statusLabel(status)).toBe(label);
  });

  it("shows a Status it does not list as exchange-service names it", () => {
    expect(statusLabel("ON_HOLD")).toBe("ON_HOLD");
  });

  it("does not take a name inherited by every object for a Status", () => {
    expect(statusLabel("toString")).toBe("toString");
  });
});

describe("isFinalStatus", () => {
  it.each(["FINISHED", "REFUNDED"])("counts %s as final", (status) => {
    expect(isFinalStatus(status)).toBe(true);
  });

  it.each(["WAITING", "CONFIRMING", "FAILED", "EXPIRED", "REFUND_PENDING", "ON_HOLD"])(
    "does not count %s as final",
    (status) => {
      expect(isFinalStatus(status)).toBe(false);
    },
  );
});
