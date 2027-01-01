param([switch]$Special)

$ErrorActionPreference = "Stop"

# ---------------------------------------------------------------------------
# Build script for Liujin Remote. All text in this script is ASCII on purpose:
# Windows PowerShell 5.1 reads BOM-less scripts as ANSI, which would corrupt
# non-ASCII source literals. Tool invocations use an ASCII staging directory
# because aapt2 on Windows cannot open project paths containing CJK characters.
# ---------------------------------------------------------------------------

$ROOT = $PSScriptRoot
$STAGE = "D:\LiujinRemoteBuild"
$SDK = "D:\mc\tools\android"
$BT = Join-Path $SDK "build-tools\37.0.0"
$JAR = Join-Path $SDK "platforms\android-37.0\android.jar"
$JDK = Join-Path $SDK "jdk"

$BASE_VERSION_NAME = "6.38.89.228"
$BASE_VERSION_CODE = 113889228
$VERSION_CODE = $BASE_VERSION_CODE
if ($Special) {
    $VERSION_NAME = "$BASE_VERSION_NAME-special"
} else {
    $VERSION_NAME = $BASE_VERSION_NAME
}

$KEY_PROJECT = Join-Path $ROOT "keystore"
$KEYSTORE_PROJECT = Join-Path $KEY_PROJECT "liujin-remote.jks"
$KEYPROPS_PROJECT = Join-Path $KEY_PROJECT "keystore.properties"

function Invoke-Step {
    param([string]$Name, [scriptblock]$Action)
    Write-Output "=== $Name ==="
    & $Action
    if ($null -ne $LASTEXITCODE -and $LASTEXITCODE -ne 0) {
        throw "$Name failed (exit $LASTEXITCODE)"
    }
}

if (-not (Test-Path $JDK)) { throw "Missing JDK: $JDK" }
if (-not (Test-Path $JAR)) { throw "Missing Android 17 platform: $JAR" }
if (-not (Test-Path (Join-Path $BT "aapt2.exe"))) { throw "Missing build-tools 37.0.0: $BT" }

$env:JAVA_HOME = $JDK
$env:PATH = "$JDK\bin;$BT;$env:PATH"

# ---------- signing key (generated once, keep it for future updates) ----------
if (-not (Test-Path $KEYPROPS_PROJECT)) {
    New-Item -ItemType Directory -Path $KEY_PROJECT -Force | Out-Null
    $password = "Lj" + [Guid]::NewGuid().ToString("N").Substring(0, 24) + "9"
    [System.IO.File]::WriteAllText(
        $KEYPROPS_PROJECT,
        "storePassword=$password`r`nkeyPassword=$password`r`nkeyAlias=liujinremote`r`n",
        (New-Object System.Text.UTF8Encoding($false))
    )
}
$props = @{}
foreach ($line in [System.IO.File]::ReadAllLines($KEYPROPS_PROJECT, [System.Text.Encoding]::UTF8)) {
    if ($line -match "^\s*([^#=]+)=(.*)$") { $props[$matches[1].Trim()] = $matches[2].Trim() }
}
$STORE_PASS = $props["storePassword"]
$KEY_PASS = $props["keyPassword"]
$ALIAS = $props["keyAlias"]

