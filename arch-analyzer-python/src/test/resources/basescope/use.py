"""A module that names its base classes with the module in front of them."""

import host


class Foreign(host.Base):
    """The base class is a class of a module outside the project."""


class Local(host.Thing):
    """The base class is a class of the project."""
