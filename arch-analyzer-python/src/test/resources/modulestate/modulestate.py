"""The names that a module binds outside of an assignment.

A module binds a name in more shapes than an assignment: a loop binds the
name it goes over, a "with" binds the name of the file it opens, an
"except" clause binds the name of the exception it caught and a walrus
binds the name it gives. Every one of them is a global of the module.
"""


# The name of a comprehension belongs to the comprehension and not to the
# module.
SQUARES = [square * square for square in [1, 2, 3]]

for item in ["a", "b"]:
    pass


def reads_the_name_of_the_loop():
    """Reads the name that the loop of the module bound."""
    return item


with open("a.txt") as handle:
    pass


def reads_the_name_of_the_with():
    """Reads the name that the "with" of the module bound."""
    return handle


try:
    number = int("a")
except ValueError as error:
    pass


def reads_the_name_of_the_clause():
    """Reads the name that the clause of the module bound."""
    return error


if (found := len("ab")) >= 0:
    pass


def reads_the_name_of_the_walrus():
    """Reads the name that the walrus of the module bound."""
    return found
