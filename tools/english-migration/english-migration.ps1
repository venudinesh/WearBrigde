<#
.SYNOPSIS
  Keeps WearBridge English across upstream updates.

.DESCRIPTION
  Two modes, driven by glossaries stored next to this script:

  -Phone   Re-applies the English translation to phone sources (WearBrigde/app/src/main).
           Run after pulling/merging upstream commits that bring new Chinese literals.
           Uses glossary_phone.json (lineMap + literalMap). -Check only reports.

  -Watch   Takes an official Wear OS companion APK (path via -WatchApk, or -LatestWatch
           to fetch the newest WearDirtyFrag-Release asset), translates every Chinese
           const-string in smali using glossary_watch.json, sets the app label, rebinds
           the WatchLink signing identity to the local debug keystore (so it pairs with
           the locally built debug phone APK), rebuilds, zipaligns, signs, and optionally
           installs to the watch (-WatchSerial).

  Anything the glossaries do not cover is written to the report file and the script
  exits with code 1 so it is obvious what to translate and add to the glossary.
#>
param(
    [switch]$Phone,
    [switch]$Check,
    [string]$SourceRoot = '',
    [string]$WatchApk = '',
    [switch]$LatestWatch,
    [switch]$NoSign,
    [switch]$IncludeLibraries,
    [string]$OutputDir = '',
    [string]$WatchSerial = '',
    [string]$Keystore = '',
    [string]$StorePass = 'android',
    [string]$KeyAlias = 'androiddebugkey',
    [string]$KeyPass = 'android',
    [string]$WatchLinkSecret = '',
    [string]$BuildTools = '',
    [string]$Adb = '',
    [string]$Apktool = '',
    [string]$TempRoot = ''
)

$ErrorActionPreference = 'Stop'
$toolDir = $PSScriptRoot
$workspace = (Resolve-Path (Join-Path $toolDir '..\..')).Path
$repo = Join-Path $workspace 'WearBrigde'
if (-not $SourceRoot) { $SourceRoot = Join-Path $repo 'app\src\main' }
if (-not $OutputDir) { $OutputDir = Join-Path $workspace 'artifacts' }
if (-not $Keystore) { $Keystore = Join-Path $env:USERPROFILE '.android\debug.keystore' }
if (-not $TempRoot) { $TempRoot = Join-Path $env:LOCALAPPDATA 'Temp\opencode\english-migration' }
if (-not (Test-Path $OutputDir)) { New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null }

$reportPath = Join-Path $OutputDir 'english-migration-report.txt'
$report = New-Object System.Collections.Generic.List[string]
function Add-Report([string]$line) { $script:report.Add($line); Write-Host $line }

$cjkRx = [regex]'[\u4e00-\u9fff]'
$cjkEscRx = [regex]'\\u(4[0-9a-fA-F]{3}|5[0-9a-fA-F]{3}|6[0-9a-fA-F]{3}|7[0-9a-fA-F]{3}|8[0-9a-fA-F]{3}|9[0-9a-fA-F]{3}|ff[0-9a-fA-F]{2}|30[0-3][0-9a-fA-F])'

function Read-JsonMap([string]$path) {
    $raw = [IO.File]::ReadAllText($path, [Text.UTF8Encoding]::new($false))
    return ($raw | ConvertFrom-Json)
}

