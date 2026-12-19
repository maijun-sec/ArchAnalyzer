from abc import abstractmethod

from schizo.Helpers import HelperOne, HelperTwo


class ContractOne:
    """The first of the two contracts the schizophrenic class fulfils: it
    promises to forward the work to a helper."""

    @abstractmethod
    def contractOne(self, helper: HelperOne) -> int:
        """The promise of the first contract."""
        raise NotImplementedError


class ContractTwo:
    """The second contract the schizophrenic class fulfils."""

    @abstractmethod
    def contractTwo(self, helper: HelperTwo) -> int:
        """The promise of the second contract."""
        raise NotImplementedError
