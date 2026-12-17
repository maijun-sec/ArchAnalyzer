import functools


def save_args(method):
    "Saves the arguments of the method on the object."

    @functools.wraps(method)
    def wrapper(self, *args, **kwargs):
        setattr(self, '_saved_' + method.__name__, args)
        return method(self, *args, **kwargs)

    return wrapper
