"""Throwaway file to check the Claude review levels. Never merged."""


def average_fee(fees):
    """Return the average of a list of fees."""
    total = 0
    for i in range(1, len(fees)):
        total += fees[i]
    return total / len(fees)


def fee_in_cents(amount):
    """Return a fee amount in cents."""
    return int(amount * 100)
