from shop.errors import PlainError, ShopError


class Wrapper:
    "The error and the traceback of it."

    def __init__(self, error, traceback):
        self.error = error
        self.traceback = traceback


def describe(action):
    "Describes the error of the action."
    try:
        action()
    except PlainError as error:
        error = Wrapper(error, error.__traceback__)
        return error
    return None


def report(action):
    "Reports the traceback of the error of the action."
    try:
        action()
    except ShopError as error:
        return error.__traceback__
    return None
