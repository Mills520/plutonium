# SPDX-License-Identifier: LGPL-3.0-only
"""Transport checks protect the cloud harness against truncated/malformed replies."""

import io
import hashlib
from pathlib import Path
import struct
import tempfile
import unittest
from unittest.mock import patch

from server_suite import Rcon, create_output, download, read_exact, read_varint, varint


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

    def test_incorrect_cached_download_is_replaced_with_verified_content(self):
        expected = b"correct pinned version"
        digest = hashlib.sha256(expected).hexdigest()
        with tempfile.TemporaryDirectory() as temporary:
            destination = Path(temporary) / "launcher.jar"
            destination.write_bytes(b"different loader version")
            with patch("urllib.request.urlopen", return_value=io.BytesIO(expected)):
                download("https://example.invalid/launcher", destination, digest)
            self.assertEqual(expected, destination.read_bytes())

    def test_verified_cached_download_needs_no_network_request(self):
        expected = b"correct pinned version"
        with tempfile.TemporaryDirectory() as temporary:
            destination = Path(temporary) / "launcher.jar"
            destination.write_bytes(expected)
            with patch("urllib.request.urlopen") as request:
                download("https://example.invalid/launcher", destination, hashlib.sha256(expected).hexdigest())
            request.assert_not_called()

    def test_bad_download_is_not_installed_over_an_existing_file(self):
        with tempfile.TemporaryDirectory() as temporary:
            destination = Path(temporary) / "launcher.jar"
            destination.write_bytes(b"old cache")
            with patch("urllib.request.urlopen", return_value=io.BytesIO(b"corrupt download")):
                with self.assertRaises(RuntimeError):
                    download("https://example.invalid/launcher", destination, hashlib.sha256(b"correct").hexdigest())
            self.assertEqual(b"old cache", destination.read_bytes())
            self.assertFalse(destination.with_suffix(".jar.part").exists())

    def test_existing_output_is_rejected_without_removing_old_evidence(self):
        with tempfile.TemporaryDirectory() as temporary:
            directory = Path(temporary)
            evidence = directory / "previous-results.json"
            evidence.write_text("previous evidence")
            with self.assertRaises(ValueError):
                create_output(directory)
            self.assertEqual("previous evidence", evidence.read_text())


if __name__ == "__main__":
    unittest.main()
