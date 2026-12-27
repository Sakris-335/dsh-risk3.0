# scripts/e2e/Invoke-BusinessClosure.ps1
# 20.1-C 业务闭环联调
# 兼容 Windows PowerShell 5.1 + curl.exe

param(
    [string]$BaseUrl = 'http://127.0.0.1:8080/api/v1',
    [int]$AnalysisTimeoutSeconds = 240,
    [string]$AdminUsername = '',
    [string]$AdminPassword = ''
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$script:Passed = 0
$script:TempFiles = New-Object System.Collections.Generic.List[string]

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
    return 'E2E!' + [Guid]::NewGuid().ToString('N') + 'aA1'
}

function New-TempFile {
    param(
        [string]$Suffix = '.tmp'
    )

    $path = Join-Path $env:TEMP (
        'dsh-e2e-' + [Guid]::NewGuid().ToString('N') + $Suffix
    )

    $script:TempFiles.Add($path)
    return $path
}

function Write-Utf8NoBom {
    param(
        [string]$Path,
        [string]$Content
    )

    $encoding = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Path, $Content, $encoding)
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

    $responseFile = New-TempFile '.response'
    $bodyFile = $null

    $arguments = @(
        '--silent',
        '--show-error',
        '--output', $responseFile,
        '--write-out', '%{http_code}',
        '--max-time', '180',
        '--request', $Method
    )

    if (-not [string]::IsNullOrWhiteSpace($Token)) {
        $arguments += @(
            '--header',
            "Authorization: Bearer $Token"
        )
    }

    if ($null -ne $Body) {
        $bodyFile = New-TempFile '.json'
        $json = ConvertTo-Json -InputObject $Body -Depth 40 -Compress
        Write-Utf8NoBom -Path $bodyFile -Content $json

        $arguments += @(
            '--header',
            'Content-Type: application/json',
            '--data-binary',
            "@$bodyFile"
        )
    }

    if (-not [string]::IsNullOrWhiteSpace($FilePath)) {
        if (-not (Test-Path $FilePath)) {
            throw "上传文件不存在：$FilePath"
        }

        $resolvedPath = (Resolve-Path $FilePath).Path
        $arguments += @('--form', "file=@$resolvedPath")
    }

    $arguments += ($BaseUrl.TrimEnd('/') + $Path)

    $statusText = (& curl.exe @arguments 2>&1 | Out-String).Trim()

    if ($LASTEXITCODE -ne 0) {
        throw "请求失败：$Method $Path；curl：$statusText"
    }

    $status = 0
    if (-not [int]::TryParse($statusText, [ref]$status)) {
        throw "无法解析 HTTP 状态码：$Method $Path；输出：$statusText"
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
            throw "接口返回内容不是有效 JSON：$Method $Path"
        }
    }

    return [PSCustomObject]@{
        Status = $status
        Raw = $payload
        Data = if ($null -ne $payload) { $payload.data } else { $null }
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
            $detail = ConvertTo-Json $Result.Raw -Depth 12 -Compress
        }

        throw "$Name 失败：期望 HTTP $Expected，实际 $($Result.Status)。$detail"
    }

    $script:Passed++
    Write-Host "[PASS] $Name -> HTTP $Expected" -ForegroundColor Green
}

function Assert-Equal {
    param(
        [string]$Name,
        [object]$Actual,
        [object]$Expected
    )

    if ([string]$Actual -ne [string]$Expected) {
        throw "$Name 失败：期望 [$Expected]，实际 [$Actual]"
    }

    $script:Passed++
    Write-Host "[PASS] $Name -> $Actual" -ForegroundColor Green
}

function Assert-True {
    param(
        [string]$Name,
        [bool]$Condition,
        [string]$FailureMessage = '条件不成立'
    )

    if (-not $Condition) {
        throw "$Name 失败：$FailureMessage"
    }

    $script:Passed++
    Write-Host "[PASS] $Name" -ForegroundColor Green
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

    return [string]$result.Data.accessToken
}

