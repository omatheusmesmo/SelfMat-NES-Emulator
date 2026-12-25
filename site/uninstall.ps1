# Takes SelfMat NES out of Windows. Games, saves and settings stay where they are.
#
#   irm https://omatheusmesmo.github.io/selfmat-nes/uninstall.ps1 | iex
& {
    $ErrorActionPreference = 'Stop'
    $name = 'SelfMat NES'
    $folder = Join-Path $env:LOCALAPPDATA 'Programs\SelfMat NES'
    $program = Join-Path $folder 'selfmat-nes.exe'
    $classes = 'HKCU:\Software\Classes'

    if (Get-Process selfmat-nes -ErrorAction SilentlyContinue | Where-Object Path -eq $program) {
        throw "$name is open. Close it and try again"
    }
    Set-Location $env:TEMP
    if (Test-Path $program) {
        Remove-Item -Recurse -Force $folder
    } else {
        Write-Host "$name was not installed"
    }
    foreach ($place in 'Programs', 'Desktop') {
        Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path ([Environment]::GetFolderPath($place)) "$name.lnk")
    }
    foreach ($extension in '.nes', '.fds') {
        Remove-ItemProperty -ErrorAction SilentlyContinue "$classes\$extension\OpenWithProgids" 'SelfMatNES.Game'
    }
    foreach ($key in "$classes\SelfMatNES.Game", 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\SelfMatNES') {
        if (Test-Path $key) {
            Remove-Item -Recurse -Force $key
        }
    }
    Write-Host "$name is gone. Your games, saves and settings are where they were"
}
