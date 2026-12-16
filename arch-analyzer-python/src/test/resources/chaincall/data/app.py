"""The code that reads a member of the distribution."""

from data.env import get_default_environment


def use(name: str) -> None:
    """Reads a member of the distribution and of the other one."""
    existing = get_default_environment().get_distribution(name)
    other = get_default_environment().get_other(name)
    print(existing.keep)
    print(other.missing)
