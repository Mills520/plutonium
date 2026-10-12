# SPDX-License-Identifier: LGPL-3.0-only
"""Transport checks protect the cloud harness against truncated/malformed replies."""

import io
import struct
import unittest

from server_suite import Rcon, read_exact, read_varint, varint


class FragmentedSocket:
    def __init__(self, data):
        self.data = io.BytesIO(data)

    def recv(self, size):
        return self.data.read(min(size, 1))


class ServerToolsTest(unittest.TestCase):
    def test_fragmented_rcon_packet_is_reassembled(self):
        payload = struct.pack("<ii", 9, 0) + b"ready\x00\x00"
        client = Rcon.__new__(Rcon)
        client.connection = FragmentedSocket(struct.pack("<i", len(payload)) + payload)
        self.assertEqual((9, 0, "ready"), client.receive())

    def test_truncated_packet_fails_instead_of_hanging(self):
        with self.assertRaises(ConnectionError):
            read_exact(FragmentedSocket(b"abc"), 4)

    def test_rcon_size_is_bounded(self):
        for length in (-1, 9, 1024 * 1024 + 1):
            with self.subTest(length=length):
                client = Rcon.__new__(Rcon)
                client.connection = FragmentedSocket(struct.pack("<i", length))
                with self.assertRaises(RuntimeError):
                    client.receive()

    def test_varints_round_trip_across_packet_boundaries(self):
        for value in (0, 1, 127, 128, 255, 2147483647, -1):
            with self.subTest(value=value):
                self.assertEqual(value & 0xffffffff, read_varint(FragmentedSocket(varint(value))))

    def test_overlong_varint_fails(self):
        with self.assertRaises(RuntimeError):
            read_varint(FragmentedSocket(b"\x80" * 6))

    def test_mismatched_request_id_is_rejected(self):
        client = Rcon.__new__(Rcon)
        client.request_id = 1
        client.send = lambda *_: None
        client.receive = lambda: (99, 0, "stale response")
        with self.assertRaises(RuntimeError):
            client.command("list")

    def test_oversized_request_is_rejected_before_sending(self):
        client = Rcon.__new__(Rcon)
        client.request_id = 1
        with self.assertRaises(ValueError):
            client.send(2, "x" * 1400)


if __name__ == "__main__":
    unittest.main()
