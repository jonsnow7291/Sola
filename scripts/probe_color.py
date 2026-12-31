#!/usr/bin/env python3
"""Sonda interactiva para bombillos LEDnetWF desde Linux (BlueZ + bleak).

Uso:  .venv/bin/python scripts/probe_color.py [MAC]
"""
import asyncio
import sys

from bleak import BleakClient, BleakScanner

MAC = "08:65:F0:25:56:13"
TX = "0000ff01-0000-1000-8000-00805f9b34fb"
RX = "0000ff02-0000-1000-8000-00805f9b34fb"

HELP = """\
  on | off             encender / apagar
  rgb R G B            color (0-255)
  blanco CALIDO FRIO   blanco (0-255)
  estado               consultar estado
  raw XX XX ...        payload en hex, sin cabecera ni checksum
  salir"""

seq = 0


def frame(data):
    """Añade checksum y la cabecera 00 seq 80 00 00 len len+1 cmd."""
    global seq
    seq = (seq + 1) & 0xFF
    payload = bytes(data) + bytes([sum(data) & 0xFF])
    cmd = 0x0A if data[0] == 0x81 else 0x0B
    return bytes([0, seq, 0x80, 0, 0, len(payload), len(payload) + 1, cmd]) + payload


def parse(line):
    name, *args = line.split()
    if name in ("on", "off") and not args:
        return [0x71, 0x23 if name == "on" else 0x24, 0x0F]
    if name == "rgb" and len(args) == 3:
        return [0x31, *bytes(map(int, args)), 0, 0, 0xF0, 0x0F]
    if name == "blanco" and len(args) == 2:
        return [0x31, 0, 0, 0, *bytes(map(int, args)), 0x0F, 0x0F]
    if name == "estado" and not args:
        return [0x81, 0x8A, 0x8B]
    if name == "raw" and args:
        data = bytes.fromhex("".join(args))
        if len(data) <= 253:
            return list(data)
    raise ValueError


def on_notify(_, data):
    print(f"\n  RX {data.hex(' ')}\n     {bytes(data[8:]).decode(errors='replace')}")


async def main():
    mac = sys.argv[1] if len(sys.argv) > 1 else MAC
    print(f"Buscando {mac}…")
    device = await BleakScanner.find_device_by_address(mac, timeout=20)
    if not device:
        sys.exit("No aparece. ¿Está la app del celular cerrada?")
    async with BleakClient(device) as client:
        await client.start_notify(RX, on_notify)
        print(HELP)
        while client.is_connected:
            try:
                line = (await asyncio.to_thread(input, "> ")).strip()
            except EOFError:
                break
            if line == "salir":
                break
            if not line:
                continue
            try:
                data = parse(line)
            except ValueError:
                print(HELP)
                continue
            out = frame(data)
            print(f"  TX {out.hex(' ')}")
            await client.write_gatt_char(TX, out, response=False)
            await asyncio.sleep(1)


if __name__ == "__main__":
    asyncio.run(main())
