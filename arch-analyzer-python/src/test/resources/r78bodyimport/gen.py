# -*- coding: utf-8 -*-
"""The generic class that the body of a member takes as its base."""


class Gen:
    def __class_getitem__(cls, item):
        return cls


class Item:
    pass
