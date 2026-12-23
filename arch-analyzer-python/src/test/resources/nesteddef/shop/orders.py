from dataclasses import dataclass


class c:
    """A class of the project whose name is the name of a local definition.

    The name of a class is the name of a class of the project, and the name
    that a body binds is a different thing: the frontend has to know which
    of the two a name stands for.
    """

    def amount(self):
        return 1


@dataclass
class d:
    """A data class of the project: the model holds the constructor of it."""

    value: int = 0
