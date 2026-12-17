@echo off
setlocal EnableExtensions

set "SCRIPT_DIR=%~dp0"
set "TARGET_PS1=%SCRIPT_DIR%scripts\deploy_from_release.ps1"
set "HAS_ACTION=0"
set "HAS_NOPAUSE=0"
set "EXIT_CODE=1"

:PARSE_ARGS
if "%~1"=="" goto :CHECK_EMPTY_ARG
if /i "%~1"=="-Action" set "HAS_ACTION=1"
if /i "%~1"=="-NoPause" set "HAS_NOPAUSE=1"
shift
goto :PARSE_ARGS

:CHECK_EMPTY_ARG
if [%1]==[] goto :PARSE_DONE
shift
goto :PARSE_ARGS

:PARSE_DONE
rem Check Administrator privileges without relying on LanmanServer (net session)
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "if (([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) { exit 0 } else { exit 1 }" >nul 2>&1
if %ERRORLEVEL% EQU 0 goto :ELEVATED

if "%AE_ELEVATION_ATTEMPTED%"=="1" (
    echo [ERROR] Administrator privileges are still unavailable after UAC elevation attempt.
    set "EXIT_CODE=1"
    goto :FINISH
)

echo [INFO] Requesting Administrator privileges via UAC...
set "AE_SELF=%~f0"
set "AE_WD=%CD%"
set "AE_ARGS=%*"
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "try { $q=[char]34; $wd=$env:AE_WD; $self=$env:AE_SELF; $raw=$env:AE_ARGS; $argLine='/c set ' + $q + 'AE_ELEVATION_ATTEMPTED=1' + $q + ' && cd /d ' + $q + $wd + $q + ' && ' + $q + $self + $q; if (-not [string]::IsNullOrWhiteSpace($raw)) { $argLine += ' ' + $raw }; Start-Process -FilePath 'cmd.exe' -ArgumentList $argLine -WorkingDirectory $wd -Verb RunAs -ErrorAction Stop; exit 0 } catch { exit 1 }"
if %ERRORLEVEL% NEQ 0 goto :UAC_FAILED
exit /b 0

:UAC_FAILED
echo [ERROR] UAC elevation was cancelled or failed.
set "EXIT_CODE=1"
goto :FINISH

:ELEVATED
if not exist "%TARGET_PS1%" (
    echo [ERROR] Required script not found: "%TARGET_PS1%"
    echo [ERROR] Ensure the "scripts" folder is located in the same directory as ApparelERP_Deploy.bat.
    set "EXIT_CODE=1"
    goto :FINISH
)

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%TARGET_PS1%" %*
set "EXIT_CODE=%ERRORLEVEL%"

:FINISH
echo.
if "%EXIT_CODE%"=="0" (
    echo [OK] Apparel ERP Deployment finished successfully ^(Exit Code: 0^).
) else (
    echo [ERROR] Apparel ERP Deployment failed ^(Exit Code: %EXIT_CODE%^).
)

set "SKIP_PAUSE=0"
if "%HAS_ACTION%"=="1" if "%HAS_NOPAUSE%"=="1" set "SKIP_PAUSE=1"
if "%SKIP_PAUSE%"=="0" (
    pause
)

exit /b %EXIT_CODE%
