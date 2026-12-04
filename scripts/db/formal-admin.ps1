# Formal DB pre-launch helper: clean V8 staging seed and/or create a BCrypt admin.
# PREPARED ONLY - do not run before the approved launch window. No password is stored.
# Usage examples (PowerShell):
#   .\formal-admin.ps1 -Mode cleanup -BackupFile D:\backups\formal-before.sql -ConfirmFormal
#   .\formal-admin.ps1 -Mode create  -AdminUserNo U1001 -AdminLogin opsadmin -BackupFile D:\backups\formal-before.sql -ConfirmFormal
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidateSet('cleanup', 'create')][string]$Mode,
    [string]$DbHost = '127.0.0.1',
    [int]$Port = 3306,
    [string]$DbUser = 'root',
    [string]$Schema = 'mili_pay_platform',
    [string]$AdminUserNo = 'U1001',
    [string]$AdminLogin = 'opsadmin',
    [Parameter(Mandatory = $true)][string]$BackupFile,
    [string]$Mysql = 'mysql.exe',
    [string]$Mysqldump = 'mysqldump.exe',
    [switch]$ConfirmFormal
)

$ErrorActionPreference = 'Stop'
if (-not $ConfirmFormal) {
    throw 'Refusing to run: pass -ConfirmFormal after the launch window is approved.'
}
if ([string]::IsNullOrWhiteSpace($BackupFile)) {
    throw 'BackupFile is required.'
}

$secure = Read-Host "MySQL password for $DbUser@$DbHost`:$Port" -AsSecureString
$plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
    [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
$env:MYSQL_PWD = $plain

function Invoke-Sql([string]$sql) {
    & $Mysql --host=$DbHost --port=$Port --user=$DbUser --default-character-set=utf8mb4 --database=$Schema --execute=$sql
    if ($LASTEXITCODE -ne 0) { throw "mysql failed: $LASTEXITCODE" }
}

function Invoke-SqlFile([string]$path) {
    Get-Content -LiteralPath $path -Raw -Encoding UTF8 | & $Mysql --host=$DbHost --port=$Port --user=$DbUser --default-character-set=utf8mb4 --database=$Schema
    if ($LASTEXITCODE -ne 0) { throw "mysql file failed: $LASTEXITCODE ($path)" }
}

try {
    Write-Host "== Preflight: $DbHost`:$Port / $Schema"
    Invoke-Sql "SELECT DATABASE() db, @@port port, @@version version; SELECT COUNT(*) seed_rows FROM sys_user WHERE tenant_id='0' AND user_no='U0001';"

    Write-Host "== Backup to $BackupFile"
    $backupDir = Split-Path -Parent $BackupFile
    if ($backupDir -and -not (Test-Path -LiteralPath $backupDir)) { New-Item -ItemType Directory -Force -Path $backupDir | Out-Null }
    & $Mysqldump --host=$DbHost --port=$Port --user=$DbUser --single-transaction --routines --events --databases $Schema > $BackupFile
    if ($LASTEXITCODE -ne 0) { throw "mysqldump failed: $LASTEXITCODE" }
    Write-Host ("Backup size: {0} bytes" -f (Get-Item -LiteralPath $BackupFile).Length)

    if ($Mode -eq 'cleanup') {
        Write-Host '== Cleanup staging seed (idempotent)'
        $sqlPath = Join-Path $PSScriptRoot 'cleanup_staging_seed.sql'
        Invoke-SqlFile $sqlPath
        Write-Host 'Cleanup done. Verify seed_rows=0 above.'
    }

    if ($Mode -eq 'create') {
        Write-Host '== Create formal admin (BCrypt)'
        if ($AdminLogin -notmatch '^[A-Za-z0-9_.-]{3,64}$') { throw 'AdminLogin format invalid.' }
        if ($AdminUserNo -notmatch '^[A-Za-z0-9_-]{1,32}$') { throw 'AdminUserNo format invalid.' }
        $exists = & $Mysql --host=$DbHost --port=$Port --user=$DbUser --database=$Schema --batch --skip-column-names --execute="SELECT COUNT(*) FROM sys_user WHERE tenant_id='0' AND (user_no='$AdminUserNo' OR login_name='$AdminLogin')"
        if ([int]$exists -gt 0) { throw 'Admin user_no/login already exists; refusing to overwrite.' }

        $newSecure = Read-Host 'New formal admin password (>=12 chars, input hidden)' -AsSecureString
        $newPlain = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
            [Runtime.InteropServices.Marshal]::SecureStringToBSTR($newSecure))
        if ($newPlain.Length -lt 12) { throw 'Password must be at least 12 characters.' }

        $jar = Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.m2\repository\org\springframework\security\spring-security-crypto') -Recurse -Filter '*.jar' -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if (-not $jar) { throw 'spring-security-crypto jar not found in local Maven repo.' }

        $env:NEW_ADMIN_PASSWORD = $newPlain
        $jshellInput = @'
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
System.out.println("{bcrypt}" + new BCryptPasswordEncoder(12).encode(System.getenv("NEW_ADMIN_PASSWORD")));
/exit
'@
        $hash = ($jshellInput | & jshell --class-path $jar.FullName -q 2>$null) |
            Where-Object { $_ -like '{bcrypt}*' } | Select-Object -Last 1
        if (-not $hash) { throw 'Failed to generate BCrypt hash.' }

        $template = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'create_formal_admin.sql.template') -Raw -Encoding UTF8
        $sql = $template.Replace('__ADMIN_USER_NO__', $AdminUserNo)
            .Replace('__ADMIN_LOGIN__', $AdminLogin)
            .Replace('__BCRYPT_HASH__', $hash)
        $tmp = [IO.Path]::Combine([IO.Path]::GetTempPath(), ('formal-admin-' + [guid]::NewGuid().ToString('N') + '.sql'))
        try {
            [IO.File]::WriteAllText($tmp, $sql, (New-Object Text.UTF8Encoding($false)))
            Invoke-SqlFile $tmp
        } finally {
            Remove-Item -LiteralPath $tmp -Force -ErrorAction SilentlyContinue
        }
        Write-Host 'Formal admin created with pwd_must_change=1; first login must change password.'
    }
} finally {
    $env:MYSQL_PWD = $null
    $env:NEW_ADMIN_PASSWORD = $null
    Remove-Variable plain, newPlain -ErrorAction SilentlyContinue
}
