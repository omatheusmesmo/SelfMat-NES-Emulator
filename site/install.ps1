# Installs SelfMat NES on Windows, for the current user and without being an administrator.
#
#   irm https://omatheusmesmo.github.io/selfmat-nes/install.ps1 | iex
#
# Run it again to update. To take the emulator out, use the list of installed apps of Windows, or:
#
#   irm https://omatheusmesmo.github.io/selfmat-nes/uninstall.ps1 | iex
& {
    $ErrorActionPreference = 'Stop'
    $ProgressPreference = 'SilentlyContinue'
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

    $name = 'SelfMat NES'
    $site = if ($env:SELFMAT_NES_SITE) { $env:SELFMAT_NES_SITE } else { 'https://omatheusmesmo.github.io/selfmat-nes' }
    $repository = 'omatheusmesmo/selfmat-nes'
    $folder = Join-Path $env:LOCALAPPDATA 'Programs\SelfMat NES'
    $program = Join-Path $folder 'selfmat-nes.exe'
    $classes = 'HKCU:\Software\Classes'

    if (-not [Environment]::Is64BitOperatingSystem) {
        throw "$name needs a 64-bit Windows"
    }
    if (Get-Process selfmat-nes -ErrorAction SilentlyContinue | Where-Object Path -eq $program) {
        throw "$name is open. Close it and try again"
    }

    $latest = [Net.HttpWebRequest]::Create("https://github.com/$repository/releases/latest")
    $answer = $latest.GetResponse()
    $version = $answer.ResponseUri.Segments[-1].TrimStart('v')
    $answer.Close()
    $file = "selfmat-nes-$version-windows-x64.zip"
    $download = "https://github.com/$repository/releases/download/v$version"
    $work = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid())
    New-Item -ItemType Directory $work | Out-Null

    try {
        Write-Host "Downloading $name $version"
        foreach ($wanted in "$download/$file", "$download/SHA256SUMS", "$site/icon.ico", "$site/uninstall.ps1") {
            Invoke-WebRequest -UseBasicParsing $wanted -OutFile (Join-Path $work ($wanted -split '/')[-1])
        }
        $sum = (Get-FileHash -Algorithm SHA256 "$work\$file").Hash
        if (-not (Select-String -Quiet -SimpleMatch "$sum  $file" "$work\SHA256SUMS")) {
            throw "The download of $file is damaged. Nothing was installed"
        }
        Expand-Archive "$work\$file" $work
        $package = Join-Path $work ([IO.Path]::GetFileNameWithoutExtension($file))
        if (-not (Test-Path "$package\selfmat-nes.exe")) {
            throw 'The package does not have the emulator. Nothing was installed'
        }
        Move-Item "$work\icon.ico", "$work\uninstall.ps1" $package
        if (Test-Path $folder) {
            if (-not (Test-Path $program)) {
                throw "$folder is not from this script. Nothing was installed"
            }
            Remove-Item -Recurse -Force $folder
        }
        New-Item -ItemType Directory -Force (Split-Path $folder) | Out-Null
        Move-Item $package $folder
    } finally {
        Remove-Item -Recurse -Force $work
    }

    $shell = New-Object -ComObject WScript.Shell
    foreach ($place in 'Programs', 'Desktop') {
        $shortcut = $shell.CreateShortcut((Join-Path ([Environment]::GetFolderPath($place)) "$name.lnk"))
        $shortcut.TargetPath = $program
        $shortcut.WorkingDirectory = $folder
        $shortcut.IconLocation = "$folder\icon.ico"
        $shortcut.Description = 'Play NES and Famicom Disk System games'
        $shortcut.Save()
    }

    New-Item -Force "$classes\SelfMatNES.Game\shell\open\command" -Value "`"$program`" `"%1`"" | Out-Null
    New-Item -Force "$classes\SelfMatNES.Game\DefaultIcon" -Value "$folder\icon.ico" | Out-Null
    Set-Item "$classes\SelfMatNES.Game" 'NES game'
    foreach ($extension in '.nes', '.fds') {
        New-Item -Force "$classes\$extension\OpenWithProgids" | Out-Null
        New-ItemProperty -Force "$classes\$extension\OpenWithProgids" 'SelfMatNES.Game' -Value '' | Out-Null
    }

    $entry = New-Item -Force 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\SelfMatNES'
    $values = @{
        DisplayName = $name
        DisplayVersion = $version
        DisplayIcon = "$folder\icon.ico"
        Publisher = 'omatheusmesmo'
        URLInfoAbout = 'https://omatheusmesmo.github.io/selfmat-nes/'
        InstallLocation = $folder
        UninstallString = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$folder\uninstall.ps1`""
    }
    foreach ($value in $values.GetEnumerator()) {
        New-ItemProperty $entry.PSPath $value.Key -Value $value.Value | Out-Null
    }
    foreach ($no in 'NoModify', 'NoRepair') {
        New-ItemProperty $entry.PSPath $no -Value 1 -PropertyType DWord | Out-Null
    }
    $size = [int]((Get-ChildItem $folder | Measure-Object Length -Sum).Sum / 1KB)
    New-ItemProperty $entry.PSPath EstimatedSize -Value $size -PropertyType DWord | Out-Null

    Write-Host "$name $version is installed. Open it from the Start menu or the desktop"
    Write-Host 'To take it out, use the list of installed apps of Windows'
}
