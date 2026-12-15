"""The config package of the reach program."""


budget = 10


class Settings:
    """The settings of the program: the other package reads its state."""

    def __init__(self):
        self.rate = 0
