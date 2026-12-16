# verify-doc-baseline.ps1
# 校验「开发文档-分层版」52 份 Markdown + ADR-0005 共 53 份与 docs/registry/documents.json 的 SHA-256 基线是否一致。
#
# 用法：
#   pwsh scripts/verify-doc-baseline.ps1            # 校验，输出逐条结果
#   pwsh scripts/verify-doc-baseline.ps1 -Quiet     # 只输出汇总
#   pwsh scripts/verify-doc-baseline.ps1 -Rebuild   # 重建基线（改文档后执行，需人工确认）
#
# 退出码：0 = 全部一致；1 = 有差异或缺失；2 = 基线与实际文件数不一致。

[CmdletBinding()]
param(
    [string]$Root,
    [switch]$Quiet,
    [switch]$Rebuild
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($Root)) {
    # 脚本位于 <root>/scripts；不用 $PSScriptRoot，保证直接 -File/-Quiet 调用也能推导。
    $scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
    $Root = Split-Path -Parent $scriptDir
}
$docRoot = Join-Path $Root '开发文档-分层版'
$registry = Join-Path $Root 'docs/registry/documents.json'

if (-not (Test-Path -LiteralPath $docRoot)) { throw "文档目录不存在：$docRoot" }

$files = Get-ChildItem -LiteralPath $docRoot -Recurse -Filter *.md -Force |
    Where-Object { $_.Name -notlike '*.bak*' -and $_.FullName -notmatch '[\\/]\.bak' } |
    Sort-Object FullName

function Get-DocId([string]$rel, [string]$name) {
    if ($name -eq 'README') { return 'DOC-README' }
    if ($name -eq '产品业务功能需求') { return 'DOC-PRD' }
    if ($name -like '07-*') { return 'DOC-' + $name.Substring(0, 5) }
    return 'DOC-' + $name.Split('-')[0]
}

function Get-Level([string]$rel) {
    if ($rel -notmatch '\\') { return 'root' }
    if ($rel -like '01-*') { return 'business' }
    return 'technical'
}

function Get-NormalizedText([string]$path) {
    $text = [System.IO.File]::ReadAllText($path, [System.Text.Encoding]::UTF8)
    return ($text -replace "`r`n", "`n")
}

function Get-NormalizedHash([string]$path) {
    $bytes = [System.Text.Encoding]::UTF8.GetBytes((Get-NormalizedText $path))
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        return ([System.BitConverter]::ToString($sha.ComputeHash($bytes)) -replace '-', '').ToLower()
    } finally {
        $sha.Dispose()
    }
}

function Get-NormalizedLines([string]$path) {
    $normalized = (Get-NormalizedText $path).TrimEnd("`n")
    if ([string]::IsNullOrEmpty($normalized)) { return 0 }
    return ($normalized -split "`n").Count
}

$actual = foreach ($f in $files) {
    $rel = $f.FullName.Substring($docRoot.Length + 1)
    [pscustomobject]@{
        doc_id            = Get-DocId $rel ([System.IO.Path]::GetFileNameWithoutExtension($f.Name))
        path              = ($rel -replace '\\', '/')
        level             = Get-Level $rel
        sha256            = (Get-NormalizedHash $f.FullName)
        lines             = (Get-NormalizedLines $f.FullName)
        status            = 'active'
        changed_this_round = $false
    }
}

# N3-P2-2（用户决定 include_in_registry）：只纳入 ADR-0005，不扩大其他 ADR。
$adrRel = 'docs/adr/ADR-0005-cost-amount-and-version-check.md'
$adrPath = Join-Path $Root $adrRel
if (Test-Path -LiteralPath $adrPath) {
    $adrFile = Get-Item -LiteralPath $adrPath
    $actual += [pscustomobject]@{
        doc_id            = 'ADR-0005'
        path              = $adrRel
        level             = 'adr'
        sha256            = (Get-NormalizedHash $adrFile.FullName)
        lines             = (Get-NormalizedLines $adrFile.FullName)
        status            = 'active'
        changed_this_round = $false
    }
}
$actual = @($actual)

if ($Rebuild) {
    # 重建即新一轮基线：清空陈旧 changed_this_round 标记，避免 DOC-25 等旧标记残留。
    foreach ($d in $actual) { $d.changed_this_round = $false }
    $obj = [pscustomobject]@{
        schema_version = '1.0'
        generated_at   = (Get-Date).ToString('yyyy-MM-ddTHH:mm:sszzz')
        root           = '开发文档-分层版'
        algorithm      = 'SHA-256'
        count          = $actual.Count
        changed_count  = @($actual | Where-Object changed_this_round).Count
        docs           = $actual
    }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $registry) | Out-Null
    [System.IO.File]::WriteAllText($registry, ($obj | ConvertTo-Json -Depth 5),
        (New-Object System.Text.UTF8Encoding($false)))
    Write-Output "REBUILT $($actual.Count) docs -> $registry"
    exit 0
}

if (-not (Test-Path -LiteralPath $registry)) {
    Write-Output "FAIL 基线文件缺失：$registry"
    exit 1
}

$baseline = (Get-Content -LiteralPath $registry -Raw -Encoding UTF8 | ConvertFrom-Json)
$expected = @($baseline.docs)

if ($expected.Count -ne $actual.Count) {
    Write-Output ("FAIL 文件数不一致：基线 {0}，实际 {1}" -f $expected.Count, $actual.Count)
    exit 2
}

$pass = 0
$fail = 0
foreach ($a in $actual) {
    $e = $expected | Where-Object { $_.path -eq $a.path } | Select-Object -First 1
    if (-not $e) {
        if (-not $Quiet) { Write-Output ("MISSING  {0}  基线中无此文件" -f $a.path) }
        $fail++
        continue
    }
    $ok = ($e.sha256 -eq $a.sha256) -and ($e.doc_id -eq $a.doc_id) -and ([int]$e.lines -eq [int]$a.lines)
    if ($ok) {
        $pass++
        if (-not $Quiet) { Write-Output ("PASS     {0}" -f $a.path) }
    } else {
        $fail++
        if (-not $Quiet) {
            Write-Output ("MISMATCH {0}  基线 {1} / 实际 {2}" -f $a.path, $e.sha256.Substring(0, 12), $a.sha256.Substring(0, 12))
        }
    }
}

foreach ($e in $expected) {
    if (-not ($actual | Where-Object { $_.path -eq $e.path })) {
        if (-not $Quiet) { Write-Output ("EXTRA    {0}  文件已不存在" -f $e.path) }
        $fail++
    }
}

if ($fail -eq 0) {
    Write-Output ("PASS {0}/{0}" -f $pass)
    exit 0
}

Write-Output ("FAIL {0}/{1}（不一致 {2}）" -f $pass, $actual.Count, $fail)
exit 1
