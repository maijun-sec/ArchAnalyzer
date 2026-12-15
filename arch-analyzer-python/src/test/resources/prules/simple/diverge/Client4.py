from diverge.DivergeTarget import DivergeTarget

"""A client that asks the diverging type for one thing."""


class Client4:
    """The client that asks for one thing."""

    def ask(self, target: DivergeTarget) -> int:
        """Asks the target for one thing."""
        return target.member4()
