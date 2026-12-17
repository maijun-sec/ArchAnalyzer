"""A module that binds the names "Flags" and "Assist" to values of its own."""

import re


class Helper:
    """The helper of the orders."""

    def assist(self, task):
        """Helps with the task."""
        return task


# The name stands for the pattern of the standard library, and the class
# "Flags" of the module "tokens" is a different class.
Flags = re.compile(r"[a-z]+")

# The name stands for the object of the module, and not for the class
# "Assist" of the module "tokens".
Assist = Helper()


def find(text):
    """Reads the flags of the text."""
    return Flags.match(text).group(0)


def run(task):
    """Runs the task with the help of the assistant."""
    return Assist.assist(task)
