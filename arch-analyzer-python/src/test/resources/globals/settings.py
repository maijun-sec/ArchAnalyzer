"""The settings of the project."""

RETRIES = 3


def attempts() -> int:
    """The number of times an operation is tried."""
    return RETRIES
