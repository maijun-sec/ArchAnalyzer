# -*- coding: utf-8 -*-
"""The class that the undo module builds on."""


class Delegator:
    pointer = 0
    can_merge = False
    saved = -1
    undolist = []

    def resetcache(self):
        pass
