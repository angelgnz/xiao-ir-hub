# Chart

Stack: HTML5 + CSS3 + Vanilla JavaScript (zero external dependencies, served from ESP32-C3 LittleFS at `firmware/data/`)
Platforms: Mobile web (375px+ touch, one-handed LAN/AP use) and desktop web (768px–1920px, light and dark color schemes)
Visits: on

## Top tasks
1. Operar un control remoto IR guardado (TV, audio, LED o minisplit AC) en un teléfono desde `#remotes` / `#remote/<id>`
2. Configurar WiFi/MQTT/Home Assistant en `#settings` (incluyendo primer arranque en AP `XIAO-IR-Setup`) y capturar/asignar teclas físicas en `#learn` o `#library`

## Users and context
Propietario de casa inteligente operando equipos infrarrojos con el teléfono desde el sillón o la cama (a menudo en modo oscuro), y configurando el nodo XIAO ESP32C3 o aprendiendo botones nuevos puntualmente desde móvil o escritorio.

## Brand
- Color: Hardware warm stone (`#f3f1ec` / `#fbfaf7`) en claro, carbon graphite (`#111110` / `#1a1918`) en oscuro, y acento emisor IR ámbar-naranja (`#b83b0a` en claro, `#ff7a3d` en oscuro). Verde bosque (`#166534` / `#4ade80`) para estado conectado; rojo (`#b91c1c` / `#f87171`) para acciones destructivas y errores.
- Type: Pila del sistema (`system-ui` / sans-serif) para controles y títulos, y `ui-monospace` con `tabular-nums` para telemetría de pines (`RX D7`, `TX D10`), temperatura AC, códigos hexadecimales e IP/MAC.
- Keep: Indicador de transceptor `RX D7` / `TX D10` en la barra superior, teclado táctil con bisel inferior y barra superior de color para teclas de preset (`Power`, RGB), cero dependencias externas ni fuentes web para mantener el tamaño mínimo en LittleFS.

## Accepted
- Sin fuentes web externas ni frameworks JS: restricción de memoria/espacio LittleFS en ESP32-C3 y operación 100% offline/LAN (decisión de arquitectura y usuario, 2026-12-08).
- Indicadores `RX D7` / `TX D10` y badges de estado en barra superior: reflejan el hardware real del XIAO ESP32C3 sin inventar métricas (aprobado en tratamiento, 2026-12-08).

## Off limits
- Contrato REST y WebSocket de `firmware/src/web_server.cpp` (`/api/*`, puerto WS 81, tokens Bearer/query y fallback `closedby="any"`).
- `android-app/`: fuera de este alcance (revisar por separado).
