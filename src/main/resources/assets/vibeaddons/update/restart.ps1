# Finishes an update once the game has closed: swaps the jars, then (with -Launcher) reopens the instance in Prism.
# Prism quits together with the game when its own window is closed. A launch sent while it is still quitting can be
# lost, so this waits for the old Prism to be gone, or to clearly be staying open, before launching.
param(
   [int]$GamePid,
   [string]$Old,
   [string]$Pending,
   [string]$Final,
   [string]$Launcher,
   [int]$LauncherPid,
   [string]$Instance
)

function Log($text) { Write-Output ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss.fff') + ' ' + $text) }

function Running($id) { [bool](Get-Process -Id $id -ErrorAction SilentlyContinue) }

Log "Waiting for the game ($GamePid) to close"
$end = (Get-Date).AddSeconds(60)
while ((Running $GamePid) -and (Get-Date) -lt $end) { Start-Sleep -Milliseconds 200 }

# The old jar can stay locked for a moment (antivirus). Never install the new one next to it: two copies break the game.
for ($i = 0; $i -lt 50 -and (Test-Path -LiteralPath $Old); $i++) {
   Remove-Item -LiteralPath $Old -Force -ErrorAction SilentlyContinue
   if (Test-Path -LiteralPath $Old) { Start-Sleep -Milliseconds 200 }
}
if (Test-Path -LiteralPath $Old) {
   Log "Couldn't delete $Old, keeping the old version"
} else {
   try {
      Move-Item -LiteralPath $Pending -Destination $Final -Force -ErrorAction Stop
      Log "Installed $Final"
   } catch {
      Log "Couldn't install the new version: $_"
   }
}

if (-not $Launcher) {
   Log 'Not reopening the game'
   exit
}

# Give Prism time to notice that the game closed: it won't launch an instance it thinks is running.
Start-Sleep -Milliseconds 1500
$end = (Get-Date).AddSeconds(15)
while ((Get-Date) -lt $end) {
   $prism = Get-Process -Id $LauncherPid -ErrorAction SilentlyContinue
   if (-not $prism) { Log 'Prism has quit'; break }
   if ($prism.MainWindowHandle -ne 0) { Log 'Prism is staying open'; break }
   Start-Sleep -Milliseconds 200
}

$name = [IO.Path]::GetFileNameWithoutExtension($Launcher)
for ($try = 1; $try -le 3; $try++) {
   Log "Launching '$Instance' with $Launcher (try $try)"
   try {
      Start-Process -FilePath $Launcher -ArgumentList "--launch `"$Instance`"" -WorkingDirectory (Split-Path -Parent $Launcher) -ErrorAction Stop
   } catch {
      Log "Launch failed: $_"
   }
   Start-Sleep -Seconds 5
   if (Get-Process -Name $name -ErrorAction SilentlyContinue) { Log 'Prism is running'; break }
   Log "Prism isn't running"
}
