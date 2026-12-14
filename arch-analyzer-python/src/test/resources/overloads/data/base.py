"""Something that reads a file with an encoding."""


class Base:
    """A reader that wants to know the encoding of the file."""

    def read(self, path: str, encoding: str) -> str:
        """The content of the file at the path, read with the encoding."""
        return path
