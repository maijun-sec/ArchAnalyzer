"""The code that imports a module under another name."""
import parser_mod as parser
import pkg.mod
from pkg.mod import Thing


def use(value):
    """The call that reaches the function of the module."""
    return parser.quote_string(value)


def build():
    """The call that builds the class of the module."""
    return parser.TokenList()


def use_module(value):
    """The call that reaches the function of a module of a package."""
    return pkg.mod.helper(value)


def use_attribute():
    """The call that reaches a member of an attribute of a class."""
    return Thing.LIMIT.format()
