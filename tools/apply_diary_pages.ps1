# 将 tools/diary_pages_3_10.txt 中的日记 3-10 页内容批量写入四个语言文件。
# 用法: powershell -ExecutionPolicy Bypass -File tools/apply_diary_pages.ps1
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$map = @{}
foreach ($line in [System.IO.File]::ReadAllLines("$root/tools/diary_pages_3_10.txt", [System.Text.Encoding]::UTF8)) {
    if ($line.Trim() -eq "") { continue }
    $parts = $line -split '\|', 4
    if ($parts.Count -ne 4) { throw "bad line: $line" }
    $key = "book.endbound_ember.sorceress_diary.$($parts[1]).$($parts[2])"
    $map["$($parts[0])|$key"] = $parts[3]
}
$targets = @{
    "zh_cn" = "zh_cn"; "zh_tw" = "zh_tw"; "zh_hk" = "zh_tw"; "en_us" = "en_us"
}
foreach ($lang in $targets.Keys) {
    $src = $targets[$lang]
    $file = "$root/src/main/resources/assets/endbound_ember/lang/$lang.json"
    $raw = [System.IO.File]::ReadAllText($file, [System.Text.Encoding]::UTF8)
    $replaced = 0
    $new = [regex]::Replace($raw, '"book\.endbound_ember\.sorceress_diary\.(\d+)\.([3-9]|10)":\s*"([^"]*)"', {
        param($m)
        $key = "book.endbound_ember.sorceress_diary.$($m.Groups[1].Value).$($m.Groups[2].Value)"
        $lookup = "$src|$key"
        if ($map.ContainsKey($lookup)) {
            $script:replaced++
            return '"' + $key + '": "' + $map[$lookup] + '"'
        }
        return $m.Value
    })
    [System.IO.File]::WriteAllText($file, $new, (New-Object System.Text.UTF8Encoding($false)))
    Write-Output "$lang replaced: $replaced"
}
