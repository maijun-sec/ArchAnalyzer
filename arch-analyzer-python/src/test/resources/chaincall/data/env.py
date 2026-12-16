"""The environment of the shop."""

from data.base import Base, Other


class Env:
    """The environment of the shop."""

    def get_distribution(self, name: str) -> Base:
        """Gives the distribution of a name."""
        return Base()

    def get_other(self, name: str) -> Other:
        """Gives another distribution of a name."""
        return Other()


def get_default_environment() -> Env:
    """The environment of the shop."""
    return Env()
