from shop.functools import save_args


class Initialized:
    "A state that remembers how it was built."

    @save_args
    def __init__(self, *args, **kwargs):
        pass

    def getstate(self):
        return self._saved___init__
