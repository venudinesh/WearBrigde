$ErrorActionPreference = 'Stop'
$tmp = "$env:LOCALAPPDATA\Temp\opencode\english-migration"
function Unesc([string]$raw) {
    $sb = New-Object System.Text.StringBuilder
    $i = 0
    while ($i -lt $raw.Length) {
        $ch = $raw[$i]
        if ($ch -eq '\' -and ($i + 1) -lt $raw.Length) {
            $n = $raw[$i + 1]
            if ($n -eq 'u' -and ($i + 5) -lt $raw.Length) { [void]$sb.Append([char][Convert]::ToInt32($raw.Substring($i + 2, 4), 16)); $i += 6; continue }
            switch ($n) {
                'n' { [void]$sb.Append("`n"); $i += 2; continue }
                'r' { [void]$sb.Append("`r"); $i += 2; continue }
                't' { [void]$sb.Append("`t"); $i += 2; continue }
                'b' { [void]$sb.Append([char]8); $i += 2; continue }
                'f' { [void]$sb.Append([char]12); $i += 2; continue }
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
$en = [IO.File]::ReadAllText("$tmp\beta7_en.json", [Text.UTF8Encoding]::new($false)) | ConvertFrom-Json
$rows = [IO.File]::ReadAllLines("$tmp\beta7_cjk.tsv", [Text.UTF8Encoding]::new($false))
$gPath = 'D:\Projects\Wear bridge\tools\english-migration\glossary_watch.json'
$g = [IO.File]::ReadAllText($gPath, [Text.UTF8Encoding]::new($false)) | ConvertFrom-Json
$added = 0; $noEn = 0; $seenIdx = @{}
foreach ($r in $rows) {
    $cols = $r -split "`t", 3
    $idx = $cols[0]; $raw = $cols[2]
    $prop = $en.PSObject.Properties[$idx]
    if (-not $prop) { continue }
    $seenIdx[$idx] = $true
    $dec = Unesc $raw
    if ($g.strings.PSObject.Properties.Name -contains $dec) { continue }
    $g.strings | Add-Member -NotePropertyName $dec -NotePropertyValue ([string]$prop.Value)
    $added++
}
foreach ($p in $en.PSObject.Properties) { if (-not $seenIdx.ContainsKey($p.Name)) { $noEn++ ; Write-Host "UNUSED index $($p.Name)" } }
$g | ConvertTo-Json -Depth 5 | Set-Content $gPath -Encoding UTF8
"added=$added unused=$noEn total=$(@($g.strings.PSObject.Properties).Count)"
