<#
.SYNOPSIS
    Apparel ERP - Daily SQL Server Full Backup, Verification, Compression, and Dual Off-site Sync.
.DESCRIPTION
    Compatible with Windows PowerShell 5.1 and SQL Server Express / Standard.
    1. Executes SQL Server Full Backup (WITHOUT COMPRESSION for Express compatibility) + RESTORE VERIFYONLY.
    2. Compresses .bak with 7z.exe (preferred) or Compress-Archive, removes raw .bak, and cleans local backups older than retention days.
    3. Uploads compressed DB backup and syncs C:\ApparelERP\uploads\ to off-site encrypted storage via rclone.
    4. Sends failure alerts via Telegram Bot, Discord Webhook, or Email on any error.
.PARAMETER EnvFile
    Path to the key=value environment file (default: <ScriptDir>\backup.env).
#>
[CmdletBinding()]
param(
    [string]$EnvFile = (Join-Path $PSScriptRoot "backup.env")
)

$ErrorActionPreference = "Stop"

# Ensure TLS 1.2 for Invoke-RestMethod on Windows PowerShell 5.1
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Import-EnvFile {
    param([string]$Path)

    $config = @{}
    if (-not (Test-Path -LiteralPath $Path)) {
        throw "Backup configuration file not found: $Path. Copy scripts\backup.env.example to backup.env and configure it."
    }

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
        $config[$key] = $val
    }
    return $config
}

function Get-ConfigValue {
    param(
        [hashtable]$Config,
        [string]$Key,
        [string]$Default = ""
    )

    $envVal = [Environment]::GetEnvironmentVariable($Key)
    if (-not [string]::IsNullOrWhiteSpace($envVal)) {
        return $envVal
    }
    if ($Config.ContainsKey($Key) -and -not [string]::IsNullOrWhiteSpace($Config[$Key])) {
        return $Config[$Key]
    }
    return $Default
}

function Write-BackupLog {
    param(
        [string]$Message,
        [string]$Level = "INFO",
        [string]$LogFilePath = ""
    )

    $utcNow = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    $entry = "[$utcNow] [$Level] $Message"
    Write-Output $entry
    if (-not [string]::IsNullOrWhiteSpace($LogFilePath)) {
        Add-Content -LiteralPath $LogFilePath -Value $entry -Encoding UTF8
    }
}

