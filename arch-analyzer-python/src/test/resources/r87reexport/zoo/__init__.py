"""The zoo of the sample."""

from . import ctx

__all__ = [x for x in dir(ctx._default_context) if not x.startswith('_')]
globals().update((name, getattr(ctx._default_context, name)) for name in __all__)
