#!/usr/bin/env python3
"""Local-only receiver for the MDSF synthetic Android laboratory."""

from __future__ import annotations

import argparse
import hashlib
import ipaddress
import json
import os
import re
import sys
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Mapping

CASE_ID = "MDSF-2026-SARA"
BUNDLE_SCHEMA = "mdsf-lab-bundle-v2"
SOURCE_PACKAGE = "sg.edu.np.mdsf.victimevidence"
SOURCE_PROVIDER = "sg.edu.np.mdsf.victimevidence.provider"
SOURCE_URI = "content://sg.edu.np.mdsf.victimevidence.provider/evidence"
MAX_BODY_BYTES = 1024 * 1024
EXPECTED_IDS = {
    "MSG-002",
    "EML-001",
    "WEB-001",
    "LOC-001",
    "IMG-001",
    "NOTE-001",
    "DL-001",
}
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
BUNDLE_ID_RE = re.compile(r"^BND-[0-9A-F]{16}$")
RUN_ID_RE = re.compile(r"^RUN-[0-9]{8}T[0-9]{9}Z$")

TOP_LEVEL_KEYS = {
    "schema",
    "case_id",
    "bundle_id",
    "run_id",
    "device_label",
    "source_package",
    "source_provider",
    "source_uri",
    "scenario_collection_time_utc",
    "item_count",
    "records",
}
RECORD_KEYS = {
    "record_id",
    "evidence_type",
    "event_time_utc",
    "original_payload_json",
    "working_payload_json",
    "provider_sha256",
    "calculated_sha256",
}


class ValidationError(ValueError):
    """Raised when a request is outside the documented lab contract."""


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def validate_loopback_host(host: str) -> str:
    candidate = "127.0.0.1" if host == "localhost" else host
    try:
        address = ipaddress.ip_address(candidate)
    except ValueError as error:
        raise argparse.ArgumentTypeError("host must be a numeric loopback address") from error
    if not address.is_loopback:
        raise argparse.ArgumentTypeError("receiver must remain bound to a loopback address")
    if address.version != 4:
        raise argparse.ArgumentTypeError("this lab receiver currently supports IPv4 loopback only")
    return str(address)


