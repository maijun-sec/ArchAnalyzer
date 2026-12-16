"""A class whose attribute holds an object of a type of the standard library."""

from typing import Any


class Configured:
    """Holds a configuration that the standard library names "Any"."""

    def __init__(self, config_holder: Any):
        """Holds what the caller gives."""
        self.config_holder = config_holder

    def build(self):
        """Reads a member of the configuration."""
        return self.config_holder.config_settings
