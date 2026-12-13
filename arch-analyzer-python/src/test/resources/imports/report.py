"""A module that imports a name it never uses.

The module declares two classes, and the imports of a module belong to the
first one it declares.
"""

import json
import os


class Report:
    """A report of the day."""

    def render(self, data: dict) -> str:
        """Renders the data of the day as text."""
        return json.dumps(data)


class Summary:
    """The summary of the day."""
