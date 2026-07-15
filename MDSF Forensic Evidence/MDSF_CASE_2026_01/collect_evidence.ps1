# MDSF Case 2026-01 - Evidence Collection Script (Safe Version)
$CaseRoot = Get-Location
$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$Manifest = Join-Path $CaseRoot "00_admin\evidence_manifest.csv"

Write-Host "=== MDSF CASE 2026-01 EVIDENCE COLLECTION ===" -ForegroundColor Cyan

# Step 1: Create folder structure
Write-Host "`n[1/7] Creating folder structure..." -ForegroundColor Green
$Folders = @("00_admin", "01_baseline", "02_victim_source", "03_live_capture", "04_acquisition", "05_working", "06_analysis", "07_exports", "08_report\screenshots")
foreach ($folder in $Folders) {
    New-Item -ItemType Directory -Force -Path (Join-Path $CaseRoot $folder) | Out-Null
}

# Step 2: Create CSV files
Write-Host "[2/7] Creating CSV tracking files..." -ForegroundColor Green
"timestamp_utc,timestamp_sgt,operator,action,command_or_tool,result,notes" | Out-File -FilePath (Join-Path $CaseRoot "00_admin\activity_log.csv") -Encoding UTF8
"evidence_id,description,source,acquired_utc,acquired_sgt,size_bytes,sha256,collector,method,master_or_working,notes" | Out-File -FilePath $Manifest -Encoding UTF8
"record_id,scenario_time_sgt,scenario_time_utc,type,actor,description,expected_sources" | Out-File -FilePath (Join-Path $CaseRoot "02_victim_source\scenario_timeline.csv") -Encoding UTF8

# Step 3: Populate scenario timeline
Write-Host "[3/7] Populating scenario timeline..." -ForegroundColor Green
$timeline = @(
    "EVT-01,2026-08-03 09:12:00,2026-08-03 01:12:00,Email Received,VictimEvidence,Solicitor email re: restraining order,Email DB + Attachment",
    "EVT-02,2026-08-03 10:05:00,2026-08-03 02:05:00,Browser Search,Chrome,Search: how to check phone for stalkerware,Browser History",
    "EVT-03,2026-08-03 12:20:00,2026-08-03 04:20:00,SMS Sent,VictimEvidence,Message to Aisha about Mark,Message DB",
    "EVT-04,2026-08-03 14:35:00,2026-08-03 06:35:00,Location Ping,System/Simulated,Coords near Family Justice Courts,Location DB",
    "EVT-05,2026-08-03 14:42:00,2026-08-03 06:42:00,Photo Taken,Camera,Photo with matching EXIF GPS,Media DB + DCIM",
    "EVT-06,2026-08-04 19:10:00,2026-08-04 11:10:00,App Install,PackageInstaller,Device Care Demo sideloaded,Package Manager",
    "EVT-07,2026-08-04 19:14:00,2026-08-04 11:14:00,Data Copy,DeviceCareDemo,Copied synthetic records,App Audit Log",
    "EVT-08,2026-08-04 19:16:00,2026-08-04 11:16:00,Data Exfil,DeviceCareDemo,Transmitted JSON bundle,PCAP + Receiver Log",
    "EVT-09,2026-08-04 19:18:00,2026-08-04 11:18:00,Tampering,DeviceCareDemo,Modified NOTE-001,App Audit Log"
)
$timeline | Out-File -FilePath (Join-Path $CaseRoot "00_admin\scenario_timeline.csv") -Append -Encoding UTF8

# Step 4: Capture baseline ADB data
Write-Host "[4/7] Capturing baseline device data via ADB..." -ForegroundColor Green
& $Adb devices -l | Out-File (Join-Path $CaseRoot "01_baseline\adb_devices.txt")
& $Adb shell getprop | Out-File (Join-Path $CaseRoot "01_baseline\getprop.txt")
& $Adb shell pm list packages -f -i -U | Out-File (Join-Path $CaseRoot "01_baseline\packages_before.txt")
& $Adb shell settings list secure | Out-File (Join-Path $CaseRoot "01_baseline\settings_secure_before.txt")
& $Adb shell settings list global | Out-File (Join-Path $CaseRoot "01_baseline\settings_global_before.txt")
Write-Host "  [OK] Device properties captured" -ForegroundColor Green

