"""The classes that name a module in front of a class."""

from shims import bridge
from shims.base import Base


class Order(Base):
    """An order of the shop."""

    def keep(self):
        """Keeps a thing."""
        return 1


class Delivery(bridge.transport.HTTPConnection):
    """A delivery that sends itself."""

    def send(self):
        """Sends the delivery."""
        return self.host
