"""A window that shows an image."""

from narrowwrite.shop.dib import Dib
from narrowwrite.shop.image import Image


class ImageWindow:
    """A window that shows an image."""

    def __init__(self, image: Image | Dib) -> None:
        if not isinstance(image, Dib):
            image = Dib(image)
        self.image = image

    def repair(self) -> None:
        """Repaints the window."""
        self.image.draw(1, (0, 0, 1, 1))
