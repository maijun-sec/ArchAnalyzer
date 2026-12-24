"""The generators that read the metadata the language writes on them."""


class Task:
    """The task: the object whose metadata a helper reads."""


def read(given):
    """Reads the metadata the interpreter writes on the object."""
    return (given.gi_code, given.gi_frame, given.gi_running)


def use():
    """Hands a task to the helper."""
    task = Task()
    return read(task)
