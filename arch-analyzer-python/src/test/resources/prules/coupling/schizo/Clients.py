from schizo.Helpers import HelperEight, HelperNine, HelperTen, HelperEleven
from schizo.Schizophrenic import Schizophrenic


class SchizoClientTwo:
    """The second client of the schizophrenic class: it calls the three
    members that the first client leaves alone."""

    def use(self) -> int:
        """Calls three of the members of the schizophrenic class."""
        schizophrenic = Schizophrenic()
        result = 0
        result = result + schizophrenic.toEight(HelperEight())
        result = result + schizophrenic.toNine(HelperNine())
        result = result + schizophrenic.toTen(HelperTen())
        return result


class SchizoClientThree:
    """The third client of the schizophrenic class: it calls the last
    member that the first two clients leave alone."""

    def use(self) -> int:
        """Calls the last member of the schizophrenic class."""
        schizophrenic = Schizophrenic()
        result = 0
        result = result + schizophrenic.toEleven(HelperEleven())
        return result
