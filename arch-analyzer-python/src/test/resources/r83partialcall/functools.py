"""The partial of the standard library, in the sample of the test.

The sample holds the class of the library, so that the name of the
partial names a class of the project - and the call of the partial is
the call of the function that it wraps all the same.
"""


class partial:

    def __init__(self, func, *args, **keywords):
        self.func = func
        self.args = args
        self.keywords = keywords

    def __call__(self, *args, **keywords):
        merged = dict(self.keywords)
        merged.update(keywords)
        return self.func(*self.args, *args, **merged)