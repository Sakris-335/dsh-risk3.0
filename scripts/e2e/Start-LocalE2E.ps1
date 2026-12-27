# scripts/e2e/Start-LocalE2E.ps1

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Set-Location $repoRoot

function Convert-SecureStringToPlainText {
    param(
        [Parameter(Mandatory)]
        [System.Security.SecureString]$SecureValue
    )

    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(
        $SecureValue
    )

    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    }
}

function Read-ValidatedPassword {
    param(
        [string]$Prompt
    )

    $secure = Read-Host $Prompt -AsSecureString
    $plain = Convert-SecureStringToPlainText $secure

    if (
        $plain.Length -lt 12 -or
        $plain.Length -gt 72 -or
        $plain -notmatch '[A-Z]' -or
        $plain -notmatch '[a-z]' -or
        $plain -notmatch '[0-9]' -or
        $plain -notmatch '[^A-Za-z0-9]'
    ) {
        $plain = $null
        throw '密码必须为 12-72 个字符，并包含大小写字母、数字和特殊字符。'
    }

    return $plain
}

$environmentNames = @(
    'SPRING_DATASOURCE_URL',
    'SPRING_DATASOURCE_USERNAME',
    'SPRING_DATASOURCE_PASSWORD',
    'SPRING_JPA_HIBERNATE_DDL_AUTO',
    'SPRING_JPA_OPEN_IN_VIEW',
    'SERVER_PORT',
    'DSH_ADMIN_BOOTSTRAP_ENABLED',
    'DSH_ADMIN_BOOTSTRAP_USERNAME',
    'DSH_ADMIN_BOOTSTRAP_PASSWORD',
    'DSHR_SECURITY_JWT_SECRET_BASE64',
    'DSHR_SECURITY_JWT_EXPIRATION_MS'
)

$oldEnvironment = @{}

foreach ($name in $environmentNames) {
    $oldEnvironment[$name] = [Environment]::GetEnvironmentVariable(
        $name,
        'Process'
    )
}

$oldMavenOpts = $env:MAVEN_OPTS

$dbPassword = $null
$adminPassword = $null

try {
    Write-Host ''
    Write-Host '=== DSH 本地 E2E 环境初始化 ===' -ForegroundColor Cyan

    $dbUsername = Read-Host '请输入本机 MySQL 测试账号'
    if ([string]::IsNullOrWhiteSpace($dbUsername)) {
        throw 'MySQL 用户名不能为空。'
    }

    $dbPassword = Read-ValidatedPassword '请输入 MySQL 测试数据库密码'

    $adminUsername = Read-Host '请输入本轮测试管理员用户名（建议 dsh-e2e-admin）'

    if ($adminUsername -notmatch '^[A-Za-z0-9._-]{3,50}$') {
        throw '管理员用户名格式不正确。'
    }

    $adminPassword = Read-ValidatedPassword '请输入初始管理员密码'

    $env:SPRING_DATASOURCE_URL = (
        'jdbc:mysql://127.0.0.1:3306/dsh_risk3_e2e' +
        '?useUnicode=true&characterEncoding=utf8' +
        '&useSSL=false&serverTimezone=Asia/Shanghai' +
        '&allowPublicKeyRetrieval=true'
    )

    $env:SPRING_DATASOURCE_USERNAME = $dbUsername
    $env:SPRING_DATASOURCE_PASSWORD = $dbPassword

    # 仅允许在上面固定的独立 E2E 数据库中使用。
    $env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'update'
    $env:SPRING_JPA_OPEN_IN_VIEW = 'false'

    $env:SERVER_PORT = '8080'

    $env:DSH_ADMIN_BOOTSTRAP_ENABLED = 'true'
    $env:DSH_ADMIN_BOOTSTRAP_USERNAME = $adminUsername
    $env:DSH_ADMIN_BOOTSTRAP_PASSWORD = $adminPassword

    # 生成随机的临时 JWT 密钥，不使用仓库中的固定示例密钥。
    $randomBytes = New-Object byte[] 32
    ([Security.Cryptography.RandomNumberGenerator]::Create()).GetBytes($randomBytes)

    $env:DSHR_SECURITY_JWT_SECRET_BASE64 = (
        [Convert]::ToBase64String($randomBytes)
    )

    # 正常联调使用 1 小时有效期。
    $env:DSHR_SECURITY_JWT_EXPIRATION_MS = '3600000'

    $env:MAVEN_OPTS = '-Xmx256m'

    $dbPassword = $null
    $adminPassword = $null
    $randomBytes = $null

    Write-Host ''
    Write-Host '数据库：dsh_risk3_e2e'
    Write-Host "管理员：$adminUsername"
    Write-Host 'JWT：临时随机密钥'
    Write-Host 'DDL：update（仅本地 E2E 数据库）'
    Write-Host ''
    Write-Host '正在启动 Spring Boot，首次启动可能需要初始化数据库……' -ForegroundColor Yellow
    Write-Host '按 Ctrl+C 停止服务。' -ForegroundColor Yellow
    Write-Host ''

    mvn -o -B `
        '-Dspring-boot.run.jvmArguments=-Xmx512m -XX:+UseSerialGC' `
        spring-boot:run

    if ($LASTEXITCODE -ne 0) {
        throw "Spring Boot 启动或运行失败，退出码：$LASTEXITCODE"
    }
}
finally {
    foreach ($name in $environmentNames) {
        [Environment]::SetEnvironmentVariable(
            $name,
            $oldEnvironment[$name],
            'Process'
        )
    }

    if ($null -eq $oldMavenOpts) {
        Remove-Item Env:MAVEN_OPTS -ErrorAction SilentlyContinue
    }
    else {
        $env:MAVEN_OPTS = $oldMavenOpts
    }

    $dbPassword = $null
    $adminPassword = $null
}
