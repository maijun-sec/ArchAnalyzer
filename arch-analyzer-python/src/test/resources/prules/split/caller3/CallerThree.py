from center.Center import Center
from center.CenterContract import CenterContract

"""The third of the five packages that use the schizophrenic module.

The package depends on one package and no package depends on it, so its
instability is one: the criterion of the stable abstraction principle does not
hold.

The member calls two members of the module, so it is no pure delegation
and the criterion of the middle man does not hold.

"""


class CallerThree:
    """The type of the caller."""

    def consume(self, center: Center, contract: CenterContract) -> int:
        """The member that uses the module."""
        return contract.contract() + center.count()
