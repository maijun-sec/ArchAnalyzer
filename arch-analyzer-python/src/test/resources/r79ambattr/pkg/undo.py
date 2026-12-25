# -*- coding: utf-8 -*-
"""The class that the undo module declares."""
from pkg.delegator import Delegator


class UndoDelegator(Delegator):
    def undo_event(self, event):
        pass

    def get_saved(self):
        return self.saved

    def set_saved(self, flag):
        self.saved = flag
