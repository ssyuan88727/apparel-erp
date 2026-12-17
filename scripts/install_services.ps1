<#
.SYNOPSIS
    Installs and configures ApparelErpBackend and ApparelErpNginx Windows Services via NSSM.
.DESCRIPTION
    Compatible with Windows PowerShell 5.1. Must be executed as Administrator.
    - Registers ApparelErpBackend running JDK 21 with mandatory -Duser.timezone=UTC,
      automatic startup, log rotation, crash auto-restart, and environment variables
      loaded from an external backend.env file (zero hardcoded secrets).
    - Registers ApparelErpNginx hosting Nginx for Windows with foreground daemon off.
.PARAMETER NssmPath
    Path to nssm.exe (default: C:\Tools\nssm\nssm.exe; falls back to PATH).
.PARAMETER JavaExe
    Path to JDK 21 java.exe (default: $env:JAVA_HOME\bin\java.exe; falls back to PATH).
.PARAMETER NginxExe
    Path to Nginx for Windows executable (default: C:\nginx\nginx.exe).
.PARAMETER DeployRoot
    Root deployment directory (default: C:\ApparelERP).
.PARAMETER BackendEnvFile
    Path to backend.env containing SPRING_DATASOURCE_*, JWT_SECRET, ERP_INIT_ADMIN_*, ERP_UPLOAD_DIR.
#>
[CmdletBinding()]
param(
    [string]$NssmPath = "C:\Tools\nssm\nssm.exe",
    [string]$JavaExe = "",
    [string]$NginxExe = "C:\nginx\nginx.exe",
    [string]$DeployRoot = "C:\ApparelERP",
    [string]$BackendEnvFile = "C:\ApparelERP\scripts\backend.env"
)

$ErrorActionPreference = "Stop"

function Resolve-ExecutablePath {
    param(
        [string]$PreferredPath,
        [string]$CommandName,
        [string]$Label
    )

    if (-not [string]::IsNullOrWhiteSpace($PreferredPath) -and (Test-Path -LiteralPath $PreferredPath)) {
        return $PreferredPath
    }
    $cmd = Get-Command $CommandName -ErrorAction SilentlyContinue
    if ($null -ne $cmd) {
        return $cmd.Source
    }
    throw "$Label executable not found. Checked '$PreferredPath' and PATH ('$CommandName')."
}

function Invoke-Nssm {
    param(
        [string]$NssmExe,
        [string[]]$Arguments
    )

    $output = & $NssmExe @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "nssm $($Arguments -join ' ') failed (exit code $LASTEXITCODE): $(($output | Out-String).Trim())"
    }
}

function Import-BackendEnvEntries {
    param([string]$Path)

    if (-not (Test-Path -LiteralPath $Path)) {
        throw "Backend environment file not found: $Path. Copy scripts\backend.env.example to $Path and configure real values first."
    }

    $entries = New-Object System.Collections.Generic.List[string]
    $requiredKeys = @(
        "SPRING_DATASOURCE_URL",
        "SPRING_DATASOURCE_USERNAME",
        "SPRING_DATASOURCE_PASSWORD",
        "JWT_SECRET",
        "ERP_INIT_ADMIN_USERNAME",
        "ERP_INIT_ADMIN_PASSWORD",
        "ERP_UPLOAD_DIR"
    )
    $foundKeys = @{}

    $lines = Get-Content -LiteralPath $Path -Encoding UTF8
    foreach ($rawLine in $lines) {
        $line = $rawLine.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) {
            continue
        }
        $eqIndex = $line.IndexOf("=")
        if ($eqIndex -lt 1) {
            continue
        }
        $key = $line.Substring(0, $eqIndex).Trim()
        $val = $line.Substring($eqIndex + 1).Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'"))) {
            if ($val.Length -ge 2) {
                $val = $val.Substring(1, $val.Length - 2)
            }
        }
        if ($val.StartsWith("__REPLACE")) {
            throw "Placeholder value detected for '$key' in $Path. Replace all __REPLACE...__ placeholders before installing services."
        }
        $foundKeys[$key] = $val
        $entries.Add("$key=$val")
    }

    foreach ($req in $requiredKeys) {
        if (-not $foundKeys.ContainsKey($req) -or [string]::IsNullOrWhiteSpace($foundKeys[$req])) {
            throw "Required environment variable '$req' is missing or empty in $Path."
        }
    }

    if ($foundKeys["JWT_SECRET"].Length -lt 32) {
        throw "JWT_SECRET in $Path must be at least 32 characters long for HS256 security."
    }

    return $entries.ToArray()
}

