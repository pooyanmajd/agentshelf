from __future__ import annotations

import hashlib
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from typing import Any

MAX_APK_BYTES = 30 * 1024 * 1024


class ApkValidationError(ValueError):
    pass


def _android_sdk() -> Path:
    configured = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if configured:
        return Path(configured)
    local = Path(__file__).resolve().parents[2] / "local.properties"
    if local.exists():
        for line in local.read_text().splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.split("=", 1)[1])
    raise ApkValidationError("Android SDK was not found")


def _tool(name: str) -> str:
    sdk = _android_sdk()
    versions = sorted(
        (path for path in (sdk / "build-tools").glob("*") if path.is_dir()),
        key=lambda path: tuple(int(part) for part in re.findall(r"\d+", path.name)),
        reverse=True,
    )
    for version in versions:
        candidate = version / name
        if candidate.exists():
            return str(candidate)
    found = shutil.which(name)
    if found:
        return found
    raise ApkValidationError(f"{name} was not found in the Android SDK")


def validate_apk(apk_bytes: bytes) -> dict[str, Any]:
    if not apk_bytes:
        raise ApkValidationError("APK is empty")
    if len(apk_bytes) > MAX_APK_BYTES:
        raise ApkValidationError("APK exceeds the 30 MB limit")
    with tempfile.TemporaryDirectory(prefix="agentshelf-apk-") as directory:
        apk = Path(directory) / "submission.apk"
        apk.write_bytes(apk_bytes)
        badging = subprocess.run(
            [_tool("aapt"), "dump", "badging", str(apk)],
            capture_output=True, text=True, timeout=30, check=False,
        )
        if badging.returncode != 0:
            raise ApkValidationError("APK package metadata could not be read")
        package_match = re.search(
            r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']*)'",
            badging.stdout, re.MULTILINE,
        )
        label_match = re.search(r"^application-label:'([^']*)'", badging.stdout, re.MULTILINE)
        if not package_match or not label_match:
            raise ApkValidationError("APK manifest is missing package or label metadata")
        package_name, version_code_text, version_name = package_match.groups()
        if not re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+", package_name):
            raise ApkValidationError("APK package name is invalid")
        try:
            version_code = int(version_code_text)
        except ValueError as error:
            raise ApkValidationError("APK versionCode is invalid") from error
        if version_code < 1:
            raise ApkValidationError("APK versionCode must be positive")
        permissions = sorted(set(re.findall(r"^uses-permission: name='([^']+)'", badging.stdout, re.MULTILINE)))

        signature = subprocess.run(
            [_tool("apksigner"), "verify", "--verbose", "--print-certs", str(apk)],
            capture_output=True, text=True, timeout=30, check=False,
        )
        if signature.returncode != 0:
            detail = (signature.stderr or signature.stdout).strip().splitlines()
            raise ApkValidationError("APK signature is invalid" + (f": {detail[-1]}" if detail else ""))
        signer_match = re.search(
            r"^Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]+)$",
            signature.stdout, re.MULTILINE,
        )
        if not signer_match:
            raise ApkValidationError("APK signer certificate could not be determined")
        return {
            "package_name": package_name,
            "version_code": version_code,
            "version_name": version_name,
            "app_label": label_match.group(1),
            "permissions": permissions,
            "signer_sha256": signer_match.group(1).lower(),
            "sha256": hashlib.sha256(apk_bytes).hexdigest(),
            "size_bytes": len(apk_bytes),
        }
