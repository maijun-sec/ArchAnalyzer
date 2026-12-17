import stream


class Socket:
    """A socket of the shop."""

    def __init__(self, sock):
        self.sock = sock
        stream.RawIOBase.__init__(self)

    def close(self):
        stream.RawIOBase.close(self)
