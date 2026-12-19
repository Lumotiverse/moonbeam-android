<#
.SYNOPSIS
  Moonbeam wake relay for Windows.

.DESCRIPTION
  Listens for Wake-on-LAN packets arriving over a VPN such as Tailscale and re-broadcasts them
  on the home network, so Moonbeam can wake a PC from outside the home. Only packets that wake
  the allowed MAC address are passed on; anything else is ignored.

  -ListenAddress must be this machine's VPN address (its Tailscale IP). Never use 0.0.0.0:
  the relay would hear its own broadcasts on the home network and pass them on again, endlessly.

  See docs/WAKE_RELAY.md for setup.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File wake-relay.ps1 -ListenAddress 100.x.y.z -Mac AA:BB:CC:DD:EE:FF -Broadcast 192.168.1.255
#>
param(
    [Parameter(Mandatory = $true)] [string] $ListenAddress,
    [Parameter(Mandatory = $true)] [string] $Mac,
    [int] $Port = 9,
    [string[]] $Broadcast = @()
)

$ErrorActionPreference = 'Stop'

if ($ListenAddress -in @('0.0.0.0', '::', '')) {
    throw "ListenAddress must be this machine's VPN address, not a wildcard (it would loop)"
}

$hex = ($Mac -replace '[^0-9A-Fa-f]', '')
if ($hex.Length -ne 12) { throw "Not a MAC address: $Mac" }
$macBytes = [byte[]](0..5 | ForEach-Object { [Convert]::ToByte($hex.Substring($_ * 2, 2), 16) })

$expectedList = New-Object System.Collections.Generic.List[byte]
1..6 | ForEach-Object { $expectedList.Add(0xFF) }
1..16 | ForEach-Object { $expectedList.AddRange($macBytes) }
$expected = [Convert]::ToBase64String($expectedList.ToArray())

$targets = @($Broadcast + '255.255.255.255' | Select-Object -Unique)

# Tailscale may not be up yet at startup: keep trying until its address exists.
$listenEndpoint = New-Object System.Net.IPEndPoint ([System.Net.IPAddress]::Parse($ListenAddress)), $Port
while ($true) {
    try {
        $rx = New-Object System.Net.Sockets.UdpClient $listenEndpoint
        break
    } catch {
        Write-Host "waiting to listen on ${ListenAddress}:$Port ($($_.Exception.Message))"
        Start-Sleep -Seconds 10
    }
}

$tx = New-Object System.Net.Sockets.UdpClient
$tx.EnableBroadcast = $true
Write-Host "wake-relay listening on ${ListenAddress}:$Port"

$last = [DateTime]::MinValue
while ($true) {
    $remote = New-Object System.Net.IPEndPoint ([System.Net.IPAddress]::Any), 0
    $data = $rx.Receive([ref] $remote)

    if ([Convert]::ToBase64String($data) -ne $expected) {
        Write-Host "ignored $($data.Length)-byte packet from $($remote.Address)"
        continue
    }
    if (((Get-Date) - $last).TotalSeconds -lt 2) { continue }
    $last = Get-Date

    for ($i = 0; $i -lt 3; $i++) {
        foreach ($target in $targets) {
            try { [void] $tx.Send($data, $data.Length, $target, 9) }
            catch { Write-Host "could not send to ${target}: $($_.Exception.Message)" }
        }
    }
    Write-Host "relayed wake packet from $($remote.Address)"
}
