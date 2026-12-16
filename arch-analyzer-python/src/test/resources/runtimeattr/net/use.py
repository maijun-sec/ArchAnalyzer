"""The use of a session of the net."""

from net.session import Session


def open_session(controller) -> Session:
    """Opens a session and gives it the controller it works with."""
    session = Session(controller)
    # The write gives the class of the session the attribute at run time.
    session.cache_controller = controller
    return session


def read_session(session: Session):
    """Reads the controller of the session."""
    # The read reaches the attribute that the write created.
    return session.cache_controller
