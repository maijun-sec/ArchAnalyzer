"""The models of the shop."""


class Version:
    """The version of a candidate."""

    def __init__(self, text: str) -> None:
        self.text = text


class Candidate:
    """A candidate of the shop."""

    def __init__(self, version: Version) -> None:
        self.version = version


class Result:
    """The result of a search of the shop."""

    def __init__(self, best_candidate: Candidate) -> None:
        self.best_candidate = best_candidate