if (-not (Test-Path $KEYSTORE_PROJECT)) {
    Write-Output "=== Generate signing key ==="
    & "$JDK\bin\keytool.exe" -genkeypair -keystore $KEYSTORE_PROJECT -alias $ALIAS `
        -keyalg RSA -keysize 2048 -validity 10000 -storetype JKS `
        -storepass $STORE_PASS -keypass $KEY_PASS `
        -dname "CN=Liujin Remote, OU=Liujin, O=Liujin, L=Local, ST=Local, C=CN" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

# ---------- ASCII staging directory ----------
if (Test-Path $STAGE) {
    $stageItem = Get-Item $STAGE -Force
    if (($stageItem.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -ne 0) {
        & cmd /c rmdir "$STAGE" | Out-Null
    } else {
        Remove-Item -Path $STAGE -Recurse -Force
    }
}
New-Item -ItemType Directory -Path $STAGE -Force | Out-Null
Copy-Item -Path (Join-Path $ROOT "src") -Destination (Join-Path $STAGE "src") -Recurse -Force
Copy-Item -Path (Join-Path $ROOT "res") -Destination (Join-Path $STAGE "res") -Recurse -Force
Copy-Item -Path (Join-Path $ROOT "AndroidManifest.xml") -Destination (Join-Path $STAGE "AndroidManifest.xml") -Force
Copy-Item -Path $KEY_PROJECT -Destination (Join-Path $STAGE "keystore") -Recurse -Force
Copy-Item -Path (Join-Path $ROOT "libs") -Destination (Join-Path $STAGE "libs") -Recurse -Force

$APP = $STAGE
$OUT = Join-Path $APP "build"
$KEYSTORE = Join-Path $STAGE "keystore\liujin-remote.jks"
$LIB_API = Join-Path $APP "libs\shizuku-api-13.1.5.jar"
$LIB_PROVIDER = Join-Path $APP "libs\shizuku-provider-13.1.5.jar"
$LIB_AIDL = Join-Path $APP "libs\shizuku-aidl-13.1.5.jar"
$LIB_SHARED = Join-Path $APP "libs\shizuku-shared-13.1.5.jar"
$LIB_HIDDEN_API = Join-Path $APP "libs\hiddenapibypass-6.2.jar"
New-Item -ItemType Directory -Path "$OUT\gen", "$OUT\classes", "$OUT\dex" -Force | Out-Null

Invoke-Step "1/7 compile resources" {
    & "$BT\aapt2.exe" compile --dir "$APP\res" -o "$OUT\res.zip"
}

Invoke-Step "2/7 link resources and manifest" {
    & "$BT\aapt2.exe" link `
        -o "$OUT\base.apk" `
        -I $JAR `
        --manifest "$APP\AndroidManifest.xml" `
        -R "$OUT\res.zip" `
        --java "$OUT\gen" `
        --auto-add-overlay `
        --min-sdk-version 31 `
        --target-sdk-version 37 `
        --version-code $VERSION_CODE `
        --version-name $VERSION_NAME
}

Invoke-Step "3/7 compile Java" {
    $files = @()
    Get-ChildItem "$APP\src" -Recurse -Filter *.java | ForEach-Object { $files += $_.FullName }
    Get-ChildItem "$OUT\gen" -Recurse -Filter R.java | ForEach-Object { $files += $_.FullName }
    [System.IO.File]::WriteAllLines((Join-Path $OUT "sources.txt"), $files, (New-Object System.Text.UTF8Encoding($false)))
    & "$JDK\bin\javac.exe" --release 8 -encoding UTF-8 -classpath "$JAR;$LIB_API;$LIB_PROVIDER;$LIB_AIDL;$LIB_SHARED;$LIB_HIDDEN_API" -nowarn `
        -d "$OUT\classes" "@$OUT\sources.txt"
}

