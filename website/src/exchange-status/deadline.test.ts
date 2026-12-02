import { formatDeadline } from "./deadline";

describe("formatDeadline", () => {
  it("writes the deadline in UTC", () => {
    expect(formatDeadline("2026-12-03T14:05:00Z")).toBe("3 December 2026, 14:05 UTC");
  });

  it("converts a deadline given with an offset to UTC", () => {
    expect(formatDeadline("2026-12-03T23:30:00-02:00")).toBe("4 December 2026, 01:30 UTC");
  });

  it("leaves a value that is not a date as it came", () => {
    expect(formatDeadline("soon")).toBe("soon");
  });
});
