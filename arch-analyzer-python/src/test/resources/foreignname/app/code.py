"""The code that names the classes of the standard library."""

from io import BytesIO
from typing import TypeVar

RT = TypeVar("RT")


def read_stream() -> int:
    """Reads a member of the object of the standard library."""
    stream = BytesIO(b"x")
    return stream.seek(0)


def read_value(value: RT) -> int:
    """Reads a member of the object of the type variable."""
    return value.count
