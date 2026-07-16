# MDSF local receiver

This receiver accepts only the controlled `MDSF-2026-SARA` synthetic bundle. It binds to IPv4 loopback, provides `GET /health` and `POST /upload`, saves the exact request bytes, calculates SHA-256 independently, and writes an append-only JSONL access log.

It has no command, polling, tasking, download, shell, or public-network feature.

## Start

From this folder:

```powershell
python .\server.py --output ..\MDSF_CASE_2026_01\07_exports\receiver
```

Android Emulator reaches the loopback listener through:

```text
http://10.0.2.2:8765
```

Check health from the host:

```powershell
Invoke-RestMethod http://127.0.0.1:8765/health
```

## Test

```powershell
python -m unittest -v test_server.py
```

The tests validate the fixed schema, case header, allowlisted IDs, body hash, exact-byte storage, and loopback-only binding.
