"""A base class that stands for a class of the language."""

AliasError = ValueError


class Boom(AliasError):
    """An error of the shop."""

    def __init__(self, message):
        self.message = message