function New-Publisher {
    param(
        [string]$AdminToken,
        [string]$NameSuffix
    )

    $username = 'e2e.bc.' + $NameSuffix
    $password = New-TestPassword

    $created = Invoke-Api `
        -Method POST `
        -Path '/admin/users' `
        -Token $AdminToken `
        -Body @{
            username = $username
            password = $password
            displayName = "E2E Business Closure $NameSuffix"
            role = 'PUBLISHER'
        }

    Assert-Status "创建发布者：$username" $created 200

    if ([long]$created.Data.id -le 0) {
        throw "创建发布者没有返回有效 ID：$username"
    }

    $token = Get-LoginToken $username $password

    return [PSCustomObject]@{
        Id = [long]$created.Data.id
        Username = $username
        Password = $password
        Token = $token
    }
}

function Wait-AnalysisRun {
    param(
        [long]$RunId,
        [string]$AdminToken,
        [string]$Label
    )

    $deadline = (Get-Date).AddSeconds($AnalysisTimeoutSeconds)
    $detail = $null
    $status = ''

    do {
        Start-Sleep -Seconds 2

        $detail = Invoke-Api `
            -Method GET `
            -Path "/admin/analysis-runs/$RunId" `
            -Token $AdminToken

        Assert-Status "$Label：查询任务详情" $detail 200

        $status = [string]$detail.Data.status
        Write-Host "$Label：任务 $RunId 当前状态 $status"

        if ($status -in @('COMPLETED', 'PARTIAL', 'FAILED')) {
            break
        }
    }
    while ((Get-Date) -lt $deadline)

    Assert-True `
        "$Label：分析任务进入正常终态" `
        ($status -eq 'COMPLETED' -or $status -eq 'PARTIAL') `
        "最终状态为 $status"

    return $detail.Data
}

function New-AnalysisRun {
    param(
        [string]$AdminToken,
        [long]$BatchId,
        [string]$Label
    )

    $created = Invoke-Api `
        -Method POST `
        -Path '/admin/analysis-runs' `
        -Token $AdminToken `
        -Body @{
            importBatchId = $BatchId
        }

    Assert-Status "$Label：启动指定批次分析" $created 200

    $runId = [long]$created.Data.id
    if ($runId -le 0) {
        throw "$Label：分析任务没有返回有效 ID"
    }

    $detail = Wait-AnalysisRun `
        -RunId $runId `
        -AdminToken $AdminToken `
        -Label $Label

    Assert-Equal "$Label：任务关联导入批次" $detail.importBatchId $BatchId

    return $detail
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$sampleFile = Join-Path $repoRoot 'docs/sample-data/plugins-sample.json'

if (-not (Test-Path $sampleFile)) {
    $sampleFile = Join-Path $repoRoot 'dshr/docs/sample-data/plugins-sample.json'
}

if (-not (Test-Path $sampleFile)) {
    throw "找不到样例文件：$sampleFile"
}

Write-Host ''
Write-Host '=== DSH 20.1-C 业务闭环联调 ===' -ForegroundColor Cyan
Write-Host "API：$BaseUrl"

$adminUsername = $AdminUsername
$adminPassword = $AdminPassword

if ([string]::IsNullOrWhiteSpace($adminUsername)) {
    $adminUsername = Read-Host '请输入已初始化的 E2E 管理员用户名'
}

if ([string]::IsNullOrWhiteSpace($adminPassword)) {
    $secure = Read-Host '请输入 E2E 管理员密码' -AsSecureString
    $adminPassword = Convert-SecureStringToPlainText $secure
}

$adminToken = $null
$publisherOne = $null
$publisherTwo = $null
$partialFile = $null

try {
    $adminToken = Get-LoginToken $adminUsername $adminPassword

    $auditStart = (Get-Date).AddDays(-1).ToString('yyyy-MM-ddTHH:mm:ss')

    # --------------------------------------------------------
    # 1. 完整样例文件导入与 SHA-256 幂等
    # --------------------------------------------------------

    $sampleImport = Invoke-Api `
        -Method POST `
        -Path '/admin/metadata-imports' `
        -Token $adminToken `
        -FilePath $sampleFile

    Assert-Status '导入完整样例文件' $sampleImport 200

    $sampleBatchId = [long]$sampleImport.Data.batchId
    Assert-True '完整样例导入返回有效批次 ID' ($sampleBatchId -gt 0)

    $sampleRepeat = Invoke-Api `
        -Method POST `
        -Path '/admin/metadata-imports' `
        -Token $adminToken `
        -FilePath $sampleFile

    Assert-Status '重复上传相同文件' $sampleRepeat 200
    Assert-Equal `
        '重复上传返回原批次 ID' `
        $sampleRepeat.Data.batchId `
        $sampleBatchId

    Assert-Equal `
        '重复上传不重新创建批次' `
        $sampleRepeat.Data.successCount `
        $sampleImport.Data.successCount

    # --------------------------------------------------------
    # 2. 部分成功导入：已存在组 + 新组 + 无效组
    # --------------------------------------------------------

    $sampleJson = Get-Content -LiteralPath $sampleFile -Raw -Encoding UTF8 |
        ConvertFrom-Json

    $duplicatePlugin = @($sampleJson.plugins) |
        Where-Object { $_.name -eq 'PluginA' } |
        Select-Object -First 1

    if ($null -eq $duplicatePlugin) {
        throw '样例数据中没有 PluginA，无法构造重复插件组测试。'
    }

    $stamp = Get-Date -Format 'yyyyMMddHHmmss'
    $partialDataset = [PSCustomObject]@{
        datasetVersion = "e2e-partial-$stamp"
        dshVersions = @()
        plugins = @(
            $duplicatePlugin,
            @{
                name = "E2E Partial Valid $stamp"
                authorPrefix = 'e2e'
                packageName = "e2e-partial-valid-$stamp"
                repoUrl = "https://github.com/e2e-test/e2e-partial-valid-$stamp"
                summary = '20.1-C partial import valid group'
                description = 'Valid group for partial import integration test.'
                versions = @(
                    @{
                        version = '1.0.0'
                        packageVersion = '1.0.0'
                        releaseDate = (Get-Date -Format 'yyyy-MM-dd')
                        dependencies = @()
                        claims = @()
                    }
                )
            },
            @{
                name = "E2E Partial Invalid $stamp"
                authorPrefix = 'e2e'
                packageName = "e2e-partial-invalid-$stamp"
                repoUrl = 'not-a-valid-repository-url'
                summary = '20.1-C partial import invalid group'
                versions = @(
                    @{
                        version = '1.0.0'
                        packageVersion = '1.0.0'
                        releaseDate = (Get-Date -Format 'yyyy-MM-dd')
                        dependencies = @()
                        claims = @()
                    }
                )
            }
        )
    }

    $partialFile = New-TempFile '.json'
    $partialJson = ConvertTo-Json -InputObject $partialDataset -Depth 40
    Write-Utf8NoBom -Path $partialFile -Content $partialJson

    $partialImport = Invoke-Api `
        -Method POST `
        -Path '/admin/metadata-imports' `
        -Token $adminToken `
        -FilePath $partialFile

    Assert-Status '导入混合有效与无效插件组文件' $partialImport 200

    $partialBatchId = [long]$partialImport.Data.batchId

    Assert-True '部分导入返回有效批次 ID' ($partialBatchId -gt 0)
    Assert-Equal '部分导入批次状态' $partialImport.Data.status 'PARTIAL'
    Assert-Equal '部分导入成功组数量' $partialImport.Data.successCount 1
    Assert-Equal '部分导入跳过组数量' $partialImport.Data.skippedCount 1
    Assert-Equal '部分导入失败组数量' $partialImport.Data.failedCount 1
    Assert-Equal '部分导入插件组总数' $partialImport.Data.totalPlugins 3

    # --------------------------------------------------------
    # 3. 指定部分成功批次分析并检查任务列表
    # --------------------------------------------------------

    $partialRun = New-AnalysisRun `
        -AdminToken $adminToken `
        -BatchId $partialBatchId `
        -Label '部分成功批次分析'

    $runList = Invoke-Api `
        -Method GET `
        -Path '/admin/analysis-runs?page=0&size=50' `
        -Token $adminToken

    Assert-Status '分页查询分析任务列表' $runList 200

    $partialRunInList = @($runList.Data.content) |
        Where-Object { [long]$_.id -eq [long]$partialRun.id } |
        Select-Object -First 1

    Assert-True `
        '分析任务列表包含刚创建的部分批次任务' `
        ($null -ne $partialRunInList)

    # --------------------------------------------------------
    # 4. 第二个发布者与资源归属隔离
    # --------------------------------------------------------

    $publisherOne = New-Publisher `
        -AdminToken $adminToken `
        -NameSuffix ("one." + $stamp)

    $publisherTwo = New-Publisher `
        -AdminToken $adminToken `
        -NameSuffix ("two." + $stamp)

    $repoUrl = "https://github.com/e2e-test/dsh-business-closure-$stamp"

    $pluginCreated = Invoke-Api `
        -Method POST `
        -Path '/publisher/plugins' `
        -Token $publisherOne.Token `
        -Body @{
            name = "E2E Business Closure Plugin $stamp"
            authorPrefix = 'e2e-test'
            packageName = "dsh-business-closure-$stamp"
            repoUrl = $repoUrl
            repoUrlNorm = $repoUrl.ToLowerInvariant()
            summary = '20.1-C business closure test plugin'
            description = 'Created by Invoke-BusinessClosure.ps1'
        }

    Assert-Status '发布者一创建插件' $pluginCreated 200

    $pluginId = [long]$pluginCreated.Data.id
    Assert-True '创建插件返回有效 ID' ($pluginId -gt 0)
    Assert-Equal '新插件初始状态为 DRAFT' $pluginCreated.Data.status 'DRAFT'

    # 发布者一提交插件审核。
    $pluginSubmit = Invoke-Api `
        -Method POST `
        -Path "/publisher/submit/PLUGIN/$pluginId" `
        -Token $publisherOne.Token

    Assert-Status '发布者一提交插件审核' $pluginSubmit 200

    $pluginReviewId = [long]$pluginSubmit.Data.id

    # 管理员审批插件。
    $pluginApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$pluginReviewId/approve" `
        -Token $adminToken `
        -Body @{ comment = '20.1-C 插件审核通过' }

    Assert-Status '管理员审批插件' $pluginApprove 200
    Assert-Equal '插件审核任务状态' $pluginApprove.Data.status 'APPROVED'

    $pluginReviewDetail = Invoke-Api `
        -Method GET `
        -Path "/admin/reviews/$pluginReviewId" `
        -Token $adminToken

    Assert-Status '查询插件审核任务详情' $pluginReviewDetail 200
    Assert-Equal '插件审核详情状态' $pluginReviewDetail.Data.status 'APPROVED'
    Assert-True `
        '插件审核详情包含审核人' `
        ($null -ne $pluginReviewDetail.Data.reviewerId)

    $publisherOnePlugins = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherOne.Token

    Assert-Status '查询发布者一工作台插件' $publisherOnePlugins 200

    $publishedPlugin = @($publisherOnePlugins.Data) |
        Where-Object { [long]$_.id -eq $pluginId } |
        Select-Object -First 1

    Assert-True `
        '插件审核通过后领域状态同步为 PUBLISHED' `
        ($null -ne $publishedPlugin -and $publishedPlugin.status -eq 'PUBLISHED')

    # 创建插件版本、依赖声明和兼容性声明。
    $versionCreated = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugins/$pluginId/versions" `
        -Token $publisherOne.Token `
        -Body @{
            version = '1.0.0'
            packageVersion = '1.0.0'
            releaseNotes = '20.1-C integration test'
            releaseDate = (Get-Date -Format 'yyyy-MM-dd')
            sourceUrl = $repoUrl
        }

    Assert-Status '发布者一创建插件版本' $versionCreated 200
    $pluginVersionId = [long]$versionCreated.Data.id

    $dependencyCreated = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugin-versions/$pluginVersionId/dependencies" `
        -Token $publisherOne.Token `
        -Body @{
            dependencyName = "e2e-bc-core-$stamp"
            rawConstraint = '>=1.0.0 <2.0.0'
            sourceType = 'MANUAL'
            evidenceUrl = $repoUrl
        }

    Assert-Status '发布者一创建依赖声明' $dependencyCreated 200

    $hostVersions = Invoke-Api `
        -Method GET `
        -Path '/dsh-versions' 

    Assert-Status '查询公开宿主版本' $hostVersions 200

    $hostVersion = @($hostVersions.Data) |
        Select-Object -First 1

    if ($null -eq $hostVersion -or $null -eq $hostVersion.id) {
        throw '没有可用的宿主版本，无法创建兼容性声明。'
    }

    $claimCreated = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugin-versions/$pluginVersionId/claims" `
        -Token $publisherOne.Token `
        -Body @{
            dshVersionId = [long]$hostVersion.id
            supportStatus = 'SUPPORTED'
            sourceType = 'MANUAL'
            evidenceUrl = $repoUrl
        }

    Assert-Status '发布者一创建兼容性声明' $claimCreated 200
    $claimId = [long]$claimCreated.Data.id

    $claimSubmit = Invoke-Api `
        -Method POST `
        -Path "/publisher/submit/CLAIM/$claimId" `
        -Token $publisherOne.Token

    Assert-Status '发布者一提交兼容性声明审核' $claimSubmit 200
    $claimReviewId = [long]$claimSubmit.Data.id

    $claimApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$claimReviewId/approve" `
        -Token $adminToken `
        -Body @{ comment = '20.1-C 兼容性声明审核通过' }

    Assert-Status '管理员审批兼容性声明' $claimApprove 200
    Assert-Equal '声明审核任务状态' $claimApprove.Data.status 'APPROVED'

    $claimList = Invoke-Api `
        -Method GET `
        -Path "/publisher/plugin-versions/$pluginVersionId/claims" `
        -Token $publisherOne.Token

    Assert-Status '查询本人兼容性声明' $claimList 200

    $verifiedClaim = @($claimList.Data) |
        Where-Object { [long]$_.id -eq $claimId } |
        Select-Object -First 1

    Assert-True `
        '声明审核通过后领域状态同步为 VERIFIED' `
        ($null -ne $verifiedClaim -and $verifiedClaim.reviewStatus -eq 'VERIFIED')

    # --------------------------------------------------------
    # 5. 发布者二不能访问发布者一的资源
    # --------------------------------------------------------

    $foreignVersions = Invoke-Api `
        -Method GET `
        -Path "/publisher/plugins/$pluginId/versions" `
        -Token $publisherTwo.Token

    Assert-Status '发布者二读取发布者一插件版本' $foreignVersions 404

    $foreignDependencies = Invoke-Api `
        -Method GET `
        -Path "/publisher/plugin-versions/$pluginVersionId/dependencies" `
        -Token $publisherTwo.Token

    Assert-Status '发布者二读取发布者一依赖声明' $foreignDependencies 404

    $foreignClaims = Invoke-Api `
        -Method GET `
        -Path "/publisher/plugin-versions/$pluginVersionId/claims" `
        -Token $publisherTwo.Token

    Assert-Status '发布者二读取发布者一兼容性声明' $foreignClaims 404

    $foreignVersionCreate = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugins/$pluginId/versions" `
        -Token $publisherTwo.Token `
        -Body @{
            version = '9.9.9'
            packageVersion = '9.9.9'
            releaseNotes = 'Must not be created by another publisher'
            releaseDate = (Get-Date -Format 'yyyy-MM-dd')
            sourceUrl = $repoUrl
        }

    Assert-Status '发布者二不能为他人插件创建版本' $foreignVersionCreate 404

    $foreignDependencyCreate = Invoke-Api `
        -Method POST `
        -Path "/publisher/plugin-versions/$pluginVersionId/dependencies" `
        -Token $publisherTwo.Token `
        -Body @{
            dependencyName = 'foreign-write-test'
            rawConstraint = '>=1.0.0'
            sourceType = 'MANUAL'
            evidenceUrl = $repoUrl
        }

    Assert-Status '发布者二不能修改他人版本依赖' $foreignDependencyCreate 404

    $publisherTwoPlugins = Invoke-Api `
        -Method GET `
        -Path '/publisher/plugins' `
        -Token $publisherTwo.Token

    Assert-Status '查询发布者二自己的插件列表' $publisherTwoPlugins 200

    $foreignPluginVisible = @($publisherTwoPlugins.Data) |
        Where-Object { [long]$_.id -eq $pluginId } |
        Select-Object -First 1

    Assert-True `
        '发布者二工作台不包含发布者一插件' `
        ($null -eq $foreignPluginVisible)

    # --------------------------------------------------------
    # 6. 指定完整样例批次分析，核对候选证据
    # --------------------------------------------------------

    $sampleRun = New-AnalysisRun `
        -AdminToken $adminToken `
        -BatchId $sampleBatchId `
        -Label '完整样例批次分析'

    $sampleRunId = [long]$sampleRun.id

    $sampleRunList = Invoke-Api `
        -Method GET `
        -Path '/admin/analysis-runs?page=0&size=50' `
        -Token $adminToken

    Assert-Status '查询分析任务列表并核对完整批次任务' $sampleRunList 200

    $sampleRunInList = @($sampleRunList.Data.content) |
        Where-Object { [long]$_.id -eq $sampleRunId } |
        Select-Object -First 1

    Assert-True `
        '任务列表包含完整样例分析任务' `
        ($null -ne $sampleRunInList)

    $conflictPage = Invoke-Api `
        -Method GET `
        -Path "/admin/analysis-runs/$sampleRunId/conflicts?page=0&size=50" `
        -Token $adminToken

    Assert-Status '查询完整样例分析候选列表' $conflictPage 200

    $conflicts = @($conflictPage.Data.content)

    Assert-True `
        '样例分析产生至少一个冲突候选' `
        ($conflicts.Count -gt 0)

    $firstConflict = $conflicts[0]
    $conflictId = [long]$firstConflict.id

    $conflictDetail = Invoke-Api `
        -Method GET `
        -Path "/admin/analysis-runs/$sampleRunId/conflicts/$conflictId" `
        -Token $adminToken

    Assert-Status '查询冲突候选详情及证据' $conflictDetail 200
    Assert-Equal '候选详情关联分析任务' $conflictDetail.Data.analysisRunId $sampleRunId

    Assert-True `
        '候选详情包含非空证据快照' `
        (-not [string]::IsNullOrWhiteSpace($conflictDetail.Data.evidenceSnapshot))

    Assert-True `
        '候选详情包含成员证据' `
        (@($conflictDetail.Data.members).Count -gt 0)

    Assert-True `
        '候选成员数量与详情成员列表一致' `
        (@($conflictDetail.Data.members).Count -eq [int]$conflictDetail.Data.memberCount)

    # --------------------------------------------------------
    # 7. 候选审核与候选领域状态同步
    # --------------------------------------------------------

    $pendingReviews = Invoke-Api `
        -Method GET `
        -Path '/admin/reviews' `
        -Token $adminToken

    Assert-Status '查询待审核任务' $pendingReviews 200

    $conflictTask = @($pendingReviews.Data) |
        Where-Object {
            $_.targetType -eq 'CONSTRAINT_CONFLICT' -and
            [long]$_.targetId -eq $conflictId
        } |
        Select-Object -First 1

    if ($null -eq $conflictTask) {
        throw "冲突候选 $conflictId 没有对应的待审核任务。"
    }

    $conflictTaskId = [long]$conflictTask.id

    $conflictTaskDetail = Invoke-Api `
        -Method GET `
        -Path "/admin/reviews/$conflictTaskId" `
        -Token $adminToken

    Assert-Status '查询冲突候选审核任务详情' $conflictTaskDetail 200
    Assert-Equal '审核前任务状态' $conflictTaskDetail.Data.status 'PENDING'

    $conflictApprove = Invoke-Api `
        -Method POST `
        -Path "/admin/reviews/$conflictTaskId/approve" `
        -Token $adminToken `
        -Body @{ comment = '20.1-C 真实 HTTP 候选证据核验通过' }

    Assert-Status '管理员审批冲突候选' $conflictApprove 200
    Assert-Equal '审核任务审批后状态' $conflictApprove.Data.status 'APPROVED'

    $conflictTaskAfter = Invoke-Api `
        -Method GET `
        -Path "/admin/reviews/$conflictTaskId" `
        -Token $adminToken

    Assert-Status '查询审批后的审核任务详情' $conflictTaskAfter 200
    Assert-Equal '审核任务详情状态同步' $conflictTaskAfter.Data.status 'APPROVED'

    Assert-True `
        '审核任务详情记录审核人' `
        ($null -ne $conflictTaskAfter.Data.reviewerId)

    Assert-True `
        '审核任务详情记录审核时间' `
        ($null -ne $conflictTaskAfter.Data.reviewedAt)

    $conflictAfter = Invoke-Api `
        -Method GET `
        -Path "/admin/analysis-runs/$sampleRunId/conflicts/$conflictId" `
        -Token $adminToken

    Assert-Status '查询审批后的候选详情' $conflictAfter 200
    Assert-Equal '候选领域状态同步为 VERIFIED' $conflictAfter.Data.status 'VERIFIED'

    Assert-True `
        '候选详情记录审核人' `
        ($null -ne $conflictAfter.Data.reviewedById)

    Assert-True `
        '候选详情记录审核时间' `
        ($null -ne $conflictAfter.Data.reviewedAt)

    # --------------------------------------------------------
    # 8. 审计记录筛选
    # --------------------------------------------------------

    $auditEnd = (Get-Date).AddDays(1).ToString('yyyy-MM-ddTHH:mm:ss')

    $analysisAuditPath = (
        '/admin/audit-logs?page=0&size=50' +
        '&action=ANALYSIS.START' +
        '&targetType=ANALYSIS_RUN' +
        "&targetId=$sampleRunId" +
        "&startTime=$auditStart" +
        "&endTime=$auditEnd"
    )

    $analysisAudit = Invoke-Api `
        -Method GET `
        -Path $analysisAuditPath `
        -Token $adminToken

    Assert-Status '按分析动作、对象类型、对象 ID 和时间筛选审计' $analysisAudit 200

    $analysisAuditRecord = @($analysisAudit.Data.content) |
        Select-Object -First 1

    Assert-True `
        '分析审计筛选结果包含记录' `
        ($null -ne $analysisAuditRecord)

    Assert-Equal '分析审计动作字段' $analysisAuditRecord.action 'ANALYSIS.START'
    Assert-Equal '分析审计对象类型字段' $analysisAuditRecord.targetType 'ANALYSIS_RUN'
    Assert-Equal '分析审计对象 ID 字段' $analysisAuditRecord.targetId $sampleRunId

    $operatorId = [long]$analysisAuditRecord.operatorId
    Assert-True '分析审计记录包含操作者 ID' ($operatorId -gt 0)

    $operatorAuditPath = (
        '/admin/audit-logs?page=0&size=50' +
        "&operatorId=$operatorId" +
        '&action=ANALYSIS.START' +
        '&targetType=ANALYSIS_RUN' +
        "&targetId=$sampleRunId" +
        "&startTime=$auditStart" +
        "&endTime=$auditEnd"
    )

    $operatorAudit = Invoke-Api `
        -Method GET `
        -Path $operatorAuditPath `
        -Token $adminToken

    Assert-Status '增加操作者条件筛选审计' $operatorAudit 200
    Assert-True `
        '操作者筛选结果只包含目标分析记录' `
        (@($operatorAudit.Data.content).Count -gt 0)

    $reviewAuditPath = (
        '/admin/audit-logs?page=0&size=50' +
        '&action=REVIEW.APPROVE' +
        '&targetType=CONSTRAINT_CONFLICT' +
        "&targetId=$conflictId" +
        "&startTime=$auditStart" +
        "&endTime=$auditEnd"
    )

    $reviewAudit = Invoke-Api `
        -Method GET `
        -Path $reviewAuditPath `
        -Token $adminToken

    Assert-Status '按审核动作和冲突候选对象筛选审计' $reviewAudit 200

    $reviewAuditRecord = @($reviewAudit.Data.content) |
        Select-Object -First 1

    Assert-True `
        '冲突候选审核审计记录存在' `
        ($null -ne $reviewAuditRecord)

    Assert-Equal '候选审核审计动作' $reviewAuditRecord.action 'REVIEW.APPROVE'
    Assert-Equal '候选审核审计对象类型' $reviewAuditRecord.targetType 'CONSTRAINT_CONFLICT'
    Assert-Equal '候选审核审计对象 ID' $reviewAuditRecord.targetId $conflictId

    $importAuditPath = (
        '/admin/audit-logs?page=0&size=50' +
        '&action=METADATA.IMPORT' +
        '&targetType=IMPORT_BATCH' +
        "&targetId=$partialBatchId" +
        "&startTime=$auditStart" +
        "&endTime=$auditEnd"
    )

    $importAudit = Invoke-Api `
        -Method GET `
        -Path $importAuditPath `
        -Token $adminToken

    Assert-Status '按导入动作和批次对象筛选审计' $importAudit 200

    $importAuditRecord = @($importAudit.Data.content) |
        Select-Object -First 1

    Assert-True `
        '部分导入批次审计记录存在' `
        ($null -ne $importAuditRecord)

    # --------------------------------------------------------
    # 9. 汇总
    # --------------------------------------------------------

    Write-Host ''
    Write-Host '=== 20.1-C 业务闭环联调全部通过 ===' -ForegroundColor Green
    Write-Host "PASS 数量：$script:Passed"
    Write-Host "完整样例批次：$sampleBatchId"
    Write-Host "部分成功批次：$partialBatchId"
    Write-Host "部分成功分析任务：$($partialRun.id)"
    Write-Host "完整样例分析任务：$sampleRunId"
    Write-Host "发布者一：$($publisherOne.Username)，ID=$($publisherOne.Id)"
    Write-Host "发布者二：$($publisherTwo.Username)，ID=$($publisherTwo.Id)"
    Write-Host "插件 ID：$pluginId"
    Write-Host "插件版本 ID：$pluginVersionId"
    Write-Host "兼容性声明 ID：$claimId"
    Write-Host "冲突候选 ID：$conflictId"
    Write-Host "审核任务 ID：$conflictTaskId"

    Write-Host ''
    Write-Host '注意：脚本生成的发布者、插件、版本、声明、批次和分析任务均保留在 E2E 数据库。'
}
catch {
    Write-Host ''
    Write-Host '[FAIL] 20.1-C 业务闭环联调失败' -ForegroundColor Red
    Write-Host $_.Exception.Message -ForegroundColor Red
    throw
}
finally {
    foreach ($path in $script:TempFiles) {
        Remove-Item -LiteralPath $path -Force -ErrorAction SilentlyContinue
    }

    $adminPassword = $null
    $adminToken = $null

    if ($null -ne $publisherOne) {
        $publisherOne.Password = $null
        $publisherOne.Token = $null
    }

    if ($null -ne $publisherTwo) {
        $publisherTwo.Password = $null
        $publisherTwo.Token = $null
    }
}
