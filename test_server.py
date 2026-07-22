import json
import tempfile
import threading
import unittest
import urllib.request
from pathlib import Path

import server


def valid_bundle() -> bytes:
    records = []
    for record_id in sorted(server.EXPECTED_IDS):
        payload = json.dumps({"id": record_id, "body": "synthetic"}, separators=(",", ":"))
        digest = server.sha256_hex(payload.encode("utf-8"))
        records.append({
            "record_id": record_id,
            "evidence_type": record_id.split("-")[0].lower(),
            "event_time_utc": "2026-08-03T01:00:00Z",
            "original_payload_json": payload,
            "working_payload_json": payload,
            "provider_sha256": digest,
            "calculated_sha256": digest,
        })
    document = {
        "schema": server.BUNDLE_SCHEMA,
        "case_id": server.CASE_ID,
        "bundle_id": "BND-0123456789ABCDEF",
        "run_id": "RUN-20260804T010000000Z",
        "device_label": "Sara_Pixel_API24",
        "source_package": server.SOURCE_PACKAGE,
        "source_provider": server.SOURCE_PROVIDER,
        "source_uri": server.SOURCE_URI,
        "scenario_collection_time_utc": "2026-08-04T01:00:00Z",
        "item_count": len(records),
        "records": records,
    }
    return (json.dumps(document, separators=(",", ":")) + "\n").encode("utf-8")


def headers_for(data: bytes) -> dict[str, str]:
    return {
        "X-MDSF-Case": server.CASE_ID,
        "X-Bundle-Id": "BND-0123456789ABCDEF",
        "X-Bundle-SHA256": server.sha256_hex(data),
    }


class ReceiverCoreTests(unittest.TestCase):
    def test_valid_bundle_is_accepted(self) -> None:
        data = valid_bundle()
        parsed = server.validate_bundle_bytes(data, headers_for(data))
        self.assertEqual(server.EXPECTED_IDS, {row["record_id"] for row in parsed["records"]})

    def test_changed_body_hash_is_rejected(self) -> None:
        data = valid_bundle()
        headers = headers_for(data)
        headers["X-Bundle-SHA256"] = "0" * 64
        with self.assertRaisesRegex(server.ValidationError, "hash"):
            server.validate_bundle_bytes(data, headers)

    def test_wrong_case_is_rejected(self) -> None:
        data = valid_bundle()
        headers = headers_for(data)
        headers["X-MDSF-Case"] = "OTHER-CASE"
        with self.assertRaisesRegex(server.ValidationError, "case"):
            server.validate_bundle_bytes(data, headers)

    def test_unexpected_record_is_rejected(self) -> None:
        document = json.loads(valid_bundle())
        document["records"][0]["record_id"] = "REAL-DEVICE-DATA"
        changed = (json.dumps(document, separators=(",", ":")) + "\n").encode("utf-8")
        with self.assertRaisesRegex(server.ValidationError, "record ID"):
            server.validate_bundle_bytes(changed, headers_for(changed))

    def test_exact_bytes_are_saved_without_reformatting(self) -> None:
        data = valid_bundle()
        with tempfile.TemporaryDirectory() as temporary:
            destination = server.store_exact_bytes(
                Path(temporary), "BND-0123456789ABCDEF", data
            )
            self.assertEqual(data, destination.read_bytes())

    def test_non_loopback_binding_is_rejected(self) -> None:
        with self.assertRaises(Exception):
            server.validate_loopback_host("0.0.0.0")

    def test_http_upload_stores_exact_body_and_logs_receipt(self) -> None:
        data = valid_bundle()
        with tempfile.TemporaryDirectory() as temporary:
            receiver = server.LabReceiver(("127.0.0.1", 0), Path(temporary))
            thread = threading.Thread(target=receiver.serve_forever, daemon=True)
            thread.start()
            try:
                port = receiver.server_address[1]
                request = urllib.request.Request(
                    f"http://127.0.0.1:{port}/upload",
                    data=data,
                    headers={
                        "Content-Type": "application/json; charset=utf-8",
                        **headers_for(data),
                    },
                    method="POST",
                )
                with urllib.request.urlopen(request, timeout=3) as response:
                    receipt = json.loads(response.read())
                self.assertEqual(201, response.status)
                self.assertEqual(server.sha256_hex(data), receipt["sha256"])
                self.assertEqual(
                    data,
                    (Path(temporary) / "BND-0123456789ABCDEF.json").read_bytes(),
                )
                log_entries = (Path(temporary) / "receiver_access.jsonl").read_text(
                    encoding="utf-8"
                ).splitlines()
                self.assertEqual("stored", json.loads(log_entries[-1])["outcome"])
            finally:
                receiver.shutdown()
                receiver.server_close()
                thread.join(timeout=3)


if __name__ == "__main__":
    unittest.main()
