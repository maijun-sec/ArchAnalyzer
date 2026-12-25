from .message import Message


class Parser:

    def __init__(self, _class=Message):
        self._class = _class

    def parse(self, fp):
        return self._class(fp)
