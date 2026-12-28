#!/usr/bin/env python3
import os
import stat
import unittest
from types import SimpleNamespace
from render_access import check


def device(minor=128, uid=0, gid=0, mode=0o600, kind=stat.S_IFCHR):
    return SimpleNamespace(st_rdev=os.makedev(226,minor),st_uid=uid,st_gid=gid,st_mode=kind|mode)


class RenderAccess(unittest.TestCase):
    def test_fresh_and_idempotent(self):
        self.assertEqual(check(device(),103),(0,0,0o600))
        self.assertEqual(check(device(gid=103,mode=0o660),103),(0,103,0o660))

    def test_primary_nodes_refused(self):
        for n in (0,1,127,129):
            with self.assertRaises(ValueError):check(device(minor=n),103)

    def test_non_character_refused(self):
        for kind in (stat.S_IFREG,stat.S_IFLNK,stat.S_IFBLK):
            with self.assertRaises(ValueError):check(device(kind=kind),103)

    def test_unexpected_permissions_refused(self):
        for s in (device(uid=102),device(gid=28,mode=0o660),device(mode=0o666),device(gid=103,mode=0o644)):
            with self.assertRaises(ValueError):check(s,103)


if __name__=='__main__':unittest.main()
