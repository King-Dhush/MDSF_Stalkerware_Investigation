Description:

Preserved state of the Android 7.0 (API 24) emulator containing the populated VictimEvidence application database with deterministic seed data for Case MDSF-2026-SARA.

Technical Details:

Snapshot Name: S01\_VICTIM\_POPULATED

Emulator Device: Sara\_Pixel\_API24 (Pixel 5 profile)

Android Version: 7.0 Nougat (API Level 24)

Architecture: x86\_64

State: App installed, database seeded with 9 synthetic evidence records

Contents at Time of Snapshot:

Application: VictimEvidence (v1.0, build debug)

Database: victim\_evidence.db containing:

3 Person records (Sara Tan, Mark Tan, Aisha Lim)

2 Message records (SMS communications)

1 Email record (Solicitor appointment)

1 Browser event (Legal help search)

1 Location record (Family Justice Courts)

1 Media record (Photo with GPS metadata)

1 Note record (Battery usage observation)

App State: MainActivity loaded, seed data successfully imported

Purpose:

Preserves the exact state of victim's device at time of evidence collection

Allows reproduction of forensic analysis

Serves as master reference for timeline validation

Enables verification of database integrity via hash comparison

Collection Timestamp:

UTC: \[10:58]

SGT: \[10:58 + 8 hours]

Location:

Stored in Android Studio AVD snapshots directory:

C:\\Users\\gmdhu\\.android\\avd\\Sara\_Pixel\_API24.avd\\snapshots\\



