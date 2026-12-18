"""The app of the project."""

from pkg import *
import native


class Worker:
    """A worker of the project."""

    def run(self):
        """Calls a function of a module the project does not hold."""
        native.sleep(1)
