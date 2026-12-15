from stable.Stable import Stable

"""A package that depends on the stable one."""


class Client2:
    """The type of the client of the stable package."""

    def use(self, stable: Stable) -> int:
        """The value of the stable package."""
        return stable.one()
