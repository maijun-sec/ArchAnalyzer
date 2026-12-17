"""A module that binds a name to several classes."""

class First:
    """The first class."""

    def show(self):
        return "first"


class Second:
    """The second class."""

    def show(self):
        return "second"


Choice = First
Choice = Second