function ConvertTo-SmaliLiteral([string]$s) {
    $sb = New-Object System.Text.StringBuilder
    foreach ($ch in $s.ToCharArray()) {
        $code = [int]$ch
        if ($ch -eq '\') { [void]$sb.Append('\\') }
        elseif ($ch -eq '"') { [void]$sb.Append('\"') }
        elseif ($code -eq 10) { [void]$sb.Append('\n') }
        elseif ($code -eq 13) { [void]$sb.Append('\r') }
        elseif ($code -eq 9) { [void]$sb.Append('\t') }
        elseif ($code -lt 32 -or $code -gt 126) { [void]$sb.Append(('\u{0:x4}' -f $code)) }
        else { [void]$sb.Append($ch) }
    }
    return $sb.ToString()
}

function ConvertFrom-SmaliLiteral([string]$raw) {
    $sb = New-Object System.Text.StringBuilder
    $i = 0
    while ($i -lt $raw.Length) {
        $ch = $raw[$i]
        if ($ch -eq '\' -and ($i + 1) -lt $raw.Length) {
            $n = $raw[$i + 1]
            if ($n -eq 'u' -and ($i + 5) -lt $raw.Length) {
                $hex = $raw.Substring($i + 2, 4)
                [void]$sb.Append([char][Convert]::ToInt32($hex, 16))
                $i += 6; continue
            }
            switch ($n) {
                'n' { [void]$sb.Append("`n"); $i += 2; continue }
                'r' { [void]$sb.Append("`r"); $i += 2; continue }
                't' { [void]$sb.Append("`t"); $i += 2; continue }
                '\' { [void]$sb.Append('\'); $i += 2; continue }
                '"' { [void]$sb.Append('"'); $i += 2; continue }
                "'" { [void]$sb.Append("'"); $i += 2; continue }
                default { [void]$sb.Append($n); $i += 2; continue }
            }
        }
        [void]$sb.Append($ch); $i++
    }
    return $sb.ToString()
}

# ------------------------------------------------------------------ Phone mode
function Invoke-PhoneMode {
    $glossary = Read-JsonMap (Join-Path $toolDir 'glossary_phone.json')
    $lineMap = @{}
    foreach ($p in $glossary.lineMap.PSObject.Properties) { $lineMap[$p.Name] = [string]$p.Value }
    $litMap = @{}
    foreach ($p in $glossary.literalMap.PSObject.Properties) { $litMap[$p.Name] = [string]$p.Value }
    # longest first for substring fallback
    $litKeys = @($litMap.Keys | Sort-Object { $_.Length } -Descending)

    $litRx = [regex]'(?s)"((?:[^"\\]|\\.)*)"'
    $rewrites = @()
    $rwPath = Join-Path $toolDir 'rewrites_phone.json'
    if (Test-Path $rwPath) {
        $rw = Read-JsonMap $rwPath
        $rewrites = @($rw.rewrites)
    }
    $files = Get-ChildItem $SourceRoot -Recurse -File -Include '*.kt', '*.xml' | Where-Object { $_.FullName -notmatch '\\(build|\.gradle)\\' }
    $filesChanged = 0; $linesTranslated = 0; $rewriteApplied = 0; $residual = New-Object System.Collections.Generic.List[string]
    foreach ($file in $files) {
        $text = [IO.File]::ReadAllText($file.FullName, [Text.UTF8Encoding]::new($false))
        $hadCjk = $cjkRx.IsMatch($text)
        $rewrote = $false
        if ($rewrites.Count -gt 0) {
            $norm = $text -replace "`r`n", "`n"
            foreach ($r in $rewrites) {
                $from = [string]$r.from; $to = [string]$r.to
                if ($norm.Contains($from)) { $norm = $norm.Replace($from, $to); $rewrote = $true; $rewriteApplied++ }
            }
            if ($rewrote) { $text = $norm }
        }
        if (-not $hadCjk -and -not $rewrote) { continue }
        if (-not $cjkRx.IsMatch($text)) {
            # rewrites removed every Chinese literal in this file
            if ($rewrote -and -not $Check) { [IO.File]::WriteAllText($file.FullName, $text, [Text.UTF8Encoding]::new($false)); $filesChanged++ }
            elseif ($rewrote) { $filesChanged++ }
            continue
        }
        $isKt = $file.Extension -eq '.kt'
        $srcLines = $text -split "`n"
        $outLines = New-Object System.Collections.Generic.List[string]
        $fileChanged = $rewrote
        foreach ($rawLine in $srcLines) {
            $line = $rawLine.TrimEnd("`r")
            if (-not $cjkRx.IsMatch($line)) { $outLines.Add($line); continue }
            $trim = $line.Trim()
            $indent = $line.Substring(0, $line.Length - $line.TrimStart().Length)
            $newLine = $null
            if ($lineMap.ContainsKey($trim)) {
                $newLine = $indent + $lineMap[$trim]
            } elseif ($isKt) {
                $candidate = $litRx.Replace($line, {
                    param($m)
                    $content = $m.Groups[1].Value
                    if ($litMap.ContainsKey($content)) { return '"' + $litMap[$content] + '"' }
                    if (-not $cjkRx.IsMatch($content)) { return $m.Value }
                    $c = $content
                    foreach ($k in $litKeys) { if ($c.Contains($k)) { $c = $c.Replace($k, $litMap[$k]) } }
                    if ($c -ne $content) { return '"' + $c + '"' }
                    return $m.Value
                })
                if ($candidate -ne $line) { $newLine = $candidate }
            } else {
                $candidate = $line
                foreach ($k in $litKeys) { if ($candidate.Contains($k)) { $candidate = $candidate.Replace($k, $litMap[$k]) } }
                if ($candidate -ne $line) { $newLine = $candidate }
            }
            if ($newLine -ne $null -and $newLine -ne $line -and -not $cjkRx.IsMatch($newLine)) {
                $outLines.Add($newLine); $fileChanged = $true; $linesTranslated++
            } else {
                $outLines.Add($line)
                if ($cjkRx.IsMatch($line)) {
                    $rel = $file.FullName.Substring($SourceRoot.Length).TrimStart('\')
                    $residual.Add("$rel :: $trim")
                }
            }
        }
        if ($fileChanged -and -not $Check) {
            $newText = ($outLines -join "`n")
            [IO.File]::WriteAllText($file.FullName, $newText, [Text.UTF8Encoding]::new($false))
            $filesChanged++
        } elseif ($fileChanged) {
            $filesChanged++
        }
    }
    Add-Report "PHONE mode: source=$SourceRoot"
    Add-Report "PHONE: files needing/having translation=$filesChanged lines translated=$linesTranslated rewrites=$rewriteApplied residual=$($residual.Count)"
    if ($residual.Count -gt 0) {
        Add-Report 'PHONE: untranslated lines (add to glossary_phone.json):'
        $residual | Select-Object -First 200 | ForEach-Object { Add-Report "  $_" }
        return 1
    }
    return 0
}

# ------------------------------------------------------------------ Watch mode
function Resolve-BuildTools {
    if ($BuildTools) { return $BuildTools }
    $root = Join-Path $env:LOCALAPPDATA 'Android\Sdk\build-tools'
    $dir = Get-ChildItem $root -Directory | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $dir) { throw "Android build-tools not found under $root" }
    return $dir.FullName
}

function Resolve-Adb {
    if ($Adb) { return $Adb }
    $cand = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
    if (Test-Path $cand) { return $cand }
    $c = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    throw 'adb not found'
}

function Resolve-Apktool {
    if ($Apktool) { return $Apktool }
    $c = Get-Command apktool.bat -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    $c = Get-Command apktool -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    throw 'apktool not found'
}

function Get-LatestWatchApkUrl {
    $rel = Invoke-RestMethod -Uri 'https://api.github.com/repos/799953468/WearDirtyFrag-Release/releases?per_page=10' -Headers @{ 'User-Agent' = 'english-migration' }
    $r = $rel | Where-Object { -not $_.draft } | Select-Object -First 1
    if (-not $r) { throw 'No watch release found' }
    $asset = $r.assets | Where-Object { $_.name -like '*.apk' } | Select-Object -First 1
    if (-not $asset) { throw "No APK asset in release $($r.tag_name)" }
    return @{ url = $asset.browser_download_url; name = $asset.name; tag = $r.tag_name }
}

function Invoke-WatchMode {
    if ($LatestWatch) {
        $info = Get-LatestWatchApkUrl
        $dlDir = Join-Path $TempRoot 'downloads'
        New-Item -ItemType Directory -Force -Path $dlDir | Out-Null
        $WatchApk = Join-Path $dlDir $info.name
        Add-Report "WATCH: downloading $($info.tag) -> $WatchApk"
        Invoke-WebRequest -Uri $info.url -OutFile $WatchApk -UseBasicParsing
    }
    if (-not $WatchApk -or -not (Test-Path $WatchApk)) { throw "Watch APK not found: $WatchApk" }
    $apkHash = (Get-FileHash $WatchApk -Algorithm SHA256).Hash.ToLower()
    Add-Report "WATCH: input=$WatchApk sha256=$apkHash"

    $work = Join-Path $TempRoot ("build-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
    $decoded = Join-Path $work 'decoded'
    New-Item -ItemType Directory -Force -Path $work | Out-Null
    $apktoolCmd = Resolve-Apktool
    & $apktoolCmd d -f -o $decoded $WatchApk 2>&1 | Select-Object -Last 2 | Out-Null
    if (-not (Test-Path $decoded)) { throw 'apktool decode failed' }

    # --- translate smali const-strings
    $glossary = Read-JsonMap (Join-Path $toolDir 'glossary_watch.json')
    $watchMap = @{}
    foreach ($p in $glossary.strings.PSObject.Properties) { $watchMap[$p.Name] = [string]$p.Value }
    $appLabel = [string]$glossary.appLabel
    if (-not $appLabel) { $appLabel = 'WearBridge Watch' }

    $constRx = [regex]'(?s)const-string(?:/jumbo)? ([^,]+), "((?:[^"\\]|\\.)*)"'
    $script:watchReplaced = 0
    $script:watchResidual = New-Object System.Collections.Generic.List[string]
    $smaliDirs = Get-ChildItem $decoded -Directory | Where-Object { $_.Name -match '^smali(_classes\d+)?$' }
    foreach ($sd in $smaliDirs) {
        $appSmali = Get-ChildItem $sd.FullName -Recurse -Filter '*.smali'
        if (-not $IncludeLibraries) { $appSmali = $appSmali | Where-Object { $_.FullName -match '\\com\\alfred\\' } }
        $appSmali | ForEach-Object {
            $file = $_.FullName
            $text = [IO.File]::ReadAllText($file, [Text.UTF8Encoding]::new($false))
            if ($text.IndexOf('const-string') -lt 0) { return }
            $newText = $constRx.Replace($text, {
                param($m)
                $raw = $m.Groups[2].Value
                if (-not $cjkEscRx.IsMatch($raw) -and -not $cjkRx.IsMatch($raw)) { return $m.Value }
                $dec = ConvertFrom-SmaliLiteral $raw
                $kind = if ($m.Value.StartsWith('const-string/jumbo')) { 'const-string/jumbo' } else { 'const-string' }
                if ($watchMap.ContainsKey($dec)) {
                    $script:watchReplaced++
                    return $kind + ' ' + $m.Groups[1].Value + ', "' + (ConvertTo-SmaliLiteral $watchMap[$dec]) + '"'
                }
                $script:watchResidual.Add("$($file.Substring($decoded.Length).TrimStart('\')) :: $($dec -replace "`r",'\r' -replace "`n",'\n')")
                return $m.Value
            })
            if ($newText -ne $text) {
                [IO.File]::WriteAllText($file, $newText, [Text.UTF8Encoding]::new($false))
            }
        }
    }
    $replaced = $script:watchReplaced
    $residual = $script:watchResidual
    Add-Report "WATCH: smali literals translated=$replaced residual=$($residual.Count)"
    if ($residual.Count -gt 0) {
        Add-Report 'WATCH: untranslated literals (add to glossary_watch.json):'
        $residual | Select-Object -First 200 | ForEach-Object { Add-Report "  $_" }
    }

    # --- app label (default values only; localized Play-services strings left alone)
    $vals = Join-Path $decoded 'res\values\strings.xml'
    if (Test-Path $vals) {
        $vt = [IO.File]::ReadAllText($vals, [Text.UTF8Encoding]::new($false))
        $vt2 = [regex]::Replace($vt, '(?s)(<string name="app_name">).*?(</string>)', '${1}' + $appLabel + '${2}')
        if ($vt2 -ne $vt) { [IO.File]::WriteAllText($vals, $vt2, [Text.UTF8Encoding]::new($false)); Add-Report "WATCH: app_name -> $appLabel" }
    }

    # --- pin WatchLink identity to the local debug keystore (matches debug phone build)
    $identity = $null
    if (-not $NoSign) {
        $derive = Join-Path $toolDir 'DeriveIdentity.java'
        $out = & java $derive $Keystore $StorePass $KeyAlias $KeyPass $WatchLinkSecret
        $identity = @{}
        foreach ($l in $out) { $kv = $l -split '=', 2; if ($kv.Count -eq 2) { $identity[$kv[0]] = $kv[1].Trim() } }
        if (-not $identity['certSha256'] -or -not $identity['authKeyHex']) { throw "DeriveIdentity failed: $out" }
        $newCert = $identity['certSha256']; $newAuth = $identity['authKeyHex']
        Add-Report "WATCH: identity cert=$newCert"

        $patchedController = 0
        foreach ($sd in $smaliDirs) {
            Get-ChildItem $sd.FullName -Recurse -Filter '*.smali' | ForEach-Object {
                $file = $_.FullName
                $text = [IO.File]::ReadAllText($file, [Text.UTF8Encoding]::new($false))
                if ($text.IndexOf('WatchLinkAuth$Credentials;-><init>') -lt 0 -and $text.IndexOf('WATCHLINK_CERT_SHA256') -lt 0) { return }
                if ($text.IndexOf('WatchLinkAuth$Credentials;-><init>') -ge 0) {
                    # <clinit>: new-instance Credentials; const-string vX, "<cert>"; const-string vY, "<auth>"; invoke-direct ... Credentials-><init>
                    $rx = [regex]'(?s)(WatchLinkAuth\$Credentials;\s*\n\s*\.line[^\n]*\n\s*const-string(?:/jumbo)? [^,]+, ")[0-9a-fA-F]{64}("(?:[^\n]*\n){0,8}?\s*const-string(?:/jumbo)? [^,]+, ")[0-9a-fA-F]{64}(")'
                    $new = $rx.Replace($text, '${1}' + $newCert + '${2}' + $newAuth + '${3}', 1)
                    if ($new -ne $text) { [IO.File]::WriteAllText($file, $new, [Text.UTF8Encoding]::new($false)); $patchedController++ }
                }
                if ($text.IndexOf('WATCHLINK_CERT_SHA256') -ge 0) {
                    $t2 = [regex]::Replace($text, '(WATCHLINK_CERT_SHA256:Ljava/lang/String; = ")[0-9a-fA-F]{64}(")', '${1}' + $newCert + '${2}')
                    $t2 = [regex]::Replace($t2, '(WATCHLINK_AUTH_KEY:Ljava/lang/String; = ")[0-9a-fA-F]{64}(")', '${1}' + $newAuth + '${2}')
                    $t2 = $t2.Replace('WATCHLINK_IS_RELEASE_KEY:Z = true', 'WATCHLINK_IS_RELEASE_KEY:Z = false')
                    if ($t2 -ne $text) { [IO.File]::WriteAllText($file, $t2, [Text.UTF8Encoding]::new($false)); $patchedController++ }
                }
            }
        }
        Add-Report "WATCH: identity-patched files=$patchedController"
        if ($patchedController -eq 0) { Add-Report 'WATCH: WARNING signing identity hooks not found (new obfuscation?) - APK will still carry the author identity'; }
    }

    # --- rebuild
    $bt = Resolve-BuildTools
    $unsigned = Join-Path $work 'unsigned.apk'
    & $apktoolCmd b -q -f -o $unsigned $decoded 2>&1 | Select-Object -Last 4 | Out-Null
    if (-not (Test-Path $unsigned)) { throw 'apktool build failed' }
    $aligned = Join-Path $work 'aligned.apk'
    & (Join-Path $bt 'zipalign.exe') -f 4 $unsigned $aligned | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

    $version = 'unknown'
    $yml = Join-Path $decoded 'apktool.yml'
    if (Test-Path $yml) {
        $m = [regex]::Match([IO.File]::ReadAllText($yml), 'versionName:\s*''?([^\s'']+)')
        if ($m.Success) { $version = $m.Groups[1].Value }
    }
    $certTag = if ($identity) { $identity['certSha256'].Substring(0, 8) } else { 'unsigned' }
    $outApk = Join-Path $OutputDir ("WearDirtyFrag-en-" + $version + "-" + $certTag + ".apk")
    if ($NoSign) {
        Copy-Item $aligned $outApk -Force
    } else {
        if (Test-Path $outApk) { Remove-Item $outApk -Force }
        & (Join-Path $bt 'apksigner.bat') sign --ks $Keystore --ks-pass ("pass:" + $StorePass) --key-pass ("pass:" + $KeyPass) --ks-key-alias $KeyAlias --v4-signing-enabled false --out $outApk $aligned | Out-Null
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path $outApk)) { throw 'apksigner failed' }
    }
    $outHash = (Get-FileHash $outApk -Algorithm SHA256).Hash.ToLower()
    Add-Report "WATCH: output=$outApk sha256=$outHash"

    if ($WatchSerial) {
        $adbCmd = Resolve-Adb
        Add-Report "WATCH: installing to $WatchSerial"
        & $adbCmd -s $WatchSerial install -r $outApk 2>&1 | Select-Object -Last 2 | ForEach-Object { Add-Report "  $_" }
        $manifest = Join-Path $decoded 'AndroidManifest.xml'
        $launchAct = 'com.alfred.dirtyfragcheck.MainActivity'
        if (Test-Path $manifest) {
            $mf = [IO.File]::ReadAllText($manifest, [Text.UTF8Encoding]::new($false))
            $am = [regex]::Match($mf, '(?s)android:name="([^"]+)"[^>]*>\s*<intent-filter>\s*<action android:name="android\.intent\.action\.MAIN"')
            if ($am.Success) { $launchAct = $am.Groups[1].Value }
        }
        & $adbCmd -s $WatchSerial shell am start -W -n ("cn.com.nameidi.wearbridge/" + $launchAct) 2>&1 | Select-Object -First 5 | ForEach-Object { Add-Report "  $_" }
    }
    if ($residual.Count -gt 0) { return 1 }
    return 0
}

# ------------------------------------------------------------------ main
$rc = 0
if (-not $Phone -and -not $WatchApk -and -not $LatestWatch) {
    Write-Host 'Usage: english-migration.ps1 -Phone [-Check] | -WatchApk <apk> [-WatchSerial <serial>] | -LatestWatch'
    exit 2
}
Add-Report ("=== english-migration " + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + " ===")
if ($Phone) { $rc = [Math]::Max($rc, (Invoke-PhoneMode)) }
if ($WatchApk -or $LatestWatch) { $rc = [Math]::Max($rc, (Invoke-WatchMode)) }
[IO.File]::WriteAllLines($reportPath, $report, [Text.UTF8Encoding]::new($false))
Write-Host "report: $reportPath"
exit $rc
