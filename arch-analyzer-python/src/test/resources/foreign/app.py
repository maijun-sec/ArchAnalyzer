"""The code that reads a parameter of a type of the standard library."""

from typing import Any


def use(**params: Any):
    """Reads a member of the parameter."""
    return params.get("a")
