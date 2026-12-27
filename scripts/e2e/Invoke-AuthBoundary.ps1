param(
    [string]$BaseUrl = 'http://127.0.0.1:8080/api/v1',
    [string]$AdminUsername,
    [string]$AdminPassword
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$script:Passed = 0
$script:Failed = 0

function Convert-SecureStringToPlainText {
    param([System.Security.SecureString]$SecureValue)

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

function New-TestPassword {
    return 'E2e!' + [Guid]::NewGuid().ToString('N') + '9z'
}

function Invoke-Api {
    param(
        [Parameter(Mandatory)]
        [ValidateSet('GET', 'POST', 'PATCH', 'PUT')]
        [string]$Method,

        [Parameter(Mandatory)]
        [string]$Path,

        [string]$Token,

        [string]$AuthorizationHeader,

        [object]$Body
    )

    $responseFile = [System.IO.Path]::GetTempFileName()
    $bodyFile = $null

    try {
        $arguments = @(
            '--silent',
            '--show-error',
            '--output', $responseFile,
            '--write-out', '%{http_code}',
            '--max-time', '30',
            '--request', $Method
        )

        if (-not [string]::IsNullOrWhiteSpace($AuthorizationHeader)) {
            $arguments += @(
                '--header',
                "Authorization: $AuthorizationHeader"
            )
        }
        elseif (-not [string]::IsNullOrWhiteSpace($Token)) {
            $arguments += @(
                '--header',
                "Authorization: Bearer $Token"
            )
        }

        if ($null -ne $Body) {
            $bodyFile = [System.IO.Path]::GetTempFileName()

            $json = ConvertTo-Json `
                -InputObject $Body `
                -Depth 20 `
                -Compress

            [System.IO.File]::WriteAllText(
                $bodyFile,
                $json,
                [System.Text.UTF8Encoding]::new($false)
            )

            $arguments += @(
                '--header',
                'Content-Type: application/json',
                '--data-binary',
                "@$bodyFile"
            )
        }

        $arguments += ($BaseUrl.TrimEnd('/') + $Path)

        $statusText = (
            & curl.exe @arguments 2>&1 | Out-String
        ).Trim()

        if ($LASTEXITCODE -ne 0) {
            throw "curl 请求失败：$Method $Path - $statusText"
        }

        $status = 0

        if (-not [int]::TryParse(
            $statusText,
            [ref]$status
        )) {
            throw "无法解析 HTTP 状态码：$statusText"
        }

        $content = [System.IO.File]::ReadAllText(
            $responseFile,
            [System.Text.Encoding]::UTF8
        )

        $payload = $null

        if (-not [string]::IsNullOrWhiteSpace($content)) {
            try {
                $payload = $content | ConvertFrom-Json
            }
            catch {
                throw "接口返回的不是有效 JSON：$Path"
            }
        }

        return [PSCustomObject]@{
            Status = $status
            Raw = $payload
            Data = if ($null -ne $payload) {
                $payload.data
            }
            else {
                $null
            }
        }
    }
    finally {
        Remove-Item $responseFile -Force -ErrorAction SilentlyContinue

        if ($null -ne $bodyFile) {
            Remove-Item $bodyFile -Force -ErrorAction SilentlyContinue
        }
    }
}

function Assert-Status {
    param(
        [string]$Name,
        [object]$Result,
        [int]$Expected
    )

    if ($Result.Status -ne $Expected) {
        $detail = ''

        if ($null -ne $Result.Raw) {
            $detail = ConvertTo-Json `
                -InputObject $Result.Raw `
                -Depth 8 `
                -Compress
        }

        $script:Failed++

        throw (
            "[FAIL] $Name：期望 HTTP $Expected，" +
            "实际 HTTP $($Result.Status)。$detail"
        )
    }

    $script:Passed++

    Write-Host (
        "[PASS] $Name -> HTTP $Expected"
    ) -ForegroundColor Green
}

function Get-LoginToken {
    param(
        [string]$Username,
        [string]$Password
    )

    $result = Invoke-Api `
        -Method POST `
        -Path '/auth/login' `
        -Body @{
            username = $Username
            password = $Password
        }

    Assert-Status "登录：$Username" $result 200

    if ([string]::IsNullOrWhiteSpace(
        $result.Data.accessToken
    )) {
        throw "登录响应没有 accessToken：$Username"
    }

    return [string]$result.Data.accessToken
}

function Ensure-ActiveHostVersion {
    param([string]$AdminToken)

    Write-Host ''
    Write-Host '检查 ACTIVE 宿主版本种子数据...' `
        -ForegroundColor Cyan

    $result = Invoke-Api `
        -Method GET `
        -Path '/admin/dsh-versions' `
        -Token $AdminToken

    Assert-Status '管理员查询全部宿主版本' $result 200

    $activeVersion = @($result.Data) |
        Where-Object {
            $_.status -eq 'ACTIVE'
        } |
        Select-Object -First 1

    if ($null -ne $activeVersion) {
        Write-Host (
            "复用已有 ACTIVE 宿主版本：" +
            "$($activeVersion.version)"
        ) -ForegroundColor Green

        return $activeVersion
    }

    $stamp = Get-Date -Format 'yyyyMMddHHmmss'

    $version = "99.0.0-e2e-$stamp"

    $seed = Invoke-Api `
        -Method POST `
        -Path '/admin/dsh-versions' `
        -Token $AdminToken `
        -Body @{
            version = $version
            channel = 'STABLE'
            releaseDate = (Get-Date -Format 'yyyy-MM-dd')
            sourceUrl = 'https://example.com/e2e-host-version'
        }

    Assert-Status '自动创建 ACTIVE 宿主版本' $seed 200

    if ($seed.Data.status -ne 'ACTIVE') {
        throw '宿主版本创建成功，但状态不是 ACTIVE。'
    }

    Write-Host (
        "已创建宿主版本：$($seed.Data.version)"
    ) -ForegroundColor Green

    return $seed.Data
}

function New-Publisher {
    param(
        [string]$AdminToken
    )

    $username = (
        'e2e.auth.' + (Get-Date -Format 'yyyyMMddHHmmss') +
        '.' + (Get-Random -Minimum 1000 -Maximum 9999)
    )

    $password = New-TestPassword

    $result = Invoke-Api `
        -Method POST `
        -Path '/admin/users' `
        -Token $AdminToken `
        -Body @{
            username = $username
            password = $password
            displayName = 'E2E Auth Boundary Publisher'
            role = 'PUBLISHER'
        }

    Assert-Status '管理员创建测试发布者' $result 200

    if ($null -eq $result.Data.id) {
        throw '创建发布者后没有返回用户 ID。'
    }

    return [PSCustomObject]@{
        Id = [long]$result.Data.id
        Username = $username
        Password = $password
    }
}

$adminPasswordLocal = $AdminPassword
$publisherPassword = $null
$newPublisherPassword = $null

$adminToken = $null
$publisherToken = $null
$newPublisherToken = $null

try {
    Write-Host ''
    Write-Host '========================================'
    Write-Host 'DSH 20.1-B 认证与权限边界专项'
    Write-Host '========================================'
    Write-Host "API：$BaseUrl"

    if ([string]::IsNullOrWhiteSpace($AdminUsername)) {
        $AdminUsername = Read-Host '请输入 E2E 管理员用户名'
    }

    if ([string]::IsNullOrWhiteSpace($adminPasswordLocal)) {
        $secure = Read-Host '请输入 E2E 管理员密码' -AsSecureString
        $adminPasswordLocal = Convert-SecureStringToPlainText $secure
    }

    # --------------------------------------------------
    # 1. 公开接口匿名访问
    # --------------------------------------------------

    $stats = Invoke-Api `
        -Method GET `
        -Path '/stats/overview'

    Assert-Status '匿名访问公开统计接口' $stats 200

    $plugins = Invoke-Api `
        -Method GET `
        -Path '/plugins?page=0&size=5'

    Assert-Status '匿名访问公开插件目录' $plugins 200

    $hosts = Invoke-Api `
        -Method GET `
        -Path '/dsh-versions'

    Assert-Status '匿名访问公开宿主版本' $hosts 200

    # --------------------------------------------------
    # 2. 缺失、错误、篡改 JWT
    # --------------------------------------------------

    $missingAdmin = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview'

    Assert-Status '缺失 JWT 访问管理员接口' $missingAdmin 401

    $missingPublisher = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins'

    Assert-Status '缺失 JWT 访问发布者接口' $missingPublisher 401

    $wrongScheme = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview' `
        -AuthorizationHeader 'Basic invalid-credentials'

    Assert-Status '错误认证方案被拒绝' $wrongScheme 401

    $wrongToken = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview' `
        -AuthorizationHeader 'Bearer invalid.jwt.token'

    Assert-Status '错误 JWT 被拒绝' $wrongToken 401

    # --------------------------------------------------
    # 3. 管理员登录及宿主版本自动种子
    # --------------------------------------------------

    $adminToken = Get-LoginToken `
        $AdminUsername `
        $adminPasswordLocal

    $hostVersion = Ensure-ActiveHostVersion $adminToken

    # --------------------------------------------------
    # 4. 创建发布者并登录
    # --------------------------------------------------

    $publisher = New-Publisher $adminToken

    $publisherPassword = $publisher.Password

    $publisherToken = Get-LoginToken `
        $publisher.Username `
        $publisher.Password

    # --------------------------------------------------
    # 5. 双向角色隔离
    # --------------------------------------------------

    $publisherAdmin = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview' `
        -Token $publisherToken

    Assert-Status 'PUBLISHER 访问 ADMIN 接口' $publisherAdmin 403

    $adminPublisher = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $adminToken

    Assert-Status 'ADMIN 访问 PUBLISHER 专属接口' $adminPublisher 403

    $publisherWorkspace = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherToken

    Assert-Status 'PUBLISHER 访问本人工作台' $publisherWorkspace 200

    # --------------------------------------------------
    # 6. 篡改 JWT
    # --------------------------------------------------

    $tamperedToken = $publisherToken + 'tampered'

    $tampered = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $tamperedToken

    Assert-Status '篡改 JWT 签名后拒绝访问' $tampered 401

    # --------------------------------------------------
    # 7. 重置密码使旧 JWT 失效
    # --------------------------------------------------

    $newPublisherPassword = New-TestPassword

    $reset = Invoke-Api `
        -Method POST `
        -Path "/admin/users/$($publisher.Id)/reset-password" `
        -Token $adminToken `
        -Body @{
            newPassword = $newPublisherPassword
        }

    Assert-Status '管理员重置发布者密码' $reset 200

    $oldTokenAfterReset = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherToken

    Assert-Status '密码重置后旧 JWT 失效' $oldTokenAfterReset 401

    $newPublisherToken = Get-LoginToken `
        $publisher.Username `
        $newPublisherPassword

    $newTokenWorks = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $newPublisherToken

    Assert-Status '新密码登录后 JWT 有效' $newTokenWorks 200

    # --------------------------------------------------
    # 8. 禁用账号使旧 JWT 失效
    # --------------------------------------------------

    $disable = Invoke-Api `
        -Method PATCH `
        -Path "/admin/users/$($publisher.Id)/status" `
        -Token $adminToken `
        -Body @{
            status = 'DISABLED'
        }

    Assert-Status '管理员禁用发布者账号' $disable 200

    $disabledToken = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $newPublisherToken

    Assert-Status '禁用账号后旧 JWT 失效' $disabledToken 401

    # 禁用账号后，密码正确也不能登录。
    $disabledLogin = Invoke-Api `
        -Method POST `
        -Path '/auth/login' `
        -Body @{
            username = $publisher.Username
            password = $newPublisherPassword
        }

    Assert-Status '禁用账号无法重新登录' $disabledLogin 401

    # --------------------------------------------------
    # 9. 汇总
    # --------------------------------------------------

    Write-Host ''
    Write-Host '========================================'
    Write-Host '20.1-B 认证专项测试完成'
    Write-Host "PASS：$script:Passed"
    Write-Host "FAIL：$script:Failed"
    Write-Host '========================================'

    Write-Host "测试发布者：$($publisher.Username)"
    Write-Host "宿主版本：$($hostVersion.version)"
    Write-Host '测试账号状态：DISABLED'

    Write-Host ''
    Write-Host '注意：测试账号及宿主版本保留在 E2E 数据库中。'
    Write-Host '建议测试完成后删除整个隔离数据库。'

    if ($script:Failed -gt 0) {
        throw '20.1-B 存在失败项目。'
    }
}
catch {
    Write-Host ''
    Write-Host '[FAIL] 20.1-B 认证专项失败' `
        -ForegroundColor Red

    Write-Host $_.Exception.Message -ForegroundColor Red

    throw
}
finally {
    $adminPasswordLocal = $null
    $publisherPassword = $null
    $newPublisherPassword = $null

    $adminToken = $null
    $publisherToken = $null
    $newPublisherToken = $null
}
