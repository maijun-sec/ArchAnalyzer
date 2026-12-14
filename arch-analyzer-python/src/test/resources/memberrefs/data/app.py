"""The runner of the application."""


class Loop:
    """The loop that runs the things of the application."""

    def call_soon(self, callback) -> None:
        """Runs the callback later."""
        callback()


class Runner:
    """Hands its own method to the loop."""

    def __init__(self, loop: Loop):
        self.loop = loop

    def run(self) -> None:
        """Hands the method on to the loop."""
        self.loop.call_soon(self.finish)

    def finish(self) -> None:
        """Finishes the run."""
