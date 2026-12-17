<#
.SYNOPSIS
    Builds backend Fat JAR and frontend Nuxt static SPA, deploys to C:\ApparelERP,
    restarts Windows Services, and performs local health checks.
.DESCRIPTION
    Compatible with Windows PowerShell 5.1. Must be executed as Administrator.
    1. Builds backend/ via `mvn clean package -DskipTests`.
    2. Builds frontend/ via `npm run generate`.
    3. Stops ApparelErpNginx and ApparelErpBackend.
    4. Updates C:\ApparelERP\backend\apparel-erp.jar (keeping .prev backup) and mirrors
       frontend/.output/public to C:\ApparelERP\frontend\public.
    5. Restarts services and verifies backend health on http://127.0.0.1:8080/v3/api-docs.
.PARAMETER RepoRoot
    Path to the apparel_erp repository root (default: parent of scripts/).
.PARAMETER DeployRoot
    Target deployment root (default: C:\ApparelERP).
.PARAMETER BackendServiceName
    Windows Service name for backend (default: ApparelErpBackend).
.PARAMETER NginxServiceName
    Windows Service name for Nginx (default: ApparelErpNginx).
.PARAMETER HealthCheckUrl
    Localhost backend health check URL (default: http://127.0.0.1:8080/v3/api-docs).
.PARAMETER HealthTimeoutSeconds
    Max seconds to wait for backend startup health check (default: 90).
.PARAMETER SkipBuild
    If specified, skips Maven and npm build steps and deploys existing build outputs.
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Path $PSScriptRoot -Parent),
    [string]$DeployRoot = "C:\ApparelERP",
    [string]$BackendServiceName = "ApparelErpBackend",
    [string]$NginxServiceName = "ApparelErpNginx",
    [string]$HealthCheckUrl = "http://127.0.0.1:8080/v3/api-docs",
    [int]$HealthTimeoutSeconds = 90,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"

function Stop-ServiceIfRunning {
    param([string]$ServiceName)

    $svc = Get-Service -Name $ServiceName -ErrorAction SilentlyContinue
    if ($null -eq $svc) {
        throw "Windows Service '$ServiceName' is not installed. Run scripts\install_services.ps1 first."
    }
    if ($svc.Status -ne "Stopped") {
        Write-Output "Stopping service '$ServiceName' ..."
        Stop-Service -Name $ServiceName -Force
        $svc.WaitForStatus("Stopped", (New-TimeSpan -Seconds 45))
        Write-Output "Service '$ServiceName' stopped."
    }
    else {
        Write-Output "Service '$ServiceName' is already stopped."
    }
}

function Start-ServiceAndWait {
    param([string]$ServiceName)

    Write-Output "Starting service '$ServiceName' ..."
    Start-Service -Name $ServiceName
    $svc = Get-Service -Name $ServiceName
    $svc.WaitForStatus("Running", (New-TimeSpan -Seconds 45))
    Write-Output "Service '$ServiceName' is Running."
}

function Wait-ForBackendHealth {
    param(
        [string]$Url,
        [int]$TimeoutSeconds
    )

    Write-Output "Waiting for backend health check at $Url (timeout: ${TimeoutSeconds}s) ..."
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $lastError = ""

    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 5
            if ($resp.StatusCode -eq 200) {
                Write-Output "Backend health check PASSED (HTTP 200)."
                return
            }
            $lastError = "Unexpected HTTP status $($resp.StatusCode)"
        }
        catch {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    }

    throw "Backend health check timed out after ${TimeoutSeconds}s at $Url. Last error: $lastError"
}

