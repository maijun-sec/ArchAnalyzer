class _Pattern:
    "The pattern of a template."

    def __get__(self, instance, cls=None):
        if cls is None:
            return self
        return cls.compile()


class Template:
    "A template of a string."

    pattern = _Pattern()

    def compile(self):
        return "compiled"
