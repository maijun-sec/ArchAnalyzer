"""The options of the shop."""


class Option:
    """An option of the shop."""

    # The names of the attributes that the option gives to its instances.
    ATTRS = ['action', 'const', 'callback']

    def __init__(self, attrs):
        # The loop writes the attributes by their names, and the source
        # writes the names down in the literal of the class.
        for attr in self.ATTRS:
            if attr in attrs:
                setattr(self, attr, attrs[attr])

    def check(self):
        """Reads the attributes that the loop wrote."""
        if self.const is not None:
            return self.callback
        return None
