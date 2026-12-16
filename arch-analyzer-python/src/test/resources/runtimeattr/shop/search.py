"""The search of the candidates of the shop."""

from shop.finder import Finder


def version_of(finder: Finder) -> str:
    """Reads the version of the best candidate of the finder."""
    # The chain holds what the attribute behind the call holds, and not
    # what the call returns.
    best = finder.find_best_candidate("pip").best_candidate
    return best.version
