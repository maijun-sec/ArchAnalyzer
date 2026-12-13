"""The service of the alpha.

The service imports the gateway of the beta. The name of the import is only
mentioned in this text, so the two modules state no relation to each other:
the import itself is the dependency of the alpha on the beta.
"""

import beta.gateway


def service_name() -> str:
    """The name of the service."""
    return "service"
