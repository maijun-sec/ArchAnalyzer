"""The tools of the shop."""


def label(value):
    """The label of a value."""
    # The name is the builtin of the language, and not the global of
    # another module.
    return repr(value)