function Send-FailureAlert {
    param(
        [hashtable]$Config,
        [string]$StepName,
        [string]$ErrorMessage,
        [string]$LogFilePath = ""
    )

    $provider = (Get-ConfigValue -Config $Config -Key "ALERT_PROVIDER" -Default "none").ToLowerInvariant()
    if ($provider -eq "none" -or [string]::IsNullOrWhiteSpace($provider)) {
        Write-BackupLog -Message "Alert provider is disabled (ALERT_PROVIDER=none)." -Level "WARN" -LogFilePath $LogFilePath
        return
    }

    $utcTime = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    $localTime = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss K")
    $hostName = $env:COMPUTERNAME

    $alertText = @(
        "[Apparel ERP] Daily Backup FAILED"
        "Host: $hostName"
        "Time (Local): $localTime"
        "Time (UTC): $utcTime"
        "Failed Step: $StepName"
        "Error: $ErrorMessage"
    ) -join "`n"

    try {
        switch ($provider) {
            "telegram" {
                $botToken = Get-ConfigValue -Config $Config -Key "TELEGRAM_BOT_TOKEN"
                $chatId = Get-ConfigValue -Config $Config -Key "TELEGRAM_CHAT_ID"
                if ([string]::IsNullOrWhiteSpace($botToken) -or $botToken.StartsWith("__REPLACE")) {
                    throw "TELEGRAM_BOT_TOKEN is not configured."
                }
                if ([string]::IsNullOrWhiteSpace($chatId) -or $chatId.StartsWith("__REPLACE")) {
                    throw "TELEGRAM_CHAT_ID is not configured."
                }

                $uri = "https://api.telegram.org/bot$botToken/sendMessage"
                $payload = @{
                    chat_id = $chatId
                    text    = $alertText
                } | ConvertTo-Json -Compress
                $utf8Bytes = [System.Text.Encoding]::UTF8.GetBytes($payload)
                $null = Invoke-RestMethod -Uri $uri -Method Post -ContentType "application/json; charset=utf-8" -Body $utf8Bytes -TimeoutSec 30
                Write-BackupLog -Message "Failure alert sent via Telegram Bot." -Level "INFO" -LogFilePath $LogFilePath
            }
            "discord" {
                $webhookUrl = Get-ConfigValue -Config $Config -Key "DISCORD_WEBHOOK_URL"
                if ([string]::IsNullOrWhiteSpace($webhookUrl) -or $webhookUrl.StartsWith("__REPLACE")) {
                    throw "DISCORD_WEBHOOK_URL is not configured."
                }

                # Discord content max length is 2000 characters
                $content = $alertText
                if ($content.Length -gt 1900) {
                    $content = $content.Substring(0, 1900) + "... (truncated)"
                }
                $payload = @{
                    content = $content
                } | ConvertTo-Json -Compress
                $utf8Bytes = [System.Text.Encoding]::UTF8.GetBytes($payload)
                $null = Invoke-RestMethod -Uri $webhookUrl -Method Post -ContentType "application/json; charset=utf-8" -Body $utf8Bytes -TimeoutSec 30
                Write-BackupLog -Message "Failure alert sent via Discord Webhook." -Level "INFO" -LogFilePath $LogFilePath
            }
            "email" {
                $smtpHost = Get-ConfigValue -Config $Config -Key "SMTP_HOST"
                $smtpPort = [int](Get-ConfigValue -Config $Config -Key "SMTP_PORT" -Default "587")
                $smtpUseSsl = (Get-ConfigValue -Config $Config -Key "SMTP_USE_SSL" -Default "true").ToLowerInvariant() -eq "true"
                $smtpUser = Get-ConfigValue -Config $Config -Key "SMTP_USERNAME"
                $smtpPass = Get-ConfigValue -Config $Config -Key "SMTP_PASSWORD"
                $emailFrom = Get-ConfigValue -Config $Config -Key "ALERT_EMAIL_FROM"
                $emailTo = Get-ConfigValue -Config $Config -Key "ALERT_EMAIL_TO"

                if ([string]::IsNullOrWhiteSpace($smtpHost) -or [string]::IsNullOrWhiteSpace($emailFrom) -or [string]::IsNullOrWhiteSpace($emailTo)) {
                    throw "SMTP_HOST, ALERT_EMAIL_FROM, and ALERT_EMAIL_TO are required for email alerts."
                }

                $mailParams = @{
                    SmtpServer = $smtpHost
                    Port       = $smtpPort
                    UseSsl     = $smtpUseSsl
                    From       = $emailFrom
                    To         = $emailTo
                    Subject    = "[Apparel ERP] Daily Backup FAILED on $hostName"
                    Body       = $alertText
                    Encoding   = [System.Text.Encoding]::UTF8
                }
                if (-not [string]::IsNullOrWhiteSpace($smtpUser) -and -not $smtpUser.StartsWith("__REPLACE")) {
                    $securePass = ConvertTo-SecureString $smtpPass -AsPlainText -Force
                    $mailParams["Credential"] = New-Object System.Management.Automation.PSCredential($smtpUser, $securePass)
                }
                Send-MailMessage @mailParams
                Write-BackupLog -Message "Failure alert sent via Email." -Level "INFO" -LogFilePath $LogFilePath
            }
            default {
                throw "Unsupported ALERT_PROVIDER '$provider'. Supported values: telegram, discord, email, none."
            }
        }
    }
    catch {
        Write-BackupLog -Message "Failed to deliver alert via '$provider': $($_.Exception.Message)" -Level "ERROR" -LogFilePath $LogFilePath
    }
}

