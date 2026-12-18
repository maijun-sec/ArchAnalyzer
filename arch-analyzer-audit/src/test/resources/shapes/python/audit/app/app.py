"""The application of the shapes program."""

from audit.core.core import Contract, Counter


class App:
    """The type that uses the other module."""

    def use(self, counter: Counter, contract: Contract) -> int:
        return counter.bump() + contract.contract()