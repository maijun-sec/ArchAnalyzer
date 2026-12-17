import _io


class IOBase:
    """The root of the hierarchy of the streams."""


class RawIOBase(_io._RawIOBase, IOBase):
    """A stream that works on the raw bytes."""
