"""A caller that calls the overridden method."""

from data.derived import Derived


class App:
    """A caller of a method that two classes carry."""

    def use(self, target: Derived) -> str:
        """Read the target, whose class overrides the method of its base."""
        return target.read("a.txt")
