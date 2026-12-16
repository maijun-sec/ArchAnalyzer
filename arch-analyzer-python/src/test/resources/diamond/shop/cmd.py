from .left import Left
from .right import Right


class Cmd(Left, Right):
    def run(self):
        self.enter_context(3)
