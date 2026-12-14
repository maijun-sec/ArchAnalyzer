"""The runner of the application."""


class Runner:
    """Runs the things of the application."""

    def __init__(self):
        self.on_done = self.finish

    def run(self) -> None:
        """Runs the thing and waits for the callback."""
        self.on_done()

    def finish(self) -> None:
        """Finishes the run."""
