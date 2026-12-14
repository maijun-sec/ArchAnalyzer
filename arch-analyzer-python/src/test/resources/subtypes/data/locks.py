"""The lock of the application."""

from .mixins import ContextManager


class Lock(ContextManager):
    """Something that may be taken."""

    def acquire(self) -> None:
        """Takes the lock."""
        self.held = True

    def release(self) -> None:
        """Gives the lock back."""
        self.held = False
