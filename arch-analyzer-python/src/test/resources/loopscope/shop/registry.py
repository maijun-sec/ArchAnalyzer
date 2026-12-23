def helper(items):
    """The amount of every item of the list, counted."""
    total = 0
    for c in items:
        total += c.amount
        if c.value() > 0:
            total += 1
    return total


def missing(items):
    """A member that no class of the project holds."""
    for c in items:
        c.missing()
    return 0


def names(items):
    """The names of the items, written as a comprehension."""
    return [c.name for c in items]


def labels(items):
    """The labels of the items, taken by a lambda."""
    return sorted(items, key=lambda c: c.label)


def class_value():
    """The name is not a local variable here: it is the class of the project."""
    return c.value()