function Invoke-SqlCmdQuery {
    param(
        [string]$SqlCmdPath,
        [string]$ServerInstance,
        [bool]$UseWindowsAuth,
        [string]$Username,
        [string]$Password,
        [string]$ExtraArgs,
        [string]$Query,
        [string]$StepLabel
    )

    $argsList = @("-S", $ServerInstance, "-b")
    if ($UseWindowsAuth) {
        $argsList += "-E"
    }
    else {
        if ([string]::IsNullOrWhiteSpace($Username) -or $Username.StartsWith("__REPLACE")) {
            throw "SQL_USERNAME must be configured when SQL_USE_WINDOWS_AUTH=false."
        }
        if ([string]::IsNullOrWhiteSpace($Password) -or $Password.StartsWith("__REPLACE")) {
            throw "SQL_PASSWORD must be configured when SQL_USE_WINDOWS_AUTH=false."
        }
        $argsList += @("-U", $Username, "-P", $Password)
    }

    if (-not [string]::IsNullOrWhiteSpace($ExtraArgs)) {
        $splitArgs = $ExtraArgs -split "\s+"
        foreach ($arg in $splitArgs) {
            if (-not [string]::IsNullOrWhiteSpace($arg)) {
                $argsList += $arg
            }
        }
    }

    $argsList += @("-Q", $Query)

    $output = & $SqlCmdPath @argsList 2>&1
    $exitCode = $LASTEXITCODE
    if ($exitCode -ne 0) {
        $detail = ($output | Out-String).Trim()
        throw "$StepLabel failed (sqlcmd exit code $exitCode): $detail"
    }
    return ($output | Out-String).Trim()
}

$config = @{}
$currentStep = "Initialization"
$logFile = ""
$bakFile = ""