# Step 5: Pull victim app database
Write-Host "[5/7] Pulling victim evidence database..." -ForegroundColor Green
$LiveCapturePath = Join-Path $CaseRoot "03_live_capture"
& $Adb shell am force-stop sg.edu.np.mdsf.victimevidence
& $Adb pull "/data/data/sg.edu.np.mdsf.victimevidence/databases/victim_evidence.db" (Join-Path $LiveCapturePath "victim_evidence.db")
& $Adb pull "/data/data/sg.edu.np.mdsf.victimevidence/databases/victim_evidence.db-wal" (Join-Path $LiveCapturePath "victim_evidence.db-wal") 2>$null
& $Adb pull "/data/data/sg.edu.np.mdsf.victimevidence/databases/victim_evidence.db-shm" (Join-Path $LiveCapturePath "victim_evidence.db-shm") 2>$null
& $Adb shell dumpsys package sg.edu.np.mdsf.victimevidence | Out-File (Join-Path $LiveCapturePath "victim_package_info.txt")
& $Adb logcat -d | Out-File (Join-Path $LiveCapturePath "victim_logcat.txt")
Write-Host "  [OK] Database and logs captured" -ForegroundColor Green

# Step 6: Generate hashes (Inline version to avoid bracket errors)
Write-Host "[6/7] Generating SHA-256 hashes..." -ForegroundColor Green

$filesToHash = @(
    @{ID="DB-001"; Desc="Victim Evidence Database"; Path=(Join-Path $LiveCapturePath "victim_evidence.db"); Method="ADB Pull"; Notes="Room SQLite database"},
    @{ID="DB-002"; Desc="Victim Evidence DB-WAL"; Path=(Join-Path $LiveCapturePath "victim_evidence.db-wal"); Method="ADB Pull"; Notes="Write-ahead log"},
    @{ID="DB-003"; Desc="Victim Evidence DB-SHM"; Path=(Join-Path $LiveCapturePath "victim_evidence.db-shm"); Method="ADB Pull"; Notes="Shared memory file"},
    @{ID="SEED-001"; Desc="Deterministic Seed JSON"; Path="C:\Users\gmdhu\AndroidStudioProjects\VictimEvidence\app\src\main\assets\victim_seed.json"; Method="Source Copy"; Notes="App asset file"},
    @{ID="BASE-001"; Desc="ADB Devices List"; Path=(Join-Path $CaseRoot "01_baseline\adb_devices.txt"); Method="ADB Command"; Notes="Device enumeration"},
    @{ID="BASE-002"; Desc="Device Properties"; Path=(Join-Path $CaseRoot "01_baseline\getprop.txt"); Method="ADB Command"; Notes="System properties"},
    @{ID="BASE-003"; Desc="Package List"; Path=(Join-Path $CaseRoot "01_baseline\packages_before.txt"); Method="ADB Command"; Notes="Installed packages"}
)

foreach ($file in $filesToHash) {
    if (Test-Path $file.Path) {
        $hash = (Get-FileHash $file.Path -Algorithm SHA256).Hash
        $size = (Get-Item $file.Path).Length
        $timeUTC = Get-Date -Format o
        $timeSGT = (Get-Date).AddHours(8).ToString("yyyy-MM-dd HH:mm:ss")
        $line = "$($file.ID),$($file.Desc),$($file.Path),$timeUTC,$timeSGT,$size,$hash,Examiner,$($file.Method),Master,$($file.Notes)"
        Add-Content -Path $Manifest -Value $line -Encoding UTF8
        Write-Host "  [OK] Hashed: $($file.ID)" -ForegroundColor Green
    } else {
        Write-Host "  [WARN] File not found: $($file.Path)" -ForegroundColor Yellow
    }
}

# Step 7: Create admin files
Write-Host "[7/7] Creating administrative documentation..." -ForegroundColor Green
$toolVersions = "Android Studio Version: Latest`nGradle Version: 8.4`nAndroid Gradle Plugin: 8.2.2`nKotlin Version: 1.9.22`nRoom Database Version: 2.6.1`nCollection Date (UTC): $(Get-Date -Format o)`nCollection Date (SGT): $((Get-Date).AddHours(8).ToString('yyyy-MM-dd HH:mm:ss'))"
$toolVersions | Out-File -FilePath (Join-Path $CaseRoot "00_admin\tool_versions.txt") -Encoding UTF8

$scopeDoc = "# Scope and Authority - MDSF Case 2026-SARA`n`n## Case Information`n- **Case ID**: MDSF-2026-SARA`n- **Victim**: Sara Tan (fictional)`n- **Suspect**: Mark Tan (fictional)`n- **Investigation Type**: Stalkerware simulation exercise`n`n## Scope`nThis evidence collection is limited to the Android 7.0 (API 24) emulator named 'Sara_Pixel_API24'.`n`n## Authority`nThis is a controlled educational simulation for the Mobile Device Security & Forensics module.`nAll data is synthetic and generated for laboratory purposes only.`n`n## Boundaries`n- No real personal data used`n- No real accounts or credentials`n- No actual command-and-control infrastructure`n- All evidence is self-contained within the emulator"
$scopeDoc | Out-File -FilePath (Join-Path $CaseRoot "00_admin\scope_and_authority.md") -Encoding UTF8

Write-Host "`n=== EVIDENCE COLLECTION COMPLETE ===" -ForegroundColor Cyan
Write-Host "Evidence manifest: $Manifest" -ForegroundColor Yellow