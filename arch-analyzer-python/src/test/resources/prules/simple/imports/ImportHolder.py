from imports.Thing import Thing

"""A type that imports a name it never uses.

The name of the import is not mentioned in the file, so the file has one
unused import. The criterion of the rule is unused_imports >= 1.
"""


class ImportHolder:
    """The holder of the import."""

    def __init__(self) -> None:
        """Writes the one attribute of the holder."""
        self.value = 1
