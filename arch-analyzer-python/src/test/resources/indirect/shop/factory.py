"""The classes that the source reaches through another class."""


class BaseCase:
    """The base of the classes of the tests."""

    def setUp(self):
        self.ready = True


class PoolMixin:
    """The mixin that holds the attribute of the class of the tests."""

    executor_type = int
    worker_count = 4


def create_cases(namespace, subject, bases=(BaseCase,), mixins=(PoolMixin,)):
    """Builds the classes of the tests at run time."""
    for mixin in mixins:
        name = "Pool" + subject.__name__
        made = type(name, (subject,) + (mixin,) + bases,
                    {"__module__": __name__})
        namespace[name] = made