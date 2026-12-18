"""The app of the facets program.

The three readers take the same pair of parameters, they read the data of a
type of the other package, and the caller fills their parameters.
"""

from core.core import Counter
from core.core import Helper


class ReaderOne:
    """The first of the three readers: they take the same pair of parameters."""

    def read(self, helper: Helper, counter: Counter) -> int:
        """Reads the state of the helper of the other package."""
        return helper.one + helper.two + helper.three


class ReaderTwo:
    """The second of the three readers."""

    def read(self, helper: Helper, counter: Counter) -> int:
        """Reads the state of the helper of the other package."""
        return helper.one + helper.two + helper.three


class ReaderThree:
    """The third of the three readers."""

    def read(self, helper: Helper, counter: Counter) -> int:
        """Reads the state of the helper of the other package."""
        return helper.one + helper.two + helper.three


class Caller:
    """The caller that fills the parameters of the readers."""

    def call(self) -> int:
        """Calls the three readers with a helper and with a counter."""
        helper = Helper()
        counter = Counter()
        one = ReaderOne()
        two = ReaderTwo()
        three = ReaderThree()
        return (one.read(helper, counter)
                + two.read(helper, counter)
                + three.read(helper, counter))
