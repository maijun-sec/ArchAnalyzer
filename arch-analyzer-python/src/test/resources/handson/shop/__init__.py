"""A package that hands the members of its context on to itself."""

from . import context

__all__ = [name for name in dir(context.default_context)
           if not name.startswith("_")]
globals().update((name, getattr(context.default_context, name))
                  for name in __all__)
