# Waking your PC from anywhere: the wake relay

Moonbeam can wake a sleeping PC before it connects. On your home network that just works. From
outside it (mobile data, someone else's Wi-Fi) the wake packet can't reach your PC on its own, so
you need a **wake relay**: a small, always-on device at home that receives the packet over a VPN
and passes it on to your home network.

This guide sets one up with [Tailscale](https://tailscale.com) as the VPN and either a
**Raspberry Pi** (or any Linux machine) or a **Windows PC** as the relay.

```
Phone (Moonbeam) --Tailscale, UDP 9--> Relay at home --broadcast--> Your PC wakes up
                 <------------- Moonbeam connects to the PC over Tailscale ------------->
```

## What you need

- A PC that wakes from sleep with a Wake-on-LAN "magic packet" (step 1).
- An always-on device on the same home network: a Raspberry Pi (a Zero 2 W is plenty), another
  Linux machine, or a Windows PC that never sleeps.
- Tailscale on your phone, the relay and your PC, all signed in to the same account.
- Moonbeam 0.1.12 or later.

No router settings or port forwarding are needed.

## 1. Make sure your PC can be woken

Get this working first: everything else depends on it.

**In the BIOS/UEFI** (names vary by maker): turn on **Wake on LAN**, **Power On By PCI-E** or
**Resume by PCI-E device**. If there is an **ErP** or **deep sleep** option, turn it off.

**In Windows**, Device Manager → Network adapters → your **wired** adapter → Properties:

- **Power Management** tab: tick **Allow this device to wake the computer** and
  **Only allow a magic packet to wake the computer**.
- **Advanced** tab: make sure **Wake on Magic Packet** is **Enabled**. On Realtek adapters, set
  **Green Ethernet**, **Power Saving Mode** and **Gigabit Lite** to **Disabled**: these make
  waking unreliable (it works sometimes and not others).

If the PC hibernates after a while asleep, stop that, because waking from hibernation needs more
than sleep does. In an Administrator PowerShell:

```powershell
powercfg /change hibernate-timeout-ac 0
```

**Find the PC's MAC address:** run `ipconfig /all` and note the **Physical Address** of the
wired adapter, e.g. `AA-BB-CC-DD-EE-FF`.

Wake-on-LAN works best over a wired connection. Waking over Wi-Fi is unreliable or unsupported
on most PCs.

## 2. Put Tailscale on the relay

Install Tailscale on the relay and sign in with the same account as your phone and PC.

- **Raspberry Pi / Linux:** `curl -fsSL https://tailscale.com/install.sh | sh`, then `sudo tailscale up`
- **Windows:** install it from [tailscale.com/download](https://tailscale.com/download)

Note the relay's Tailscale IP address (it starts with `100.`):
`tailscale ip -4` on Linux, or click the Tailscale icon in the Windows system tray.

In the [Tailscale admin console](https://login.tailscale.com/admin/machines), open the **⋯** menu
next to the relay and choose **Disable key expiry**, so it doesn't drop off your network every
few months. Do the same for your PC.

You'll also need your home network's **broadcast address**. For most home networks it is the
router's address with the last number changed to 255: router `192.168.1.254` gives
`192.168.1.255`, router `192.168.0.1` gives `192.168.0.255`.

## 3a. Relay on a Raspberry Pi or Linux machine

The relay is one Python script, [`tools/wake-relay/wake-relay.py`](../tools/wake-relay/wake-relay.py),
run as a system service. Raspberry Pi OS already includes Python.

Download the script and the service file:

```bash
sudo curl -fsSL -o /usr/local/bin/wake-relay.py https://raw.githubusercontent.com/Lumotiverse/moonbeam-android/master/tools/wake-relay/wake-relay.py
sudo curl -fsSL -o /etc/systemd/system/wake-relay.service https://raw.githubusercontent.com/Lumotiverse/moonbeam-android/master/tools/wake-relay/wake-relay.service
```

Edit the service's `ExecStart` line with **your** relay's Tailscale IP, your PC's MAC address and
your broadcast address:

```bash
sudo nano /etc/systemd/system/wake-relay.service
```

```ini
ExecStart=/usr/bin/python3 /usr/local/bin/wake-relay.py --listen 100.x.y.z --mac AA:BB:CC:DD:EE:FF --broadcast 192.168.1.255
```

Save (Ctrl+O, Enter, Ctrl+X), then start it now and on every boot:

```bash
sudo systemctl daemon-reload && sudo systemctl enable --now wake-relay
```

The service runs as an unprivileged throwaway user that can use port 9 and nothing else.

**Test it.** Put the PC to sleep, wait a minute, then send a packet to the relay from the relay
itself (use your Tailscale IP and MAC):

```bash
sudo apt install -y wakeonlan
wakeonlan -i 100.x.y.z -p 9 AA:BB:CC:DD:EE:FF; sleep 1; journalctl -u wake-relay -n 5 --no-pager
```

The log should end with `relayed wake packet from 100.x.y.z`, and the PC should wake.

## 3b. Relay on a Windows PC

The relay is one PowerShell script, [`tools/wake-relay/wake-relay.ps1`](../tools/wake-relay/wake-relay.ps1).
Nothing else needs installing. The relay PC must stay on: set **Settings → System → Power → Sleep**
to **Never**.

> The Windows script hasn't yet been tested on a real Windows relay. If something doesn't work,
> please open an issue.

**Download it** to `C:\WakeRelay\wake-relay.ps1`. In PowerShell:

```powershell
New-Item -ItemType Directory -Force C:\WakeRelay | Out-Null
Invoke-WebRequest https://raw.githubusercontent.com/Lumotiverse/moonbeam-android/master/tools/wake-relay/wake-relay.ps1 -OutFile C:\WakeRelay\wake-relay.ps1
```

**Allow the packet through Windows Firewall**, on the Tailscale address only. In an
**Administrator** PowerShell, with your relay's Tailscale IP:

```powershell
New-NetFirewallRule -DisplayName "Moonbeam wake relay" -Direction Inbound -Protocol UDP -LocalPort 9 -LocalAddress 100.x.y.z -Action Allow
```

**Try it in a window first**, so you can see what it does (your values):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File C:\WakeRelay\wake-relay.ps1 -ListenAddress 100.x.y.z -Mac AA:BB:CC:DD:EE:FF -Broadcast 192.168.1.255
```

It should print `wake-relay listening on 100.x.y.z:9`. Set Moonbeam up (step 5), put the PC to
sleep and tap it in Moonbeam: the window should show `relayed wake packet from 100.…` and the PC
should wake. Press Ctrl+C to stop it.

**Make it start automatically** with Windows, before anyone signs in. In an **Administrator**
PowerShell (your values in the first line):

```powershell
$taskArgs = '-NoProfile -ExecutionPolicy Bypass -File C:\WakeRelay\wake-relay.ps1 -ListenAddress 100.x.y.z -Mac AA:BB:CC:DD:EE:FF -Broadcast 192.168.1.255'
$action   = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $taskArgs
$trigger  = New-ScheduledTaskTrigger -AtStartup
$settings = New-ScheduledTaskSettingsSet -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1) -ExecutionTimeLimit ([TimeSpan]::Zero) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
Register-ScheduledTask -TaskName 'Moonbeam wake relay' -Action $action -Trigger $trigger -Settings $settings -User 'SYSTEM' -RunLevel Highest
Start-ScheduledTask -TaskName 'Moonbeam wake relay'
```

To remove it later: `Unregister-ScheduledTask -TaskName 'Moonbeam wake relay'`.

## 4. Tailscale access rules

If you've never edited your Tailscale access rules, everything on your tailnet can already reach
everything else, so there is nothing to do.

If you have restricted them, your phone must be allowed to send **UDP port 9** to the relay. For
example, with the relay given the tag `tag:wakerelay` (admin console → **⋯** → **Edit ACL tags**):

```json
{
  "tagOwners": {
    "tag:wakerelay": ["autogroup:admin"],
  },
  "grants": [
    // Your own devices can reach each other (phone to PC for streaming)
    {"src": ["autogroup:member"], "dst": ["autogroup:self"], "ip": ["*"]},
    // Your own devices can send wake packets to the relay (and SSH to it)
    {"src": ["autogroup:member"], "dst": ["tag:wakerelay"], "ip": ["udp:9", "tcp:22"]},
  ],
}
```

## 5. Set up Moonbeam

1. Long-press your PC in Moonbeam and choose **Wake relay…**.
2. Enter the relay's Tailscale IP, e.g. `100.x.y.z`, and tap **Save**.
   (If your relay listens on another port, use `100.x.y.z:port`.)

Now, when the PC shows as offline, **tap it**. Moonbeam sends a wake packet straight away and
then one every 10 seconds, 4 in all, showing how many it has sent and how long it's been. As soon as the
PC answers, it connects. If there's no answer after 60 seconds, it stops and suggests checking Sunshine. Home-screen shortcuts to the PC wake it
the same way.

Expect 20–40 seconds from tap to connected: the PC has to wake, then Tailscale on the PC has to
reconnect.

## Troubleshooting

Check the relay's log first: `journalctl -u wake-relay -n 20 --no-pager` on Linux, or the window
you started it in on Windows.

| What you see | What it means |
| --- | --- |
| Moonbeam's packet count goes up, but the relay logs nothing | The packets aren't reaching the relay. Check Tailscale is connected on the phone, the relay address in Moonbeam, your access rules (step 4) and, on Windows, the firewall rule. |
| `ignored 102-byte packet from …` | The packet is for a different MAC address than the relay was given. Check `--mac` / `-Mac` against `ipconfig /all` on the PC. |
| `relayed wake packet` appears, but the PC doesn't wake | The relay is working; the PC isn't responding. Go back to step 1. Check that the lights on the PC's network port stay on while it sleeps. If they go out, the BIOS is cutting power to the network card. |
| `waiting to listen on …` keeps repeating | The relay's Tailscale address isn't up, or `--listen` / `-ListenAddress` is wrong. Check with `tailscale ip -4`. |
| The PC wakes, but Moonbeam gives up | Tailscale on the PC took too long to reconnect. Tap the PC again: it's awake, so it connects straight away. |
| It works if the PC has just gone to sleep, but not after hours | The PC is probably hibernating. See the `powercfg` command in step 1. |

## Security

- The relay only listens on its Tailscale address, which only devices on your tailnet can reach.
  Nothing is opened on your router.
- It only passes on a wake packet for the one MAC address you gave it. Anything else is ignored.
- The worst anyone on your tailnet can do with it is wake that PC.
