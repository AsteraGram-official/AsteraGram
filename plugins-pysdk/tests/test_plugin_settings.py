from __future__ import annotations

import json
import pathlib
import subprocess
import sys
import tempfile
import unittest
import zipfile

import stubs
stubs.install("_sdk_version", "android_utils")
import plugin_settings


class PluginSettingsTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = pathlib.Path(self.directory.name) / "settings.json"
        plugin_settings._settings_file_path = str(self.path)
        plugin_settings._settings_cache = {}

    def test_nullable_settings_roundtrip(self):
        values = {"none": None, "flag": False, "n": 7, "text": "x", "list": [1, None]}
        plugin_settings.set_all_settings("probe", values)
        plugin_settings._settings_cache = {}
        plugin_settings._load_settings_from_file()
        self.assertEqual(plugin_settings.get_all_settings("probe"), values)
        self.assertIsNone(plugin_settings.get_setting("probe", "none", "default"))

    def test_selective_clear(self):
        plugin_settings.set_setting("a", "key", None)
        plugin_settings.set_setting("b", "key", True)
        plugin_settings.clear_settings("a")
        self.assertEqual(plugin_settings.get_all_settings("a"), {})
        self.assertEqual(plugin_settings.get_all_settings("b"), {"key": True})

    def test_malformed_plugin_entry_isolated(self):
        self.path.write_text(json.dumps({"broken": None, "valid": {"setting": 2}}))
        plugin_settings._load_settings_from_file()
        self.assertEqual(plugin_settings.get_all_settings("broken"), {})
        self.assertEqual(plugin_settings.get_all_settings("valid"), {"setting": 2})

    def test_sdk_bundle_marker(self):
        root = pathlib.Path(__file__).resolve().parents[1]
        subprocess.run([sys.executable, str(root / "tools/build_sdk.py"),
                        "--out", self.directory.name, "--channel", "stable",
                        "--abi", "arm64-v8a", "--python",
                        f"{sys.version_info.major}.{sys.version_info.minor}"], check=True)
        with zipfile.ZipFile(pathlib.Path(self.directory.name) / "plugins_pysdk/sdk-arm64-v8a.zip") as archive:
            self.assertEqual(archive.read("asteragram-sdk-host.txt"), b"com.asteragram.messenger:1")
            self.assertEqual(archive.read("v.txt"), b"1.4.6.6|0")
            self.assertIn("plugin_settings.pyc", archive.namelist())


if __name__ == "__main__":
    unittest.main()
