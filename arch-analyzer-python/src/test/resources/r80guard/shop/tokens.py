class Token:
    "A token of a document."

    def __init__(self, name):
        self.name = name
        self.children = {}


class Group(Token):
    "A group of tokens."

    def __init__(self, name):
        super().__init__(name)
        self.super = []


def layout(objects):
    "The layout of the tokens, as the module of the standard library does it."
    objs = list(objects)
    while objs:
        obj = objs.pop()
        if not hasattr(obj, 'indent'):
            obj.indent = 0
        if isinstance(obj, Token):
            for ob in obj.children.values():
                ob.indent = obj.indent + 2
        if isinstance(obj, Group):
            print(obj.indent, obj.name, obj.super)
