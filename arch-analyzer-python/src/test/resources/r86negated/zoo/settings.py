"""The settings of the zoo."""


class Settings:
    """The settings of the application."""

    def __init__(self, timeout: int) -> None:
        self.timeout = timeout


def prepare(settings: Settings, timeout: int) -> None:
    """Gives the settings the time of the blink."""
    # The guard says that the object does not have the attribute, and
    # the body gives it to the object.
    if not hasattr(settings, "blink_off_time"):
        settings.blink_off_time = timeout


def read_timeout(settings: Settings) -> int:
    """Reads the time of the blink that the guard gave to the settings."""
    return settings.blink_off_time