try {
    # Load configuration
    $config = Import-EnvFile -Path $EnvFile

    $sqlServer = Get-ConfigValue -Config $config -Key "SQL_SERVER_INSTANCE" -Default "127.0.0.1,1433"
    $dbName = Get-ConfigValue -Config $config -Key "SQL_DATABASE_NAME" -Default "ApparelERP"
    $useWinAuth = (Get-ConfigValue -Config $config -Key "SQL_USE_WINDOWS_AUTH" -Default "true").ToLowerInvariant() -eq "true"
    $sqlUser = Get-ConfigValue -Config $config -Key "SQL_USERNAME"
    $sqlPass = Get-ConfigValue -Config $config -Key "SQL_PASSWORD"
    $sqlCmdExtra = Get-ConfigValue -Config $config -Key "SQLCMD_EXTRA_ARGS"
    $sqlCmdPath = Get-ConfigValue -Config $config -Key "SQLCMD_PATH" -Default "sqlcmd"

    $backupDir = Get-ConfigValue -Config $config -Key "BACKUP_DIR" -Default "C:\ApparelERP\backups"
    $uploadsDir = Get-ConfigValue -Config $config -Key "UPLOADS_DIR" -Default "C:\ApparelERP\uploads"
    $logDir = Get-ConfigValue -Config $config -Key "LOG_DIR" -Default "C:\ApparelERP\logs"
    $retentionDays = [int](Get-ConfigValue -Config $config -Key "LOCAL_RETENTION_DAYS" -Default "7")

    $sevenZipPath = Get-ConfigValue -Config $config -Key "SEVEN_ZIP_PATH" -Default "C:\Program Files\7-Zip\7z.exe"
    $rclonePath = Get-ConfigValue -Config $config -Key "RCLONE_PATH" -Default "rclone.exe"
    $rcloneConfig = Get-ConfigValue -Config $config -Key "RCLONE_CONFIG_PATH"
    $rcloneDbRemote = Get-ConfigValue -Config $config -Key "RCLONE_DB_REMOTE"
    $rcloneUploadsRemote = Get-ConfigValue -Config $config -Key "RCLONE_UPLOADS_REMOTE"
    $rcloneUploadsMode = (Get-ConfigValue -Config $config -Key "RCLONE_UPLOADS_MODE" -Default "sync").ToLowerInvariant()

    if ($rcloneUploadsMode -ne "sync" -and $rcloneUploadsMode -ne "copy") {
        throw "RCLONE_UPLOADS_MODE must be 'sync' or 'copy' (got '$rcloneUploadsMode')."
    }

    foreach ($dir in @($backupDir, $logDir)) {
        if (-not (Test-Path -LiteralPath $dir)) {
            $null = New-Item -ItemType Directory -Path $dir -Force
        }
    }

    $timestamp = (Get-Date).ToString("yyyyMMdd_HHmmss")
    $logFile = Join-Path $logDir ("daily_backup_" + (Get-Date).ToString("yyyyMMdd") + ".log")
    $bakFile = Join-Path $backupDir ("{0}_{1}.bak" -f $dbName, $timestamp)
    $escapedBakPath = $bakFile.Replace("'", "''")
    $escapedDbName = $dbName.Replace("]", "]]")

    Write-BackupLog -Message "=== Starting Apparel ERP daily backup (DB: $dbName, Server: $sqlServer) ===" -LogFilePath $logFile

    # --------------------------------------------------------------------------
    # Step 1: SQL Server Full Backup (NO COMPRESSION for Express compatibility) + VERIFYONLY
    # --------------------------------------------------------------------------
    $currentStep = "Step 1a - SQL Server Full Backup"
    Write-BackupLog -Message "Executing full backup to $bakFile ..." -LogFilePath $logFile

    $backupSql = "BACKUP DATABASE [$escapedDbName] TO DISK = N'$escapedBakPath' WITH FORMAT, INIT, CHECKSUM, STATS = 10;"
    $backupOut = Invoke-SqlCmdQuery `
        -SqlCmdPath $sqlCmdPath `
        -ServerInstance $sqlServer `
        -UseWindowsAuth $useWinAuth `
        -Username $sqlUser `
        -Password $sqlPass `
        -ExtraArgs $sqlCmdExtra `
        -Query $backupSql `
        -StepLabel $currentStep
    Write-BackupLog -Message "Backup completed: $backupOut" -LogFilePath $logFile

    if (-not (Test-Path -LiteralPath $bakFile)) {
        throw "Expected backup file was not created: $bakFile"
    }

    $currentStep = "Step 1b - SQL Server RESTORE VERIFYONLY"
    Write-BackupLog -Message "Verifying backup integrity with RESTORE VERIFYONLY ..." -LogFilePath $logFile

    $verifySql = "RESTORE VERIFYONLY FROM DISK = N'$escapedBakPath' WITH CHECKSUM;"
    $verifyOut = Invoke-SqlCmdQuery `
        -SqlCmdPath $sqlCmdPath `
        -ServerInstance $sqlServer `
        -UseWindowsAuth $useWinAuth `
        -Username $sqlUser `
        -Password $sqlPass `
        -ExtraArgs $sqlCmdExtra `
        -Query $verifySql `
        -StepLabel $currentStep
    Write-BackupLog -Message "Backup verification passed: $verifyOut" -LogFilePath $logFile

    # --------------------------------------------------------------------------
    # Step 2: External Compression (7z.exe preferred, Compress-Archive fallback) & Cleanup
    # --------------------------------------------------------------------------
    $currentStep = "Step 2a - Compress Backup File"
    $archiveFile = ""
    $resolved7z = $null
    if (Test-Path -LiteralPath $sevenZipPath) {
        $resolved7z = $sevenZipPath
    }
    else {
        $cmd7z = Get-Command "7z.exe" -ErrorAction SilentlyContinue
        if ($null -ne $cmd7z) {
            $resolved7z = $cmd7z.Source
        }
    }

    if (-not [string]::IsNullOrWhiteSpace($resolved7z)) {
        $archiveFile = Join-Path $backupDir ("{0}_{1}.7z" -f $dbName, $timestamp)
        Write-BackupLog -Message "Compressing with 7-Zip ($resolved7z) to $archiveFile ..." -LogFilePath $logFile
        $zipOut = & $resolved7z a -t7z -mx=5 -mmt=on $archiveFile $bakFile 2>&1
        if ($LASTEXITCODE -ne 0) {
            throw "7z.exe compression failed (exit code $LASTEXITCODE): $(($zipOut | Out-String).Trim())"
        }
    }
    else {
        $archiveFile = Join-Path $backupDir ("{0}_{1}.zip" -f $dbName, $timestamp)
        Write-BackupLog -Message "7z.exe not found; falling back to Compress-Archive to $archiveFile ..." -LogFilePath $logFile
        Compress-Archive -LiteralPath $bakFile -DestinationPath $archiveFile -CompressionLevel Optimal -Force
    }

    if (-not (Test-Path -LiteralPath $archiveFile)) {
        throw "Compressed archive was not created: $archiveFile"
    }
    $archiveInfo = Get-Item -LiteralPath $archiveFile
    if ($archiveInfo.Length -le 0) {
        throw "Compressed archive is empty (0 bytes): $archiveFile"
    }

    $currentStep = "Step 2b - Remove Raw .bak & Local Retention Cleanup"
    Remove-Item -LiteralPath $bakFile -Force
    $bakFile = ""
    Write-BackupLog -Message "Removed raw .bak file; compressed archive size: $($archiveInfo.Length) bytes." -LogFilePath $logFile

    $cutoffDate = (Get-Date).AddDays(-$retentionDays)
    $oldFiles = Get-ChildItem -LiteralPath $backupDir -File | Where-Object {
        ($_.Extension -eq ".7z" -or $_.Extension -eq ".zip") -and $_.LastWriteTime -lt $cutoffDate
    }
    foreach ($old in $oldFiles) {
        Remove-Item -LiteralPath $old.FullName -Force
        Write-BackupLog -Message "Cleaned up expired local backup: $($old.Name)" -LogFilePath $logFile
    }

    # --------------------------------------------------------------------------
    # Step 3: Dual Off-site Sync (DB Archive + Product Uploads Directory)
    # --------------------------------------------------------------------------
    $rcloneBaseArgs = @()
    if (-not [string]::IsNullOrWhiteSpace($rcloneConfig)) {
        if (-not (Test-Path -LiteralPath $rcloneConfig)) {
            throw "Configured RCLONE_CONFIG_PATH does not exist: $rcloneConfig"
        }
        $rcloneBaseArgs += @("--config", $rcloneConfig)
    }

    $currentStep = "Step 3a - Off-site DB Backup Upload (rclone copy)"
    if ([string]::IsNullOrWhiteSpace($rcloneDbRemote)) {
        throw "RCLONE_DB_REMOTE is not configured in $EnvFile."
    }
    Write-BackupLog -Message "Uploading DB archive to $rcloneDbRemote ..." -LogFilePath $logFile
    $rcloneDbArgs = $rcloneBaseArgs + @("copy", $archiveFile, $rcloneDbRemote, "--stats-one-line", "--log-level", "NOTICE")
    $rcloneDbOut = & $rclonePath @rcloneDbArgs 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "rclone DB upload failed (exit code $LASTEXITCODE): $(($rcloneDbOut | Out-String).Trim())"
    }
    Write-BackupLog -Message "Off-site DB archive upload completed." -LogFilePath $logFile

    $currentStep = "Step 3b - Off-site Product Uploads Sync (rclone $rcloneUploadsMode)"
    if ([string]::IsNullOrWhiteSpace($rcloneUploadsRemote)) {
        throw "RCLONE_UPLOADS_REMOTE is not configured in $EnvFile."
    }
    if (-not (Test-Path -LiteralPath $uploadsDir)) {
        Write-BackupLog -Message "Uploads directory '$uploadsDir' does not exist yet; creating empty directory before sync." -Level "WARN" -LogFilePath $logFile
        $null = New-Item -ItemType Directory -Path $uploadsDir -Force
    }
    Write-BackupLog -Message "Syncing uploads directory '$uploadsDir' to $rcloneUploadsRemote (mode: $rcloneUploadsMode) ..." -LogFilePath $logFile
    $rcloneUploadsArgs = $rcloneBaseArgs + @($rcloneUploadsMode, $uploadsDir, $rcloneUploadsRemote, "--stats-one-line", "--log-level", "NOTICE")
    $rcloneUploadsOut = & $rclonePath @rcloneUploadsArgs 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "rclone uploads $rcloneUploadsMode failed (exit code $LASTEXITCODE): $(($rcloneUploadsOut | Out-String).Trim())"
    }
    Write-BackupLog -Message "Off-site product uploads $rcloneUploadsMode completed." -LogFilePath $logFile

    Write-BackupLog -Message "=== Apparel ERP daily backup & off-site sync SUCCEEDED ===" -LogFilePath $logFile
    exit 0
}
catch {
    $errMsg = $_.Exception.Message
    Write-BackupLog -Message "Backup FAILED at [$currentStep]: $errMsg" -Level "ERROR" -LogFilePath $logFile

    # Best-effort cleanup of leftover raw .bak on failure to avoid filling disk
    if (-not [string]::IsNullOrWhiteSpace($bakFile) -and (Test-Path -LiteralPath $bakFile)) {
        try {
            Remove-Item -LiteralPath $bakFile -Force -ErrorAction SilentlyContinue
        }
        catch {
            # Ignore cleanup error
        }
    }

    Send-FailureAlert -Config $config -StepName $currentStep -ErrorMessage $errMsg -LogFilePath $logFile
    exit 1
}
