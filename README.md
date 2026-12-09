# XIAO IR Hub (Seeed Studio XIAO ESP32C3)

Hub universal de **emisión y recepción infrarroja (IR)** basado en **Seeed Studio XIAO ESP32C3**, con:

- **Firmware PlatformIO** (C++ / Arduino + LittleFS) con soporte para protocolos estándar (NEC, Samsung, Sony, LG, Roku, etc.), **Aires Acondicionados / Minisplits** (`IRac`) y **aprendizaje RAW universal**.
- **Miniportal Web embebido** (100% offline/LAN + Captive Portal `XIAO-IR-Setup` en `192.168.4.1`) para controlar, aprender códigos IR en vivo (WebSocket puerto 81), explorar la librería de controles y configurar WiFi/MQTT.
- **Integración nativa con Home Assistant** mediante **MQTT Auto-Discovery** (entidades `button` y `climate` creadas automáticamente) y API REST local.
- **App Android nativa** en Kotlin + Jetpack Compose + Material 3 con descubrimiento automático mDNS (`_xiao-ir._tcp.`), pads táctiles con háptica, termostato AC, aprendizaje rápido y gestor de librería.

---

## Tabla de conexiones (Hardware)

| Componente | Pin del módulo | Pin en XIAO ESP32C3 | GPIO |
| :--- | :--- | :--- | :--- |
| **Receptor IR (3 pines)** | `VCC (+)` | `3V3` | - |
| | `GND (-)` | `GND` | - |
| | `OUT / S (Señal)` | `D7` | `GPIO20` |
| **Emisor IR (3 pines)** | `VCC (+)` | `3V3` | - |
| | `GND (-)` | `GND` | - |
| | `DAT / S (Señal)` | `D10` | `GPIO10` |

Consulta los detalles eléctricos y la configuración de polaridad del emisor en [WIRING.md](docs/WIRING.md).

---

## Estructura del proyecto

```text
xiao-ir-hub/
├── firmware/                  # Proyecto PlatformIO para Seeed Studio XIAO ESP32C3
│   ├── platformio.ini
│   ├── include/               # config.h, models.h y cabeceras de managers
│   ├── src/                   # main.cpp, ir_manager, storage_manager, wifi_manager, mqtt_ha_manager, web_server
│   └── data/                  # Miniportal web (index.html, style.css, app.js) + library/presets.json (LittleFS)
├── android-app/               # App Android nativa (Kotlin + Jetpack Compose + Material 3)
└── docs/
    ├── WIRING.md              # Esquema de conexiones y notas de hardware
    └── HOME_ASSISTANT.md      # Configuración de MQTT Auto-Discovery y alternativas REST
```

---

## 1. Compilar y flashear el firmware (ESP32-C3)

Necesitas [PlatformIO Core](https://platformio.org/install/cli) (o la extensión de PlatformIO en VS Code).

```bash
cd firmware

# 1) Compilar y subir el firmware por USB-C
pio run -t upload

# 2) Subir el sistema de archivos LittleFS (miniportal web + librería de controles)
pio run -t uploadfs

# 3) Abrir monitor serie (opcional, 115200 baudios)
pio device monitor
```

> **Importante**: Debes ejecutar tanto `upload` como `uploadfs` la primera vez (y cada vez que actualices `firmware/data/`) para que el ESP32 tenga el miniportal web y `library/presets.json`.

---

## 2. Primer arranque, Seguridad y Miniportal Web

1. Si el XIAO ESP32C3 aún no tiene credenciales WiFi guardadas, creará el punto de acceso **`XIAO-IR-Setup`** (abierto en el primer arranque para facilitar la configuración inicial).
2. Conéctate desde tu teléfono o PC a la red `XIAO-IR-Setup` y abre `http://192.168.4.1` (se abrirá automáticamente en dispositivos con soporte de Captive Portal).
3. En la pestaña **Ajustes**, puedes usar **"Buscar redes"** para elegir tu red WiFi de 2.4 GHz (o escribir el SSID a mano), introducir la contraseña y guardar. El dispositivo se reiniciará y se conectará a tu red local.
   - Opcionalmente puedes activar **"Modo dual (mantener AP XIAO-IR-Setup activo)"** para conservar `XIAO-IR-Setup` (`192.168.4.1`) disponible incluso mientras está conectado a tu WiFi.
4. **Seguridad opcional (desactivada al primer arranque)**:
   - En **Ajustes → Seguridad del Portal y AP**, puedes activar **"Proteger portal web, API y OTA con contraseña"** para exigir contraseña en el miniportal, la API REST, el WebSocket (puerto 81), la app Android y las actualizaciones OTA.
   - También puedes definir una contraseña WPA2 (mínimo 8 caracteres) para el punto de acceso **`XIAO-IR-Setup`**.
   - Si alguna vez olvidas la contraseña, vuelve a subir la imagen del sistema de archivos (`pio run -t uploadfs`) para restablecer `/config.json`.
5. Una vez en tu red, podrás acceder mediante:
   - `http://xiao-ir.local` (o el hostname mDNS que hayas configurado)
   - La IP asignada por tu router (visible en el router o descubierta automáticamente por la app Android).

---

## 3. App Android (`android-app/`)

Proyecto Android Gradle (AGP 9.1.1, Kotlin 2.2.10, Jetpack Compose Material 3, minSdk 24, targetSdk 36).

```bash
cd android-app
./gradlew testDebugUnitTest assembleDebug
```

El APK generado quedará en:
`android-app/app/build/outputs/apk/debug/app-debug.apk`

---

## 4. Integración con Home Assistant

Consulta [HOME_ASSISTANT.md](docs/HOME_ASSISTANT.md) para conectar el hub mediante **MQTT Auto-Discovery** (recomendado) o mediante comandos **`rest_command`** si no usas un broker MQTT.
