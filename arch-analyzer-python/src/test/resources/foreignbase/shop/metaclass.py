"""A base class that the metaclass of a class of the standard library is."""

import typing


class Meta(type(typing.Protocol)):
    """The metaclass of the protocol of the standard library."""
