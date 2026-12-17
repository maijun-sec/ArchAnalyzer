"""The code that reaches a module outside the project."""
import sys as _sys


def check():
    """The call that reaches the member of a module outside the project.

    The module "sys" is not one of the project, and the member "platform"
    of it is not a member of the module "platform" of the project.
    """
    return _sys.platform.startswith("aix")
