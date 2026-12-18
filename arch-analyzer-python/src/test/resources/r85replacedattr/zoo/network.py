"""The networks of the zoo."""


class BaseConstants:
    """The constants every network knows."""

    private_networks = []


class IPv4Constants:
    """The constants of the networks of the fourth version."""

    private_networks = []
    private_networks_exceptions = []


class BaseNetwork:
    """A network of the zoo."""

    def is_private(self) -> bool:
        """Whether the network is a private one."""
        return len(self._constants.private_networks_exceptions) > 0


BaseNetwork._constants = BaseConstants


class IPv4Network(BaseNetwork):
    """A network of the fourth version."""


IPv4Network._constants = IPv4Constants
