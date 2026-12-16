"""The reader of the socket."""

from .. import legacy, util


class Reader:
    """A reader of a socket."""

    def read(self, sock) -> bool:
        """Reads the socket."""
        return util.wait_for_read(sock, None)

    def path(self) -> str:
        """Says where the program is."""
        return legacy.getcwd()
