"""The configuration of the application."""


class Config:
    """What the application is configured with."""

    def __init__(self, timeout: int = 30):
        self.timeout = timeout
