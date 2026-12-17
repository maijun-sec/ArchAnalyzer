"""The records of the shop."""

import typing


class Pair(typing.NamedTuple):
    """A pair of the shop."""

    name: str
    value: str

    def label(self) -> str:
        """The label of the pair."""
        return self.name + self.value
