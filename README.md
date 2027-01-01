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

## Vincular un bombillo al Wi-Fi

En **+** (o en los ajustes del bombillo), paso "Conectar al Wi-Fi". Va por BLE, con la cabecera de siempre (el byte 8 es la
orden) y sin checksum: `01` busca redes, `02` prepara, `04` envía
`{"ssid","password","bssid"}` y `03` consulta (`state` 4 = conectado). No se envía la
orden `05` (servidor del fabricante). **Sacar del Wi-Fi** envía `08`, que saca el bombillo del Wi-Fi.

## Ajustes rápidos

Edita los ajustes rápidos y arrastra el botón **Sola**. Apaga todo si hay alguna luz
encendida; si no, enciende. Funciona sin desbloquear el teléfono. Al mantenerlo
presionado se abre la lista de luces con sus interruptores.

## Widget y accesos directos

El widget **Sola** (2×1 a 4×1) muestra cuántas luces hay encendidas y las apaga o
enciende. Al mantener presionado el icono: apagar todo, encender todo y la escena
favorita (la primera de la lista de favoritos).

## Escenas, temporizador y Modos

De fábrica: Enfoque, Lectura, Calma, Descanso, Visita nocturna y Cine; el que
encaja con la hora se marca "Para ahora". En el inicio:
**Despertar** (sube la luz 30 minutos antes) y **Dormir** (mínimo cálido, o apagar en 15 o 30 minutos). En Android
15 o superior Sola puede crear un Modo por escena (en Configuración); al activarlo cambia la luz.

El inicio tiene dos pestañas, **Luces** y **Modos**. Los modos son tarjetas: toca para aplicar, ⋮ para editar y
**Nuevo modo** para crear. Cada uno tiene nombre, icono y luz; su Modo de Android se
crea, renombra y borra con él. Los iconos están en `design/icons` y se generan con
`tools/mode_icons.py`.

Mantén presionada una tarjeta de bombillo o de modo y arrástrala para ordenar
(también hay flechas en **Configuración → Ordenar**). El widget
ancho (4×1) muestra los bombillos en ese orden.

En **Luces**, una barra muestra el momento del día con el color de la luz sugerida
a cada hora. Cada modo se pinta con un degradado de la luz que pone.

**Apagar todo** (inicio, botón rápido, widget, accesos directos y temporizador) baja
la luz en 1,8 s con la orden `3B 24` del propio bombillo, que conserva color y brillo.
Se desactiva en **Configuración → Apagado suave**.

A cada bombillo se le puede elegir una **habitación** de una lista en sus ajustes. En
**Luces** los bombillos se agrupan por habitación, con encendido y apagado de cada
una, y si hay algo que separar aparecen los filtros *Todo · Cuarto · Sala*.

Con la app abierta, los **botones de volumen** suben o bajan en pasos de 10 % el
brillo de las luces encendidas que se están viendo (un bombillo, una habitación o
todas). Nunca encienden ni apagan, y con música o en una llamada siguen siendo volumen.

El modo **Vela** usa el patrón propio del bombillo (`51`): oscila entre dos ámbares,
unos 5 s por tramo, aunque Sola esté cerrada.

La clave de cada red Wi-Fi se pide una sola vez: queda cifrada con el almacén de claves
de Android, fuera de las copias de seguridad y de la exportación.

**Sacar del Wi-Fi** primero pisa con datos falsos la red y la clave que guarda el
bombillo (consola UDP 48899) y solo entonces lo restablece. Fuera de una red, el
bombillo emite la suya sin contraseña.

## Copia de seguridad

En **Configuración** (el engranaje del inicio), la copia de seguridad exporta o importa un JSON con bombillos,
escenas, favoritos y Despertar. No incluye la clave del Wi-Fi. Los Modos de Android
se crean de nuevo en cada teléfono.

## Otra marca

El protocolo vive en `protocol/` (Kotlin puro). `BulbCodec` es la interfaz y
`ZenggePacketCodec` la de LEDnetWF; otra marca necesita su codec y, si cambian los
servicios BLE o la red, su `BulbTransport`. La vinculación Wi-Fi es solo de Zengge.

## Sonda desde Linux

    python -m venv .venv && .venv/bin/pip install -r scripts/requirements.txt
    .venv/bin/python scripts/probe_color.py

## Wi-Fi (LAN)

La app detecta sola la IP de los bombillos de tu red (UDP 48899). Modos: Auto (Wi-Fi y, si falla, BLE),
Wi-Fi o BLE. Por TCP 5577 van los mismos payloads, sin la cabecera BLE. El bombillo
puede enviar avisos `B0 B1 B2 B3 …` antes de la respuesta de estado.
