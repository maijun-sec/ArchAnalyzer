"""The classes that read through another class."""

from .factory import BaseCase, PoolMixin, create_cases


class Holder:
    """A class that declares another class inside itself."""

    class Inner(BaseCase):
        """The class that another class declares inside itself."""

        def total(self):
            return 3


class Order(Holder.Inner):
    """A class that takes the class that another class declares as its base."""

    def size(self):
        return 2


class Subject:
    """The class that is put together with another class at run time."""

    def run(self):
        return self.executor_type(2) + self.worker_count


create_cases(globals(), Subject)