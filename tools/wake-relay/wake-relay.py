#!/usr/bin/env python3
"""Moonbeam wake relay.

Listens for Wake-on-LAN packets arriving over a VPN such as Tailscale and re-broadcasts them
on the home network, so Moonbeam can wake a PC from outside the home. Only packets that wake
the allowed MAC address are passed on; anything else is ignored.

Usage:
  wake-relay.py --listen 100.x.y.z --mac AA:BB:CC:DD:EE:FF [--broadcast 192.168.1.255]

--listen must be this machine's VPN address (its Tailscale IP). Never use 0.0.0.0: the relay
would hear its own broadcasts on the home network and pass them on again, endlessly.

See docs/WAKE_RELAY.md for setup.
"""
import argparse
import re
import socket
import sys
import time


def parse_mac(text):
    digits = re.sub(r"[^0-9A-Fa-f]", "", text)
    if len(digits) != 12:
        raise argparse.ArgumentTypeError(f"not a MAC address: {text}")
    return bytes.fromhex(digits)


def main():
    parser = argparse.ArgumentParser(description="Moonbeam wake relay")
    parser.add_argument("--listen", required=True,
                        help="this machine's VPN (Tailscale) IP address to listen on")
    parser.add_argument("--mac", required=True, type=parse_mac,
                        help="MAC address of the PC to wake, e.g. AA:BB:CC:DD:EE:FF")
    parser.add_argument("--port", type=int, default=9,
                        help="UDP port to listen on (default 9, what Moonbeam sends to)")
    parser.add_argument("--broadcast", action="append", default=[],
                        help="broadcast address to send to, e.g. 192.168.1.255 "
                             "(repeatable; 255.255.255.255 is always included)")
    args = parser.parse_args()

    if args.listen in ("0.0.0.0", "::", ""):
        sys.exit("--listen must be this machine's VPN address, not a wildcard (it would loop)")

    expected = b"\xff" * 6 + args.mac * 16
    targets = [(addr, 9) for addr in dict.fromkeys(args.broadcast + ["255.255.255.255"])]

    rx = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    # The VPN may not be up yet at boot: keep trying until its address exists.
    while True:
        try:
            rx.bind((args.listen, args.port))
            break
        except OSError as e:
            print(f"waiting to listen on {args.listen}:{args.port} ({e})", flush=True)
            time.sleep(10)

    tx = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    tx.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    print(f"wake-relay listening on {args.listen}:{args.port}", flush=True)

    last = 0.0
    while True:
        data, (src, _) = rx.recvfrom(1024)
        if data != expected:
            print(f"ignored {len(data)}-byte packet from {src}", flush=True)
            continue
        if time.monotonic() - last < 2:
            continue
        last = time.monotonic()
        for _ in range(3):
            for target in targets:
                try:
                    tx.sendto(data, target)
                except OSError as e:
                    print(f"could not send to {target[0]}: {e}", flush=True)
        print(f"relayed wake packet from {src}", flush=True)


if __name__ == "__main__":
    main()
