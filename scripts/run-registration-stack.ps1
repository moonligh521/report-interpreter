# 连挂号测试机的 MySQL，库名 report_interpreter。口令只从挂号仓已忽略的本地配置读取，不打印。
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$secretFile = 'd:\vita\bahealth\registration-assistant\config\application-local.yml'
if (-not (Test-Path $secretFile)) {
    Write-Error "找不到挂号本地配置"
    exit 1
}
$localOverride = Join-Path $repo 'config\application-local.yml'
if (Test-Path $localOverride) {
    Write-Error "本服务 config/application-local.yml 会盖过脚本注入的库地址"
    exit 1
}

$section = ''
$url = $null
$user = $null
$pass = $null
foreach ($raw in Get-Content -Path $secretFile) {
    $line = $raw.TrimEnd()
    if ($line -match '^\s*#' -or $line.Trim() -eq '') { continue }
    if ($line -match '^\S') { $section = '' }
    if ($line -match '^\s{2}([A-Za-z0-9_-]+):\s*$') {
        $section = $Matches[1]
        continue
    }
    if ($line -match '^\s{4}url:\s*(.+)$' -and $section -eq 'datasource') {
        $url = $Matches[1].Trim().Trim('"').Trim("'")
    }
    if ($line -match '^\s{4}username:\s*(.+)$' -and $section -eq 'datasource') {
        $user = $Matches[1].Trim().Trim('"').Trim("'")
    }
    if ($line -match '^\s{4}password:\s*(.*)$' -and $section -eq 'datasource') {
        $pass = $Matches[1].Trim().Trim('"').Trim("'")
    }
}
if (-not $url -or -not $user -or $null -eq $pass) {
    Write-Error "本地配置里缺少数据源"
    exit 1
}
if ($url -notmatch '^(jdbc:mysql://[^/]+)/[^?]+\?(.*)$') {
    Write-Error "数据源地址不是预期的 MySQL 形式"
    exit 1
}
$adminUrl = "$($Matches[1])/?$($Matches[2])"
$dbUrl = "$($Matches[1])/report_interpreter?$($Matches[2])"

$repoRoot = if (Test-Path 'D:\APP\Maven\maven\repositorymaven') {
    'D:\APP\Maven\maven\repositorymaven'
} else {
    Join-Path $env:USERPROFILE '.m2\repository'
}
$jar = Get-ChildItem -Path (Join-Path $repoRoot 'com\mysql\mysql-connector-j') -Recurse -Filter 'mysql-connector-j-*.jar' |
    Where-Object { $_.Name -notmatch 'sources|javadoc' } |
    Sort-Object FullName -Descending |
    Select-Object -First 1
if (-not $jar) {
    Write-Error "找不到 mysql-connector-j"
    exit 1
}

$work = Join-Path $env:TEMP 'report-interpreter-stack'
New-Item -ItemType Directory -Force -Path $work | Out-Null
@'
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
public class CreateReportDb {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("STACK_ADMIN_URL");
        String user = System.getenv("STACK_DB_USER");
        String pass = System.getenv("STACK_DB_PASSWORD");
        try (Connection c = DriverManager.getConnection(url, user, pass);
             Statement s = c.createStatement()) {
            s.execute("CREATE DATABASE IF NOT EXISTS report_interpreter CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
    }
}
'@ | Set-Content -Path (Join-Path $work 'CreateReportDb.java') -Encoding ASCII
if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = 'C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1'
}
$javac = Join-Path $env:JAVA_HOME 'bin\javac.exe'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
& $javac -encoding UTF-8 (Join-Path $work 'CreateReportDb.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$env:STACK_ADMIN_URL = $adminUrl
$env:STACK_DB_USER = $user
$env:STACK_DB_PASSWORD = $pass
& $java -cp "$work;$($jar.FullName)" CreateReportDb
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Remove-Item Env:STACK_ADMIN_URL -ErrorAction SilentlyContinue

$env:STACK_JDBC_URL = $dbUrl
$env:REPORT_STACK = '1'
Write-Output "database report_interpreter ready"
Push-Location $repo
try {
    & mvn -pl report-interpreter-service -am test "-Dtest=RegistrationStackIT,RegistrationStackFullIT,RegistrationStackStrictIT,RegistrationStackRound1IT" "-Dsurefire.failIfNoSpecifiedTests=false"
    exit $LASTEXITCODE
} finally {
    Pop-Location
    Remove-Item Env:STACK_JDBC_URL, Env:STACK_DB_USER, Env:STACK_DB_PASSWORD, Env:REPORT_STACK -ErrorAction SilentlyContinue
}
