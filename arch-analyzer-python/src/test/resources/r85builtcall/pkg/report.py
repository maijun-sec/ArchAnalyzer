class Results:
    """What a run answers with."""

    def __init__(self, failed=0, attempted=0):
        self.failed = failed
        self.attempted = attempted


class Runner:
    """Runs a check and answers with its results."""

    def run(self, name):
        return Results()


class Builder:
    """Builds the results of a run."""

    def build(self):
        return Results
