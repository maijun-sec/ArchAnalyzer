"""The filter of the images of the shop."""


def resampling_of() -> str:
    """Reads the resampling that the image of the shop holds."""
    # The import is inside the body: it binds the name "Image" there, and
    # the name stands for the module of the package that carries it - and
    # not for the class that carries the same name.
    from shop import Image
    return Image.Resampling.name
