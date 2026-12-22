from abc import ABC, abstractmethod

"""The fourth of the five packages the schizophrenic module uses.

The package holds one type and it is abstract, so its abstraction is one;
it depends on no package and one package depends on it, so its
instability is zero and the sum of the two is one: the criterion of the
stable abstraction principle does not hold.

"""


class CalleeFour(ABC):
    """The type the module talks to."""

    @abstractmethod
    def figure(self) -> int:
        """The member the module calls."""
        raise NotImplementedError