try {
    $currentPrincipal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    if (-not $currentPrincipal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw "This script must be run from an elevated (Administrator) PowerShell session."
    }

    $resolvedNssm = Resolve-ExecutablePath -PreferredPath $NssmPath -CommandName "nssm.exe" -Label "NSSM"

    if ([string]::IsNullOrWhiteSpace($JavaExe) -and -not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
        $JavaExe = Join-Path $env:JAVA_HOME "bin\java.exe"
    }
    $resolvedJava = Resolve-ExecutablePath -PreferredPath $JavaExe -CommandName "java.exe" -Label "Java (JDK 21)"
    $resolvedNginx = Resolve-ExecutablePath -PreferredPath $NginxExe -CommandName "nginx.exe" -Label "Nginx for Windows"

    $backendDir = Join-Path $DeployRoot "backend"
    $frontendPublicDir = Join-Path $DeployRoot "frontend\public"
    $uploadsDir = Join-Path $DeployRoot "uploads"
    $backupsDir = Join-Path $DeployRoot "backups"
    $logsDir = Join-Path $DeployRoot "logs"
    $nginxDir = Join-Path $DeployRoot "nginx"
    $certsDir = Join-Path $DeployRoot "certs"

    foreach ($dir in @($backendDir, $frontendPublicDir, $uploadsDir, $backupsDir, $logsDir, $nginxDir, $certsDir)) {
        if (-not (Test-Path -LiteralPath $dir)) {
            $null = New-Item -ItemType Directory -Path $dir -Force
        }
    }

    $envEntries = Import-BackendEnvEntries -Path $BackendEnvFile

    # --------------------------------------------------------------------------
    # 1. Register / Update ApparelErpBackend
    # --------------------------------------------------------------------------
    $backendService = "ApparelErpBackend"
    $jarPath = Join-Path $backendDir "apparel-erp.jar"
    $backendArgs = "-Duser.timezone=UTC -jar `"$jarPath`""

    Write-Output "Configuring Windows Service '$backendService' ..."
    $existingBackend = Get-Service -Name $backendService -ErrorAction SilentlyContinue
    if ($null -eq $existingBackend) {
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("install", $backendService, $resolvedJava, $backendArgs)
    }
    else {
        if ($existingBackend.Status -ne "Stopped") {
            Stop-Service -Name $backendService -Force
            $existingBackend.WaitForStatus("Stopped", (New-TimeSpan -Seconds 30))
        }
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "Application", $resolvedJava)
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppParameters", $backendArgs)
    }

    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "DisplayName", "Apparel ERP Backend (Spring Boot)")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "Description", "Apparel Retail ERP Spring Boot Monolith API (JDK 21, UTC locked).")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppDirectory", $backendDir)
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "Start", "SERVICE_AUTO_START")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppStdout", (Join-Path $logsDir "backend-stdout.log"))
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppStderr", (Join-Path $logsDir "backend-stderr.log"))
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppStdoutCreationDisposition", "4")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppStderrCreationDisposition", "4")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppRotateFiles", "1")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppRotateOnline", "1")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppRotateSeconds", "86400")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppRotateBytes", "10485760")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppExit", "Default", "Restart")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $backendService, "AppRestartDelay", "5000")

    # Inject environment variables (SPRING_DATASOURCE_*, JWT_SECRET, ERP_INIT_ADMIN_*, ERP_UPLOAD_DIR)
    $envArgs = @("set", $backendService, "AppEnvironmentExtra") + $envEntries
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments $envArgs

    Write-Output "Configured '$backendService' successfully."

    # --------------------------------------------------------------------------
    # 2. Register / Update ApparelErpNginx
    # --------------------------------------------------------------------------
    $nginxService = "ApparelErpNginx"
    $nginxWorkDir = Split-Path -Path $resolvedNginx -Parent
    $nginxConfPath = Join-Path $nginxDir "nginx.conf"
    $nginxArgs = "-p `"$nginxWorkDir`" -c `"$nginxConfPath`" -g `"daemon off;`""

    Write-Output "Configuring Windows Service '$nginxService' ..."
    $existingNginx = Get-Service -Name $nginxService -ErrorAction SilentlyContinue
    if ($null -eq $existingNginx) {
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("install", $nginxService, $resolvedNginx, $nginxArgs)
    }
    else {
        if ($existingNginx.Status -ne "Stopped") {
            Stop-Service -Name $nginxService -Force
            $existingNginx.WaitForStatus("Stopped", (New-TimeSpan -Seconds 30))
        }
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "Application", $resolvedNginx)
        Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppParameters", $nginxArgs)
    }

    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "DisplayName", "Apparel ERP Reverse Proxy (Nginx)")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "Description", "Nginx for Windows serving Apparel ERP Nuxt SPA, /uploads/, and reverse proxying /api/ to 127.0.0.1:8080.")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppDirectory", $nginxWorkDir)
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "Start", "SERVICE_AUTO_START")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppStdout", (Join-Path $logsDir "nginx-stdout.log"))
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppStderr", (Join-Path $logsDir "nginx-stderr.log"))
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppStdoutCreationDisposition", "4")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppStderrCreationDisposition", "4")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppRotateFiles", "1")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppRotateOnline", "1")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppRotateSeconds", "86400")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppRotateBytes", "10485760")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppExit", "Default", "Restart")
    Invoke-Nssm -NssmExe $resolvedNssm -Arguments @("set", $nginxService, "AppRestartDelay", "5000")

    Write-Output "Configured '$nginxService' successfully."
    Write-Output ""
    Write-Output "Next steps:"
    Write-Output "  1. Ensure '$nginxConfPath' is generated from scripts\nginx.conf.template and SSL certs exist in '$certsDir'."
    Write-Output "  2. Run scripts\deploy_release.ps1 to build and deploy the Fat JAR and frontend static bundle."
}
catch {
    Write-Error "Service installation failed: $($_.Exception.Message)"
    exit 1
}
