"""A module that keeps a descriptor as the value of a class attribute."""


class Pattern:
    """A descriptor that builds the pattern of the class it belongs to."""

    def __get__(self, instance, cls=None):
        """Builds the pattern of the class."""
        return build_pattern(cls)


def build_pattern(cls):
    """Builds the pattern of the class."""
    return "pattern of " + cls.__name__


_Pattern = Pattern()


class Template:
    """A template that holds a pattern."""

    delimiter = "$"

    pattern = _Pattern

    def substitute(self, text):
        """Substitutes the text into the pattern."""
        return self.pattern.replace(text)
