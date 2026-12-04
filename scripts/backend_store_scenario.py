#!/usr/bin/env python3
from __future__ import annotations

import hashlib
import tempfile
from pathlib import Path

from agentshelf.apk import validate_apk
from agentshelf.store import Store

ROOT = Path(__file__).resolve().parents[1]
FIXTURES = ROOT / "backend" / "data" / "fixtures"


def expect_error(label: str, expected: str, action) -> None:
    try:
        action()
    except Exception as error:
        assert expected in str(error), f"{label}: expected {expected!r}, got {error!r}"
        print(f"PASS {label}")
        return
    raise AssertionError(f"{label}: expected an error")


def main() -> None:
    with tempfile.TemporaryDirectory(prefix="agentshelf-store-") as temp:
        store = Store(Path(temp) / "shelf.sqlite3", Path(temp) / "artifacts")
        store.seed_dev()
        owner = store.owner_for_token("owner-dev-token")
        other_owner = store.owner_for_token("builder-owner-dev-token")
        publisher = store.publisher_for_token("publisher-dev-token")
        assert owner and other_owner and publisher

        v1 = (FIXTURES / "shelf-notes-v1.apk").read_bytes()
        v2 = (FIXTURES / "shelf-notes-v2.apk").read_bytes()
        wrong_signer = (FIXTURES / "shelf-notes-v2-wrong-signer.apk").read_bytes()
        first_meta = validate_apk(v1)
        second_meta = validate_apk(v2)
        wrong_meta = validate_apk(wrong_signer)
        assert first_meta["package_name"] == second_meta["package_name"] == "com.agentshelf.fixture"
        assert first_meta["signer_sha256"] == second_meta["signer_sha256"]
        assert wrong_meta["signer_sha256"] != first_meta["signer_sha256"]
        assert hashlib.sha256(v1).hexdigest() != "0" * 64
        print("PASS real APK metadata, signer and hash evidence")

        first_request = store.create_request(
            owner["id"], "A notes fixture that preserves data", "Productivity", "com.agentshelf.fixture"
        )
        store.claim(first_request["id"], publisher)
        submission, replayed = store.save_submission(
            first_request["id"], publisher, first_meta, v1, "First signed fixture", "fixture-v1"
        )
        assert not replayed
        duplicate, replayed = store.save_submission(
            first_request["id"], publisher, first_meta, v1, "First signed fixture", "fixture-v1"
        )
        assert replayed and duplicate["id"] == submission["id"]
        print("PASS idempotent signed artifact submission")
        expect_error("duplicate artifact rejection", "Duplicate", lambda: store.save_submission(
            first_request["id"], publisher, first_meta, v1, "First signed fixture", None
        ))
        expect_error("cross-owner review isolation", "", lambda: store.review(
            submission["id"], other_owner["id"], "approve", "wrong owner"
        ))
        store.review(submission["id"], owner["id"], "approve", "Verified")
        catalog = store.catalog(owner["id"])
        assert catalog[0]["version_code"] == 1
        release = store.release_for_download(catalog[0]["id"], owner["id"])
        assert Path(release["apk_path"]).read_bytes() == v1
        expect_error("cross-owner download isolation", "", lambda: store.release_for_download(
            catalog[0]["id"], other_owner["id"]
        ))
        print("PASS owner-scoped release and artifact download")

        second_request = store.create_request(
            owner["id"], "A data-preserving update", "Productivity", "com.agentshelf.fixture"
        )
        store.claim(second_request["id"], publisher)
        expect_error("wrong signer rejection", "Unexpected signer", lambda: store.save_submission(
            second_request["id"], publisher, wrong_meta, wrong_signer, "Wrong signer", None
        ))
        second, _ = store.save_submission(
            second_request["id"], publisher, second_meta, v2, "Second signed fixture", "fixture-v2"
        )
        store.review(second["id"], owner["id"], "approve", "Update verified")
        assert store.catalog(owner["id"])[0]["version_code"] == 2
        print("PASS monotonic signed v2 release")


if __name__ == "__main__":
    main()
