class Base:
    "The base of the headers of a message."

    def __init__(self, name):
        self.name = name
        self._parse_tree = None


class Mixin:
    "A mixin that the headers of a message are put together with."

    def init(self, *args, **kw):
        self._params = kw.pop('params')
        super().init(*args, **kw)


class Special(Mixin):
    "A header that is put together with the base at run time."

    def init(self, *args, **kw):
        super().init(*args, **kw)
        self.maintype = self._parse_tree.maintype
