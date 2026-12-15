from source.Values import total

"""A type that reads a global variable of another package.

cross_package_global_accesses = 1, and the criterion of the rule is
cross_package_global_accesses >= 1.
"""


class Reader:
    """The type that reads the global variable of the other package."""

    def read(self) -> int:
        """Reads the global variable of the other package."""
        value = total
        return value
