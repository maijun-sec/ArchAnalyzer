from abc import ABC, abstractmethod

"""The abstract half of the schizophrenic module.

The module holds two types and one of them is abstract, so its abstraction is
one half; with an instability of one half the sum of the two is one and the
criterion of the stable abstraction principle does not hold.

The five callers use the contract, so it is not an abstraction nobody reaches.

"""


class CenterContract(ABC):
    """The contract of the module."""

    @abstractmethod
    def contract(self) -> int:
        """The member that every implementation of the contract has to offer."""
        raise NotImplementedError
