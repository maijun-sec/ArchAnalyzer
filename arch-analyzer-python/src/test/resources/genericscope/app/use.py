"""The code that reads the members of a generic class of the project."""

from models.state import CT, KT, RT, ResolutionImpossible, State


def mapping(state: State[RT, CT, KT]) -> dict:
    """Reads a field of the generic class."""
    return state.mapping


def criteria(state: State[RT, CT, KT]) -> dict:
    """Reads another field of the generic class."""
    return state.criteria


def causes(error: ResolutionImpossible[RT, CT]) -> list:
    """Reads the field of the class that holds the causes."""
    return error.causes
