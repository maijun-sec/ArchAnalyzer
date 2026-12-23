class c:
    """A class of the project whose name is the name of a local variable.

    The name of a class is the name of a class of the project, and a local
    variable of the same name is a different thing: the frontend has to
    know which of the two a name stands for.
    """

    def __init__(self):
        self.amount = 1

    def value(self):
        return self.amount
