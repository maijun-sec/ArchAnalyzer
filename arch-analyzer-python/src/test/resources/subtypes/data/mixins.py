"""The mixin of the things that are taken."""


class ContextManager:
    """Leaves the members to the classes that derive from it.

    A mixin names what the class that uses it has to provide, and it calls
    it on "self", which is the class that uses the mixin and not the mixin
    itself.
    """

    def take(self) -> None:
        """Takes the thing and gives it back."""
        self.acquire()
        self.release()
