from schizo.Helpers import HelperOne, HelperTwo, HelperThree, HelperFour, HelperFive, HelperSix, HelperSeven, HelperEight, HelperNine, HelperTen, HelperEleven
from schizo.Contracts import ContractOne, ContractTwo

"""The schizophrenic class.

It talks to eleven different types and owns no attribute of its own:
cbo = 12 and tcc = 0. It fulfils two contracts, and three client classes
use it. The criterion of the rule is
tcc < 0.2 and nif > 1 and client_classes > 2.
"""


class Schizophrenic(ContractOne, ContractTwo):
    """The schizophrenic class of the sample."""

    def toOne(self, helper: HelperOne) -> int:
        """Calls the helper number 1."""
        return helper.one()

    def toTwo(self, helper: HelperTwo) -> int:
        """Calls the helper number 2."""
        return helper.one()

    def toThree(self, helper: HelperThree) -> int:
        """Calls the helper number 3."""
        return helper.one()

    def toFour(self, helper: HelperFour) -> int:
        """Calls the helper number 4."""
        return helper.one()

    def toFive(self, helper: HelperFive) -> int:
        """Calls the helper number 5."""
        return helper.one()

    def toSix(self, helper: HelperSix) -> int:
        """Calls the helper number 6."""
        return helper.one()

    def toSeven(self, helper: HelperSeven) -> int:
        """Calls the helper number 7."""
        return helper.one()

    def toEight(self, helper: HelperEight) -> int:
        """Calls the helper number 8."""
        return helper.one()

    def toNine(self, helper: HelperNine) -> int:
        """Calls the helper number 9."""
        return helper.one()

    def toTen(self, helper: HelperTen) -> int:
        """Calls the helper number 10."""
        return helper.one()

    def toEleven(self, helper: HelperEleven) -> int:
        """Calls the helper number 11."""
        return helper.one()

    def contractOne(self, helper: HelperOne) -> int:
        """Calls the helper number 1, as the first contract promises."""
        return helper.one()

    def contractTwo(self, helper: HelperTwo) -> int:
        """Calls the helper number 2, as the second contract promises."""
        return helper.one()


class SchizoClient:
    """The client that keeps the schizophrenic class from being a speculative
    generality: it calls seven of the eleven members, so that four of them are
    left uncalled.
    """

    def use(self) -> int:
        """Calls seven of the members of the schizophrenic class."""
        schizophrenic = Schizophrenic()
        result = 0
        result = result + schizophrenic.toOne(HelperOne())
        result = result + schizophrenic.toTwo(HelperTwo())
        result = result + schizophrenic.toThree(HelperThree())
        result = result + schizophrenic.toFour(HelperFour())
        result = result + schizophrenic.toFive(HelperFive())
        result = result + schizophrenic.toSix(HelperSix())
        result = result + schizophrenic.toSeven(HelperSeven())
        return result
