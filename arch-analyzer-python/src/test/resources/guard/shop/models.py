class Order:
    def __init__(self, total: int) -> None:
        self.total = total

    def amount(self) -> int:
        return self.total


class Invoice:
    def __init__(self, number: str) -> None:
        self.number = number

    def label(self) -> str:
        return self.number
