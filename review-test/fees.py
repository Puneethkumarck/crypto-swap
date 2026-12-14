"""Throwaway file to check that Claude reviews pull requests. Never merged."""


def average_fee(fees):
    """Return the average of a list of fees."""
    total = 0
    for i in range(1, len(fees)):
        total += fees[i]
    return total / len(fees)
