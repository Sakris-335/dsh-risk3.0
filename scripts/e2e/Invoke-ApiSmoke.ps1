# scripts/e2e/Invoke-ApiSmoke.ps1

param(
    [string]$BaseUrl = 'http://127.0.0.1:8080/api/v1',
    [int]$AnalysisTimeoutSeconds = 180,
    [string]$AdminUsername = '',
    [string]$AdminPassword = ''
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Convert-SecureStringToPlainText {
    param(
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

function New-TestPassword {
    return 'E2E!' + [Guid]::NewGuid().ToString('N') + 'aA1'
}

function Invoke-Api {
    param(
        [Parameter(Mandatory)]
        [ValidateSet('GET', 'POST', 'PATCH', 'PUT')]
        [string]$Method,
        [Parameter(Mandatory)]
        [string]$Path,
        [string]$Token,
        [object]$Body,
        [string]$FilePath
    )

    $responseFile = [System.IO.Path]::GetTempFileName()
    $bodyFile = $null

    try {
        $arguments = @(
            '--silent',
            '--show-error',
            '--output', $responseFile,
            '--write-out', '%{http_code}',
            '--max-time', '120',
            '--request', $Method
        )

        if (-not [string]::IsNullOrWhiteSpace($Token)) {
            $arguments += @('--header', "Authorization: Bearer $Token")
        }

        if ($null -ne $Body) {
            $bodyFile = [System.IO.Path]::GetTempFileName()
            $json = ConvertTo-Json -InputObject $Body -Depth 30 -Compress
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

        if (-not [string]::IsNullOrWhiteSpace($FilePath)) {
            if (-not (Test-Path $FilePath)) {
                throw "涓婁紶鏂囦欢涓嶅瓨鍦細$FilePath"
            }

            $resolvedPath = (Resolve-Path $FilePath).Path
            $arguments += @('--form', "file=@$resolvedPath")
        }

        $arguments += ($BaseUrl.TrimEnd('/') + $Path)
        $statusText = (& curl.exe @arguments 2>&1 | Out-String).Trim()

        if ($LASTEXITCODE -ne 0) {
            throw "璇锋眰澶辫触锛?Method $Path - $statusText"
        }

        $status = 0
        if (-not [int]::TryParse($statusText, [ref]$status)) {
            throw "鏃犳硶瑙ｆ瀽 HTTP 鐘舵€佺爜锛?Method $Path - $statusText"
        }

        $content = ''
        if (Test-Path $responseFile) {
            $content = [System.IO.File]::ReadAllText(
                $responseFile,
                [System.Text.Encoding]::UTF8
            )
        }

        $payload = $null
        if (-not [string]::IsNullOrWhiteSpace($content)) {
            try {
                $payload = $content | ConvertFrom-Json
            }
            catch {
                throw "鎺ュ彛杩斿洖鍐呭涓嶆槸鏈夋晥 JSON锛?Path"
            }
        }

        return [PSCustomObject]@{
            Status = $status
            Raw = $payload
            Data = if ($null -ne $payload) { $payload.data } else { $null }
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
            $detail = ConvertTo-Json $Result.Raw -Depth 10 -Compress
        }

        throw "$Name 失败：期望 HTTP $Expected，实际 $($Result.Status)。$detail"
    }

    Write-Host "[PASS] $Name -> HTTP $Expected" -ForegroundColor Green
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

    if ([string]::IsNullOrWhiteSpace($result.Data.accessToken)) {
        throw "登录响应缺少 accessToken：$Username"
    }

    return $result.Data.accessToken
}

function Get-PropertyValue {
    param(
        [object]$Object,
        [string]$Name
    )

    if ($null -eq $Object) {
        return $null
    }

    return $Object.$Name
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$sampleFile = Join-Path $repoRoot 'docs/sample-data/plugins-sample.json'

if (-not (Test-Path $sampleFile)) {
    $sampleFile = Join-Path $repoRoot 'dshr/docs/sample-data/plugins-sample.json'
}

Write-Host ''
Write-Host '=== DSH 20.1-A 真实接口冒烟 ===' -ForegroundColor Cyan
Write-Host "API：$BaseUrl"

$adminUsername = $AdminUsername
$adminPassword = $AdminPassword

if ([string]::IsNullOrWhiteSpace($adminUsername)) {
    $adminUsername = Read-Host '璇疯緭鍏ュ凡鍒濆鍖栫殑绠＄悊鍛樼敤鎴峰悕'
}

if ([string]::IsNullOrWhiteSpace($adminPassword)) {
    $adminSecure = Read-Host '璇疯緭鍏ョ鐞嗗憳瀵嗙爜' -AsSecureString
    $adminPassword = Convert-SecureStringToPlainText $adminSecure
}

$adminToken = $null
$publisherToken = $null
$newPublisherToken = $null

try {
    # --------------------------------------------------------
    # 1. 公开接口
    # --------------------------------------------------------

    $stats = Invoke-Api -Method GET -Path '/stats/overview'
    Assert-Status '公开统计接口' $stats 200

    $plugins = Invoke-Api -Method GET -Path '/plugins?page=0&size=5'
    Assert-Status '公开插件目录' $plugins 200

    $hostVersions = Invoke-Api -Method GET -Path '/dsh-versions'
    Assert-Status '公开宿主版本列表' $hostVersions 200

    # --------------------------------------------------------
    # 2. 未认证访问
    # --------------------------------------------------------

    $anonymousAdmin = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview'

    Assert-Status '匿名访问管理员接口' $anonymousAdmin 401

    $anonymousPublisher = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins'

    Assert-Status '匿名访问发布者接口' $anonymousPublisher 401

    # --------------------------------------------------------
    # 3. 管理员登录
    # --------------------------------------------------------

    $adminToken = Get-LoginToken $adminUsername $adminPassword

    # --------------------------------------------------------
    # 4. 导入项目样例数据
    # --------------------------------------------------------

    $importResult = Invoke-Api `
        -Method POST `
        -Path '/admin/metadata-imports' `
        -Token $adminToken `
        -FilePath $sampleFile

    Assert-Status '上传项目样例 JSON' $importResult 200

    $batchId = [long]$importResult.Data.batchId

    if ($batchId -le 0) {
        throw '导入接口没有返回有效 batchId。'
    }

    Write-Host "导入批次 ID：$batchId"

    if ($importResult.Data.status -eq 'FAILED') {
        throw '样例数据导入失败，请检查返回的批次状态。'
    }

    if ($importResult.Data.successCount -le 0) {
        throw '样例数据没有成功导入任何插件组。'
    }

    # --------------------------------------------------------
    # 5. 创建临时发布者账号
    # --------------------------------------------------------

    $publisherUsername = (
        'e2e.pub.' + (Get-Date -Format 'yyyyMMddHHmmss')
    )

    $publisherPassword = New-TestPassword

    $publisherCreate = Invoke-Api `
        -Method POST `
        -Path '/admin/users' `
        -Token $adminToken `
        -Body @{
            username = $publisherUsername
            password = $publisherPassword
            displayName = 'E2E Temporary Publisher'
            role = 'PUBLISHER'
        }

    Assert-Status '管理员创建临时发布者' $publisherCreate 200

    $publisherId = [long]$publisherCreate.Data.id

    if ($publisherId -le 0) {
        throw '创建发布者后没有返回有效用户 ID。'
    }

    # --------------------------------------------------------
    # 6. 发布者登录及权限验证
    # --------------------------------------------------------

    $publisherToken = Get-LoginToken `
        $publisherUsername `
        $publisherPassword

    $publisherAdminAccess = Invoke-Api `
        -Method GET `
        -Path '/admin/statistics/overview' `
        -Token $publisherToken

    Assert-Status '发布者访问管理员接口' $publisherAdminAccess 403

    $publisherWorkspace = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherToken

    Assert-Status '发布者访问本人工作台' $publisherWorkspace 200

    # --------------------------------------------------------
    # 7. 发布者创建插件
    # --------------------------------------------------------

    $stamp = Get-Date -Format 'yyyyMMddHHmmss'
    $pluginName = "E2E Plugin $stamp"
    $repoUrl = "https://github.com/e2e-test/dsh-e2e-$stamp"

    $pluginResult = Invoke-Api `
        -Method POST `
        -Path '/publisher/plugins' `
        -Token $publisherToken `
        -Body @{
            name = $pluginName
            authorPrefix = 'e2e-test'
            packageName = "dsh-e2e-$stamp"
            repoUrl = $repoUrl
            repoUrlNorm = $repoUrl.ToLowerInvariant()
            summary = '20.1 API integration test plugin'
            description = 'Temporary plugin generated by local E2E script.'
        }

    Assert-Status '发布者创建插件' $pluginResult 200

    $pluginId = [long]$pluginResult.Data.id

    if ($pluginId -le 0) {
        throw '创建插件后没有返回有效插件 ID。'
    }

    # --------------------------------------------------------
    # 8. 发布者提交插件审核，管理员审批
    # --------------------------------------------------------

    $pluginReview = Invoke-Api `
        -Method POST `
        -Path "/publisher/submit/PLUGIN/$pluginId" `
        -Token $publisherToken

    Assert-Status '发布者提交插件审核' $pluginReview 200

    $pluginReviewId = [long]$pluginReview.Data.id

    $pluginApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$pluginReviewId/approve" `
        -Token $adminToken `
        -Body @{
            comment = '20.1 E2E 自动化审核通过'
        }

    Assert-Status '管理员审批插件' $pluginApprove 200

    # --------------------------------------------------------
    # 9. 创建插件版本
    # --------------------------------------------------------

    $versionResult = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugins/$pluginId/versions" `
        -Token $publisherToken `
        -Body @{
            version = '0.1.0'
            packageVersion = '0.1.0'
            releaseNotes = 'E2E integration version'
            releaseDate = (Get-Date -Format 'yyyy-MM-dd')
            sourceUrl = $repoUrl
        }

    Assert-Status '发布者创建插件版本' $versionResult 200

    $versionId = [long]$versionResult.Data.id

    if ($versionId -le 0) {
        throw '创建插件版本后没有返回有效版本 ID。'
    }

    # --------------------------------------------------------
    # 10. 发布者创建依赖声明
    # --------------------------------------------------------

    $dependencyResult = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugin-versions/$versionId/dependencies" `
        -Token $publisherToken `
        -Body @{
            dependencyName = "e2e-core-$stamp"
            rawConstraint = '>=1.0.0 <2.0.0'
            sourceType = 'MANUAL'
            evidenceUrl = $repoUrl
        }

    Assert-Status '发布者创建依赖声明' $dependencyResult 200

    # --------------------------------------------------------
    # 11. 发布者创建宿主兼容性声明并提交审核
    # --------------------------------------------------------

    $hostVersion = @($hostVersions.Data) |
        Select-Object -First 1

    if ($null -eq $hostVersion -or $null -eq $hostVersion.id) {
        throw '公开宿主版本列表为空，无法测试兼容性声明。'
    }

    $claimResult = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugin-versions/$versionId/claims" `
        -Token $publisherToken `
        -Body @{
            dshVersionId = [long]$hostVersion.id
            supportStatus = 'SUPPORTED'
            sourceType = 'MANUAL'
            evidenceUrl = $repoUrl
        }

    Assert-Status '发布者创建兼容性声明' $claimResult 200

    $claimId = [long]$claimResult.Data.id

    $claimReview = Invoke-Api `
        -Method POST `
        -Path "/publisher/submit/CLAIM/$claimId" `
        -Token $publisherToken

    Assert-Status '发布者提交声明审核' $claimReview 200

    $claimReviewId = [long]$claimReview.Data.id

    $claimApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$claimReviewId/approve" `
        -Token $adminToken `
        -Body @{
            comment = '20.1 E2E 自动化声明审核通过'
        }

    Assert-Status '管理员审批兼容性声明' $claimApprove 200

    # --------------------------------------------------------
    # 12. 启动指定导入批次分析
    # --------------------------------------------------------

    $analysisStart = Invoke-Api `
        -Method POST `
        -Path '/admin/analysis-runs' `
        -Token $adminToken `
        -Body @{
            importBatchId = $batchId
        }

    Assert-Status '启动导入批次分析' $analysisStart 200

    $analysisRunId = [long]$analysisStart.Data.id

    if ($analysisRunId -le 0) {
        throw '分析启动响应缺少有效任务 ID。'
    }

    # --------------------------------------------------------
    # 13. 轮询分析状态
    # --------------------------------------------------------

    $deadline = (Get-Date).AddSeconds($AnalysisTimeoutSeconds)
    $analysisDetail = $null

    do {
        Start-Sleep -Seconds 2

        $analysisDetail = Invoke-Api `
            -Method GET `
            -Path "/admin/analysis-runs/$analysisRunId" `
            -Token $adminToken

        Assert-Status '查询分析任务状态' $analysisDetail 200

        $analysisStatus = [string]$analysisDetail.Data.status

        Write-Host "分析任务 $analysisRunId 状态：$analysisStatus"

        if ($analysisStatus -in @('COMPLETED', 'PARTIAL', 'FAILED')) {
            break
        }
    }
    while ((Get-Date) -lt $deadline)

    if ($analysisStatus -notin @('COMPLETED', 'PARTIAL')) {
        throw "分析任务未正常完成，最终状态：$analysisStatus"
    }

    # --------------------------------------------------------
    # 14. 查询冲突候选
    # --------------------------------------------------------

    $conflictResult = Invoke-Api `
        -Method GET `
        -Path "/admin/analysis-runs/$analysisRunId/conflicts?page=0&size=50" `
        -Token $adminToken

    Assert-Status '查询分析冲突候选' $conflictResult 200

    $conflicts = @($conflictResult.Data.content)

    Write-Host "冲突候选数量：$($conflicts.Count)"

    if ($conflicts.Count -eq 0) {
        throw '样例数据预期应产生冲突候选，但实际没有候选。请检查导入结果和分析日志。'
    }

    # --------------------------------------------------------
    # 15. 找到候选对应审核任务并审批
    # --------------------------------------------------------

    $pendingReviews = Invoke-Api `
        -Method GET `
        -Path '/admin/reviews' `
        -Token $adminToken

    Assert-Status '查询待审核任务' $pendingReviews 200

    $firstConflict = $conflicts[0]
    $conflictId = [long]$firstConflict.id

    $conflictTask = @($pendingReviews.Data) |
        Where-Object {
            $_.targetType -eq 'CONSTRAINT_CONFLICT' -and
            [long]$_.targetId -eq $conflictId
        } |
        Select-Object -First 1

    if ($null -eq $conflictTask) {
        throw "冲突候选 $conflictId 没有找到对应的 PENDING 审核任务。"
    }

    $conflictApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$($conflictTask.id)/approve" `
        -Token $adminToken `
        -Body @{
            comment = '20.1 E2E 冲突候选核验通过'
        }

    Assert-Status '管理员审批冲突候选' $conflictApprove 200

    $conflictDetail = Invoke-Api `
        -Method GET `
        -Path "/admin/analysis-runs/$analysisRunId/conflicts/$conflictId" `
        -Token $adminToken

    Assert-Status '查询候选审核后详情' $conflictDetail 200

    if ($conflictDetail.Data.status -ne 'VERIFIED') {
        throw "候选审批后状态不符合预期：$($conflictDetail.Data.status)"
    }

    # --------------------------------------------------------
    # 16. 操作审计
    # --------------------------------------------------------

    $auditResult = Invoke-Api `
        -Method GET `
        -Path '/admin/audit-logs?page=0&size=50' `
        -Token $adminToken

    Assert-Status '查询操作审计分页' $auditResult 200

    $analysisAudit = Invoke-Api `
        -Method GET `
        -Path '/admin/audit-logs?page=0&size=20&targetType=ANALYSIS_RUN' `
        -Token $adminToken

    Assert-Status '按对象类型筛选审计记录' $analysisAudit 200

    # --------------------------------------------------------
    # 17. 重置发布者密码，验证旧 Token 失效
    # --------------------------------------------------------

    $newPublisherPassword = New-TestPassword

    $resetResult = Invoke-Api `
        -Method POST `
        -Path "/admin/users/$publisherId/reset-password" `
        -Token $adminToken `
        -Body @{
            newPassword = $newPublisherPassword
        }

    Assert-Status '管理员重置发布者密码' $resetResult 200

    # tokenVersion 已递增，旧 JWT 应被认证过滤器拒绝。
    $staleTokenResult = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherToken

    Assert-Status '密码重置后旧 JWT 失效' $staleTokenResult 401

    # 篡改 JWT 的签名，验证无效 Token 返回 401。
    $tamperedToken = $publisherToken + 'invalid'

    $tamperedResult = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $tamperedToken

    Assert-Status '篡改 JWT 被拒绝' $tamperedResult 401

    # 使用新密码重新登录。
    $newPublisherToken = Get-LoginToken `
        $publisherUsername `
        $newPublisherPassword

    $newTokenResult = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $newPublisherToken

    Assert-Status '新密码登录后的 JWT 可用' $newTokenResult 200

    # --------------------------------------------------------
    # 18. 汇总
    # --------------------------------------------------------

    Write-Host ''
    Write-Host '=== 20.1-A API 冒烟全部通过 ===' -ForegroundColor Green

    Write-Host "测试管理员：$adminUsername"
    Write-Host "临时发布者：$publisherUsername"
    Write-Host "导入批次：$batchId"
    Write-Host "插件 ID：$pluginId"
    Write-Host "插件版本 ID：$versionId"
    Write-Host "分析任务 ID：$analysisRunId"
    Write-Host "冲突候选 ID：$conflictId"
    Write-Host "冲突候选状态：$($conflictDetail.Data.status)"

    Write-Host ''
    Write-Host '注意：临时发布者账号仍保留在本地 E2E 数据库中。'
    Write-Host '建议本轮完成后直接删除整个 dsh_risk3_e2e 测试数据库。'
}
catch {
    Write-Host ''
    Write-Host '[FAIL] 20.1-A API 冒烟失败' -ForegroundColor Red
    Write-Host $_.Exception.Message -ForegroundColor Red
    throw
}
finally {
    $adminPassword = $null
    $publisherPassword = $null
    $newPublisherPassword = $null
    $adminToken = $null
    $publisherToken = $null
    $newPublisherToken = $null
}
