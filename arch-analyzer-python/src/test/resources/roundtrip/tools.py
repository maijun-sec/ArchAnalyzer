"""The tools of the project."""

from core.widgets import Widget

VERSION = "1.0"
_LIMIT = 10


def build_widget(name: str) -> Widget:
    """Builds a widget of a given name."""
    return Widget(name, 1)


def count_widgets(widgets: list) -> int:
    """Counts the widgets of a list."""
    return len(widgets)
