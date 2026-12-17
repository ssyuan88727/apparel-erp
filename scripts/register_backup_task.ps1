<#
.SYNOPSIS
    Registers the Windows Task Scheduler job for Apparel ERP daily backup at 03:00.
.DESCRIPTION
    Compatible with Windows PowerShell 5.1. Must be executed as Administrator.
    Configures a daily 03:00 trigger running C:\ApparelERP\scripts\daily_backup.ps1
    with highest privileges in the background (whether user is logged on or not).
.PARAMETER TaskName
    Scheduled task name (default: ApparelERP-DailyBackup).
.PARAMETER ScriptPath
    Full path to daily_backup.ps1 (default: C:\ApparelERP\scripts\daily_backup.ps1).
.PARAMETER TriggerTime
    Daily trigger time in HH:mm format (default: 03:00).
.PARAMETER RunAsUser
    Account to execute the task (default: NT AUTHORITY\SYSTEM).
    If using a dedicated local/domain account with SQL Server Windows Auth, pass e.g. ".\erp_backup".
#>
[CmdletBinding()]
param(
    [string]$TaskName = "ApparelERP-DailyBackup",
    [string]$ScriptPath = "C:\ApparelERP\scripts\daily_backup.ps1",
    [string]$TriggerTime = "03:00",
    [string]$RunAsUser = "NT AUTHORITY\SYSTEM"
)

$ErrorActionPreference = "Stop"

try {
    $currentPrincipal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    if (-not $currentPrincipal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw "This script must be run from an elevated (Administrator) PowerShell session."
    }

    if (-not (Test-Path -LiteralPath $ScriptPath)) {
        throw "Backup script not found at: $ScriptPath. Copy scripts\daily_backup.ps1 to $ScriptPath first."
    }

    $workingDir = Split-Path -Path $ScriptPath -Parent
    $arguments = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$ScriptPath`""

    $action = New-ScheduledTaskAction `
        -Execute "powershell.exe" `
        -Argument $arguments `
        -WorkingDirectory $workingDir

    $trigger = New-ScheduledTaskTrigger -Daily -At $TriggerTime

    if ($RunAsUser -eq "NT AUTHORITY\SYSTEM" -or $RunAsUser -eq "SYSTEM") {
        $principal = New-ScheduledTaskPrincipal `
            -UserId "NT AUTHORITY\SYSTEM" `
            -LogonType ServiceAccount `
            -RunLevel Highest
    }
    else {
        $principal = New-ScheduledTaskPrincipal `
            -UserId $RunAsUser `
            -LogonType S4U `
            -RunLevel Highest
    }

    $settings = New-ScheduledTaskSettingsSet `
        -AllowStartIfOnBatteries `
        -DontStopIfGoingOnBatteries `
        -StartWhenAvailable `
        -ExecutionTimeLimit (New-TimeSpan -Hours 4) `
        -MultipleInstances IgnoreNew

    $null = Register-ScheduledTask `
        -TaskName $TaskName `
        -Description "Apparel ERP daily SQL Server full backup, verification, compression, and dual off-site sync (DB + uploads)." `
        -Action $action `
        -Trigger $trigger `
        -Principal $principal `
        -Settings $settings `
        -Force

    Write-Output "Scheduled task '$TaskName' registered successfully."
    Write-Output "  Schedule : Daily at $TriggerTime"
    Write-Output "  RunAs    : $RunAsUser (Highest privileges, background)"
    Write-Output "  Script   : $ScriptPath"
    Write-Output ""
    Write-Output "To run an immediate test:"
    Write-Output "  Start-ScheduledTask -TaskName `"$TaskName`""
}
catch {
    Write-Error "Failed to register scheduled task '$TaskName': $($_.Exception.Message)"
    exit 1
}
