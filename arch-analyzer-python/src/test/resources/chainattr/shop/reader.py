"""The reader of the output of the shop."""

from shop.theme import get_theme


def show(text: str) -> str:
    """Writes the text in the colour of the theme."""
    # The chain holds what the attribute behind the call holds, and not
    # what the call returns.
    colours = get_theme().palette
    return colours.reset + text


def show_inline(text: str) -> str:
    """Writes the text in the colour of the theme."""
    # The chain of the read holds the attribute behind the call as well.
    return get_theme().palette.reset + text
