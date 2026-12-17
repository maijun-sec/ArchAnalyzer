class ShopError(Exception):
    "An error of the shop."

    def __init__(self, code):
        self.code = code


class PlainError(Exception):
    "An error of the shop that stands on its own."
