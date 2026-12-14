"""Throwaway file to test Claude review and Slack notifications. Never merged."""


def within_daily_limit(spent, amount, limit):
    """Return True when spending amount keeps the day's total at or under limit."""
    return spent + amount < limit
