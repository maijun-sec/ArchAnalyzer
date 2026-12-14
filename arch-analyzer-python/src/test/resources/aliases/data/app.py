"""The things that greet."""

from .alias import Alias


class ThroughAlias(Alias):
    """Something that greets through a name of its own."""

    def call(self) -> str:
        """The word of the greeting."""
        return self.greet()
