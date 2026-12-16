"""The stand-in of a module that is not there."""

try:
    import cython
except ImportError:
    class fake_cython:
        """A class that answers every attribute name."""

        def __getattr__(self, name):
            """Answers every name that is asked of it."""
            return "object"

    cython = fake_cython()


def annotate():
    """Names a type of the module that is not there."""
    index: cython.Py_ssize_t
    return index
