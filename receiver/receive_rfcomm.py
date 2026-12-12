#!/usr/bin/env python3
"""Linux receiver for the app's "Send raw (RFCOMM)" button.

Pair the phone with this computer first, then run:
    sudo sdptool add --channel=1 SP        # advertise Serial Port on channel 1 (BlueZ)
    python3 receive_rfcomm.py [out.ics]

On BlueZ 5 you may need bluetoothd started with --compat for sdptool to work.
"""
import socket, sys

out_path = sys.argv[1] if len(sys.argv) > 1 else "calendar-events.ics"
srv = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM)
srv.bind((socket.BDADDR_ANY, 1))
srv.listen(1)
print("Waiting for phone on RFCOMM channel 1…")
conn, addr = srv.accept()
print("Connected:", addr[0])
buf = b""
while b"\n" not in buf:
    buf += conn.recv(1024)
header, buf = buf.split(b"\n", 1)
magic, size = header.decode().split()
assert magic == "CALBT", header
size = int(size)
while len(buf) < size:
    chunk = conn.recv(4096)
    if not chunk:
        break
    buf += chunk
conn.close(); srv.close()
open(out_path, "wb").write(buf[:size])
print(f"Saved {size} bytes to {out_path}")
