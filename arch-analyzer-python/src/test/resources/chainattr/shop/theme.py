"""The theme of the output of the shop."""

from shop.palette import Palette


class Theme:
    """The suite of the colours of the output."""

    palette: Palette = Palette()


def get_theme() -> Theme:
    """Gives the theme of the output."""
    return Theme()