def validate_bundle_bytes(data: bytes, headers: Mapping[str, str]) -> dict[str, Any]:
    if not data:
        raise ValidationError("empty request body")
    if len(data) > MAX_BODY_BYTES:
        raise ValidationError("request body exceeds 1 MB")

    request_case = headers.get("X-MDSF-Case", "")
    request_bundle = headers.get("X-Bundle-Id", "")
    request_hash = headers.get("X-Bundle-SHA256", "").lower()
    if request_case != CASE_ID:
        raise ValidationError("unexpected case header")
    if not BUNDLE_ID_RE.fullmatch(request_bundle):
        raise ValidationError("invalid bundle ID header")
    if not SHA256_RE.fullmatch(request_hash):
        raise ValidationError("invalid SHA-256 header")
    actual_hash = sha256_hex(data)
    if request_hash != actual_hash:
        raise ValidationError("request body hash does not match header")

    try:
        document = json.loads(data.decode("utf-8", errors="strict"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ValidationError("body is not valid UTF-8 JSON") from error
    if not isinstance(document, dict):
        raise ValidationError("bundle root must be an object")
    if set(document) != TOP_LEVEL_KEYS:
        raise ValidationError("bundle contains missing or unexpected top-level fields")
    if document["schema"] != BUNDLE_SCHEMA or document["case_id"] != CASE_ID:
        raise ValidationError("unexpected bundle schema or case")
    if document["bundle_id"] != request_bundle:
        raise ValidationError("bundle ID body/header mismatch")
    if not isinstance(document["run_id"], str) or not RUN_ID_RE.fullmatch(document["run_id"]):
        raise ValidationError("invalid run ID")
    if document["device_label"] != "Sara_Pixel_API24":
        raise ValidationError("unexpected device label")
    if document["source_package"] != SOURCE_PACKAGE:
        raise ValidationError("unexpected source package")
    if document["source_provider"] != SOURCE_PROVIDER or document["source_uri"] != SOURCE_URI:
        raise ValidationError("unexpected source provider")
    if document["scenario_collection_time_utc"] != "2026-08-04T01:00:00Z":
        raise ValidationError("unexpected scenario collection time")

    records = document["records"]
    if not isinstance(records, list) or document["item_count"] != len(records):
        raise ValidationError("item count does not match records")
    if len(records) != len(EXPECTED_IDS):
        raise ValidationError("exactly seven synthetic records are required")

    seen_ids: set[str] = set()
    for record in records:
        if not isinstance(record, dict) or set(record) != RECORD_KEYS:
            raise ValidationError("record contains missing or unexpected fields")
        record_id = record["record_id"]
        if record_id not in EXPECTED_IDS or record_id in seen_ids:
            raise ValidationError("unexpected or duplicate record ID")
        seen_ids.add(record_id)
        if not isinstance(record["evidence_type"], str) or not record["evidence_type"]:
            raise ValidationError("invalid evidence type")
        if not isinstance(record["event_time_utc"], str) or not record["event_time_utc"].endswith("Z"):
            raise ValidationError("invalid event timestamp")
        for payload_field in ("original_payload_json", "working_payload_json"):
            payload = record[payload_field]
            if not isinstance(payload, str):
                raise ValidationError("payload fields must contain JSON strings")
            try:
                parsed_payload = json.loads(payload)
            except json.JSONDecodeError as error:
                raise ValidationError("record payload is not valid JSON") from error
            if not isinstance(parsed_payload, dict):
                raise ValidationError("record payload must encode a JSON object")
        for hash_field in ("provider_sha256", "calculated_sha256"):
            value = record[hash_field]
            if not isinstance(value, str) or not SHA256_RE.fullmatch(value):
                raise ValidationError("invalid record SHA-256")
        if record["provider_sha256"] != record["calculated_sha256"]:
            raise ValidationError("provider and calculated hashes differ")
        if sha256_hex(record["original_payload_json"].encode("utf-8")) != record["calculated_sha256"]:
            raise ValidationError("record payload does not match calculated hash")

    if seen_ids != EXPECTED_IDS:
        raise ValidationError("synthetic allowlist is incomplete")
    return document


def store_exact_bytes(output_dir: Path, bundle_id: str, data: bytes) -> Path:
    output_dir.mkdir(parents=True, exist_ok=True)
    if not BUNDLE_ID_RE.fullmatch(bundle_id):
        raise ValidationError("unsafe bundle filename")
    destination = output_dir / f"{bundle_id}.json"
    with destination.open("xb") as stream:
        stream.write(data)
        stream.flush()
        os.fsync(stream.fileno())
    if destination.read_bytes() != data:
        destination.unlink(missing_ok=True)
        raise OSError("stored bytes failed verification")
    return destination


def append_jsonl(log_path: Path, entry: Mapping[str, Any]) -> None:
    log_path.parent.mkdir(parents=True, exist_ok=True)
    encoded = (json.dumps(dict(entry), sort_keys=True, separators=(",", ":")) + "\n").encode("utf-8")
    with log_path.open("ab") as stream:
        stream.write(encoded)
        stream.flush()
        os.fsync(stream.fileno())


class LabReceiver(ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, address: tuple[str, int], output_dir: Path):
        super().__init__(address, LabReceiverHandler)
        self.output_dir = output_dir.resolve()
        self.access_log = self.output_dir / "receiver_access.jsonl"


class LabReceiverHandler(BaseHTTPRequestHandler):
    server: LabReceiver
    protocol_version = "HTTP/1.1"

    def do_GET(self) -> None:  # noqa: N802 - BaseHTTPRequestHandler API
        if self.path != "/health":
            self._reply(404, {"status": "not_found"})
            return
        self._reply(200, {"status": "ready", "case_id": CASE_ID, "time_utc": utc_now()})

    def do_POST(self) -> None:  # noqa: N802 - BaseHTTPRequestHandler API
        started = utc_now()
        if self.path != "/upload":
            self._log_upload(started, 404, 0, "", "path_not_found", "")
            self._reply(404, {"status": "not_found"})
            return
        if self.headers.get_content_type() != "application/json":
            self._log_upload(started, 415, 0, "", "invalid_content_type", "")
            self._reply(415, {"status": "rejected", "error": "content_type"})
            return
        try:
            content_length = int(self.headers.get("Content-Length", ""))
        except ValueError:
            content_length = -1
        if content_length < 1 or content_length > MAX_BODY_BYTES:
            self._log_upload(started, 413, max(content_length, 0), "", "invalid_length", "")
            self._reply(413, {"status": "rejected", "error": "length"})
            return

        data = self.rfile.read(content_length)
        if len(data) != content_length:
            self._log_upload(started, 400, len(data), sha256_hex(data), "short_body", "")
            self._reply(400, {"status": "rejected", "error": "short_body"})
            return
        try:
            document = validate_bundle_bytes(data, self.headers)
            destination = store_exact_bytes(self.server.output_dir, document["bundle_id"], data)
        except FileExistsError:
            self._log_upload(started, 409, len(data), sha256_hex(data), "duplicate", "")
            self._reply(409, {"status": "rejected", "error": "duplicate"})
            return
        except ValidationError as error:
            self._log_upload(started, 422, len(data), sha256_hex(data), "validation_error", str(error))
            self._reply(422, {"status": "rejected", "error": str(error)})
            return
        except OSError as error:
            self._log_upload(started, 500, len(data), sha256_hex(data), "storage_error", str(error))
            self._reply(500, {"status": "error", "error": "storage"})
            return

        digest = sha256_hex(data)
        self._log_upload(started, 201, len(data), digest, "stored", destination.name)
        self._reply(201, {
            "status": "stored",
            "received_bytes": len(data),
            "sha256": digest,
            "filename": destination.name,
        })

    def do_PUT(self) -> None:  # noqa: N802
        self._reply(405, {"status": "method_not_allowed"}, {"Allow": "GET, POST"})

    def do_DELETE(self) -> None:  # noqa: N802
        self._reply(405, {"status": "method_not_allowed"}, {"Allow": "GET, POST"})

    def do_PATCH(self) -> None:  # noqa: N802
        self._reply(405, {"status": "method_not_allowed"}, {"Allow": "GET, POST"})

    def log_message(self, fmt: str, *args: object) -> None:
        sys.stderr.write(f"[{utc_now()}] {self.client_address[0]} {fmt % args}\n")

    def _reply(self, status: int, payload: Mapping[str, Any], extra_headers: Mapping[str, str] | None = None) -> None:
        body = (json.dumps(dict(payload), sort_keys=True, separators=(",", ":")) + "\n").encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        for key, value in (extra_headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        self.wfile.write(body)

    def _log_upload(self, time_utc: str, status: int, size: int, digest: str,
                    outcome: str, detail: str) -> None:
        append_jsonl(self.server.access_log, {
            "time_utc": time_utc,
            "remote_address": self.client_address[0],
            "method": "POST",
            "path": self.path,
            "status": status,
            "received_bytes": size,
            "sha256": digest,
            "outcome": outcome,
            "detail": detail,
        })


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Local-only receiver for the MDSF synthetic lab")
    parser.add_argument("--host", type=validate_loopback_host, default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--output", type=Path, default=Path("received"))
    args = parser.parse_args()
    if not 1024 <= args.port <= 65535:
        parser.error("port must be between 1024 and 65535")
    return args


def main() -> int:
    args = parse_args()
    server = LabReceiver((args.host, args.port), args.output)
    print(f"MDSF receiver listening on http://{args.host}:{args.port}")
    print(f"Exact bundles and logs: {server.output_dir}")
    try:
        server.serve_forever(poll_interval=0.25)
    except KeyboardInterrupt:
        print("\nStopping receiver")
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