Invoke-Step "4/7 build DEX" {
    & "$JDK\bin\jar.exe" cf "$OUT\classes.jar" -C "$OUT\classes" .
    if ($Special) {
        $r8Rules = Join-Path (Join-Path $ROOT "security") "r8-keep.pro"
        if (-not (Test-Path $r8Rules)) { throw "Missing R8 rules: $r8Rules" }
        & "$JDK\bin\java.exe" -cp "$BT\lib\d8.jar" com.android.tools.r8.R8 `
            --release --min-api 31 --lib $JAR `
            --pg-conf $r8Rules `
            --pg-map-output (Join-Path $OUT "mapping.txt") `
            --output "$OUT\dex" "$OUT\classes.jar" "$LIB_API" "$LIB_PROVIDER" "$LIB_AIDL" "$LIB_SHARED" "$LIB_HIDDEN_API"
        if ($LASTEXITCODE -ne 0) { throw "R8 failed (exit $LASTEXITCODE)" }
        $mappingDir = Join-Path (Join-Path $ROOT "security") "mapping"
        New-Item -ItemType Directory -Path $mappingDir -Force | Out-Null
        Copy-Item -Path (Join-Path $OUT "mapping.txt") `
            -Destination (Join-Path $mappingDir ($VERSION_NAME + ".txt")) -Force
    } else {
        & "$BT\d8.bat" --release --min-api 31 --lib $JAR --output "$OUT\dex" "$OUT\classes.jar" "$LIB_API" "$LIB_PROVIDER" "$LIB_AIDL" "$LIB_SHARED" "$LIB_HIDDEN_API"
    }
}

Invoke-Step "5/7 add classes.dex" {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    Add-Type -AssemblyName System.IO.Compression
    $apkPath = Join-Path $OUT "base.apk"
    $dexPath = Join-Path $OUT "dex\classes.dex"
    $zip = [System.IO.Compression.ZipFile]::Open($apkPath, [System.IO.Compression.ZipArchiveMode]::Update)
    try {
        $null = [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $dexPath, "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal)
        # Apache-2.0 libadb.so from the Shizuku/Shevery pairing implementation.
        # It is loaded in-process for the TLS/SPAKE2 wireless pairing protocol.
        foreach ($abi in @("arm64-v8a", "armeabi-v7a", "x86", "x86_64")) {
            $soPath = Join-Path (Join-Path (Join-Path $APP "libs") $abi) "libadb.so"
            if (-not (Test-Path -LiteralPath $soPath)) { throw "Missing native library: $soPath" }
            $null = [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $zip, $soPath, "lib/$abi/libadb.so", [System.IO.Compression.CompressionLevel]::Optimal)
        }
    } finally {
        $zip.Dispose()
    }
}

Invoke-Step "6/7 zipalign" {
    & "$BT\zipalign.exe" -f -p 4 "$OUT\base.apk" "$OUT\aligned.apk"
}

$FINAL_APK = Join-Path $OUT "LiujinRemote-$VERSION_NAME.apk"
Invoke-Step "7/7 sign" {
    & "$BT\apksigner.bat" sign `
        --ks $KEYSTORE --ks-key-alias $ALIAS `
        --ks-pass "pass:$STORE_PASS" --key-pass "pass:$KEY_PASS" `
        --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true `
        --out $FINAL_APK "$OUT\aligned.apk"
}

Write-Output "=== Verify ==="
& "$BT\apksigner.bat" verify --verbose --print-certs $FINAL_APK *> (Join-Path $OUT "verify.txt")
if ($LASTEXITCODE -ne 0) {
    Get-Content (Join-Path $OUT "verify.txt")
    throw "apksigner verify failed"
}
Get-Content (Join-Path $OUT "verify.txt") | Select-Object -First 10 | ForEach-Object { Write-Output $_ }

$badging = & "$BT\aapt2.exe" dump badging $FINAL_APK 2>&1
$badging | Select-String -Pattern "^package:|sdkVersion|targetSdkVersion|application-label:|launchable-activity" |
    ForEach-Object { Write-Output $_.Line }

New-Item -ItemType Directory -Path (Join-Path $ROOT "dist") -Force | Out-Null
$DIST_APK = Join-Path (Join-Path $ROOT "dist") "LiujinRemote-$VERSION_NAME.apk"
Copy-Item -Path $FINAL_APK -Destination $DIST_APK -Force
$WORKSPACE_APK = Join-Path (Split-Path $ROOT -Parent) "LiujinRemote-$VERSION_NAME.apk"
Copy-Item -Path $FINAL_APK -Destination $WORKSPACE_APK -Force

# ---------- version archive (keep every released version) ----------
# The archive root is D:\<self-made-software> for normal releases and
# D:\<special-self-made-software> for -Special builds. Names are built from
# Unicode code points so this ASCII-only script is not corrupted by Windows
# PowerShell 5's ANSI reading of BOM-less files.
if ($Special) {
    $ARCHIVE_ROOT = "D:\" + (-join ([char]0x7279, [char]0x6B8A, [char]0x81EA, [char]0x521B, [char]0x8F6F))
} else {
    $ARCHIVE_ROOT = "D:\" + (-join ([char]0x81EA, [char]0x521B, [char]0x8F6F))
}
$ARCHIVE_DIR = Join-Path $ARCHIVE_ROOT $VERSION_NAME
New-Item -ItemType Directory -Path $ARCHIVE_DIR -Force | Out-Null
$ARCHIVE_APK = Join-Path $ARCHIVE_DIR "LiujinRemote-$VERSION_NAME.apk"
Copy-Item -Path $FINAL_APK -Destination $ARCHIVE_APK -Force
Write-Output "Archive: $ARCHIVE_APK"

$hash = (Get-FileHash -Algorithm SHA256 -Path $FINAL_APK).Hash
$size = (Get-Item $FINAL_APK).Length
if ($Special) {
    $templatePath = Join-Path (Join-Path $ROOT "security") "SPECIAL-README-TEMPLATE.md"
    if (-not (Test-Path $templatePath)) {
        throw "Missing special-version template: $templatePath"
    }
    $mappingPath = Join-Path (Join-Path (Join-Path $ROOT "security") "mapping") ($VERSION_NAME + ".txt")
    $note = Get-Content -LiteralPath $templatePath -Raw -Encoding UTF8
    $note = $note.Replace("{{VERSION}}", $VERSION_NAME)
    $note = $note.Replace("{{VERSION_CODE}}", [string]$VERSION_CODE)
    $note = $note.Replace("{{BASE_VERSION}}", $BASE_VERSION_NAME)
    $note = $note.Replace("{{SHA256}}", $hash)
    $note = $note.Replace("{{MAPPING_PATH}}", $mappingPath)
    $note = $note.Replace("{{BUILD_DATE}}", (Get-Date -Format "yyyy-MM-dd HH:mm:ss"))
    [System.IO.File]::WriteAllText(
        (Join-Path $ARCHIVE_DIR "SPECIAL-README.md"),
        $note,
        (New-Object System.Text.UTF8Encoding($false))
    )
    [System.IO.File]::WriteAllText(
        (Join-Path $ARCHIVE_DIR "SHA256.txt"),
        $hash + "  LiujinRemote-" + $VERSION_NAME + ".apk`r`n",
        (New-Object System.Text.UTF8Encoding($false))
    )
}
@(
    "Liujin Remote $VERSION_NAME"
    "versionCode=$VERSION_CODE"
    "minSdk=31 (Android 12)"
    "targetSdk=37 (Android 17)"
    "APK=$WORKSPACE_APK"
    "Archive=$ARCHIVE_APK"
    "size=$size"
    "sha256=$hash"
) | Set-Content -Path (Join-Path $OUT "build-info.txt") -Encoding UTF8

Write-Output "=== Done ==="
Write-Output "APK: $WORKSPACE_APK"
Write-Output "Size: $size bytes"
Write-Output "SHA256: $hash"
