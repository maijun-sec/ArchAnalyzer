"""The constructs that shape the flow of a body.

The sample holds a "with" that opens a block of its own, an "await" that
is a decision point, a lambda whose body is a callable of its own and a
class attribute that an augmented assignment adds to.
"""


async def answer():
    """Answers with a text."""
    return "text"


class Reader:
    """Reads the lines of a file."""

    # The attribute is added to by an augmented assignment, and the class
    # holds it all the same.
    read_count += 1

    def read(self, path):
        """Reads the first line of a file.

        The "with" opens a block of its own: the body of it runs under
        the guard of the context manager, and it is a level of nesting.
        """
        if path:
            with open(path) as handle:
                self.last = handle
        return None

    async def fetch(self):
        """Waits for the answer.

        The "await" is a decision point: the flow of the body waits
        there, and the way out of it depends on what it waits for.
        """
        data = await answer()
        if data:
            return data
        return None

    def pick(self, items):
        """Picks an item of a list.

        The lambda is a callable of its own: the ternary of its body is
        not a decision point of this member.
        """
        chooser = lambda item: item if item else None
        if items:
            return chooser
        return None


# The module adds to an attribute of the class of its own, and the class
# holds the attribute all the same.
Reader.read_count += 1
