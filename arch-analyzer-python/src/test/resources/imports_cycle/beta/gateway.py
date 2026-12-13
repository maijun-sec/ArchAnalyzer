"""The gateway of the beta.

The gateway imports the service of the alpha, so that the two packages
depend on each other.
"""

import alpha.service


def gateway_name() -> str:
    """The name of the gateway."""
    return "gateway"
