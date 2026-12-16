"""The part of the shop that depends on the version of Python."""

import sys


class Versioned:
    """A class whose members depend on the version of Python."""

    def __init__(self) -> None:
        self.value = 1

    if sys.version_info < (3, 11):
        def _check(self, param):
            """The check that the versions below 3.11 use."""
            return param

    def check(self, param):
        """Checks the parameter."""
        return self._check(param)
