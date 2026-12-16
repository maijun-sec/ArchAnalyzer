"""The finder of the candidates of the shop."""

from shop.models import Candidate, Result, Version


class Finder:
    """Finds the candidates of the shop."""

    def find_best_candidate(self, name: str) -> Result:
        """Finds the best candidate of the name."""
        return Result(Candidate(Version(name)))