try {
    $currentPrincipal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    if (-not $currentPrincipal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw "This script must be run from an elevated (Administrator) PowerShell session."
    }

    $backendSrcDir = Join-Path $RepoRoot "backend"
    $frontendSrcDir = Join-Path $RepoRoot "frontend"

    if (-not (Test-Path -LiteralPath $backendSrcDir)) {
        throw "Backend directory not found: $backendSrcDir"
    }
    if (-not (Test-Path -LiteralPath $frontendSrcDir)) {
        throw "Frontend directory not found: $frontendSrcDir"
    }

    # --------------------------------------------------------------------------
    # 1. Build Backend & Frontend
    # --------------------------------------------------------------------------
    if (-not $SkipBuild) {
        Write-Output "=== Step 1a: Building backend Fat JAR (mvn clean package -DskipTests) ==="
        Push-Location -LiteralPath $backendSrcDir
        try {
            & mvn clean package -DskipTests
            if ($LASTEXITCODE -ne 0) {
                throw "Maven build failed with exit code $LASTEXITCODE."
            }
        }
        finally {
            Pop-Location
        }

        Write-Output "=== Step 1b: Generating frontend Nuxt static SPA (npm run generate) ==="
        Push-Location -LiteralPath $frontendSrcDir
        try {
            & npm run generate
            if ($LASTEXITCODE -ne 0) {
                throw "Frontend npm run generate failed with exit code $LASTEXITCODE."
            }
        }
        finally {
            Pop-Location
        }
    }
    else {
        Write-Output "=== Step 1: Skipping build (-SkipBuild specified) ==="
    }

    # Locate built artifacts
    $targetDir = Join-Path $backendSrcDir "target"
    $jarCandidate = Get-ChildItem -LiteralPath $targetDir -Filter "apparel-erp-*.jar" -File |
        Where-Object { $_.Name -notlike "*-sources.jar" -and $_.Name -notlike "*-javadoc.jar" -and $_.Name -notlike "*.original" } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1

    if ($null -eq $jarCandidate) {
        throw "Built Fat JAR not found in $targetDir."
    }

    $frontendOutputDir = Join-Path $frontendSrcDir ".output\public"
    if (-not (Test-Path -LiteralPath (Join-Path $frontendOutputDir "200.html"))) {
        throw "Frontend static bundle not found or missing 200.html at $frontendOutputDir."
    }

    # --------------------------------------------------------------------------
    # 2. Stop Services
    # --------------------------------------------------------------------------
    Write-Output "=== Step 2: Stopping Windows Services ==="
    Stop-ServiceIfRunning -ServiceName $NginxServiceName
    Stop-ServiceIfRunning -ServiceName $BackendServiceName

    # --------------------------------------------------------------------------
    # 3. Deploy Fat JAR & Frontend Static Bundle
    # --------------------------------------------------------------------------
    Write-Output "=== Step 3: Deploying Artifacts to $DeployRoot ==="
    $deployBackendDir = Join-Path $DeployRoot "backend"
    $deployFrontendDir = Join-Path $DeployRoot "frontend\public"

    foreach ($dir in @($deployBackendDir, $deployFrontendDir)) {
        if (-not (Test-Path -LiteralPath $dir)) {
            $null = New-Item -ItemType Directory -Path $dir -Force
        }
    }

    $targetJarPath = Join-Path $deployBackendDir "apparel-erp.jar"
    if (Test-Path -LiteralPath $targetJarPath) {
        $prevJarPath = Join-Path $deployBackendDir "apparel-erp.jar.prev"
        Copy-Item -LiteralPath $targetJarPath -Destination $prevJarPath -Force
        Write-Output "Saved previous JAR backup to $prevJarPath"
    }

    Copy-Item -LiteralPath $jarCandidate.FullName -Destination $targetJarPath -Force
    Write-Output "Deployed Fat JAR: $($jarCandidate.Name) -> $targetJarPath"

    Write-Output "Mirroring frontend static files to $deployFrontendDir ..."
    $null = & robocopy $frontendOutputDir $deployFrontendDir /MIR /NFL /NDL /NJH /NJS /NC /NS
    if ($LASTEXITCODE -ge 8) {
        throw "robocopy failed while syncing frontend static files (exit code $LASTEXITCODE)."
    }
    Write-Output "Deployed frontend static files successfully."

    # --------------------------------------------------------------------------
    # 4. Restart Services & Health Check
    # --------------------------------------------------------------------------
    Write-Output "=== Step 4: Starting Services & Running Local Health Check ==="
    Start-ServiceAndWait -ServiceName $BackendServiceName
    Wait-ForBackendHealth -Url $HealthCheckUrl -TimeoutSeconds $HealthTimeoutSeconds

    Start-ServiceAndWait -ServiceName $NginxServiceName

    Write-Output ""
    Write-Output "=== Apparel ERP release deployment SUCCEEDED ==="
    Write-Output "  Backend JAR : $targetJarPath"
    Write-Output "  Frontend    : $deployFrontendDir"
    Write-Output "  Health Check: $HealthCheckUrl (HTTP 200)"
    exit 0
}
catch {
    Write-Error "Release deployment FAILED: $($_.Exception.Message)"
    exit 1
}
