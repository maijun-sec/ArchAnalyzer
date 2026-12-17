"""The module that chooses a tool."""

from .one.tool import Tool
from .two.tool import Tool


def run(value: Tool) -> Tool:
    """Runs with the tool that the module binds last."""
    return Tool(value)
