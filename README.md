# Sola

App Android (Compose) para bombillos LEDnetWF / Zengge por Bluetooth LE. Requiere Android 12+.

## Compilar

    ./gradlew testDebugUnitTest assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

## Protocolo (verificado en IOTWF613)

Escritura en `FF01`, notificaciones en `FF02`.
Trama: `00 seq 80 00 00 LEN LEN+1 CMD` + payload. `LEN` incluye el checksum
(suma & 0xFF). `CMD` es `0B` para órdenes y `0A` para consultas.

| Acción | Payload sin checksum |
|---|---|
| Encender / apagar | `71 23 0F` / `71 24 0F` |
| Color | `31 RR GG BB 00 00 F0 0F` |
| Blanco | `31 00 00 00 CALIDO FRIO 0F 0F` |
| Estado | `81 8A 8B` |

Cierra la app del celular antes de probar: conectado, el bombillo no se anuncia.

## Sonda desde Linux

    python -m venv .venv && .venv/bin/pip install -r scripts/requirements.txt
    .venv/bin/python scripts/probe_color.py

`WifiBulbTransport` (TCP 5577) está sin probar y la UI aún no lo usa.
