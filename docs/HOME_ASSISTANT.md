# Integración con Home Assistant

El **XIAO IR Hub** soporta dos formas de integración con Home Assistant:

1. **MQTT Auto-Discovery (Recomendado)**: descubre automáticamente cada control y sus botones (`button.*`) y cada aire acondicionado (`climate.*`) en cuanto se conectan o se editan.
2. **API REST (`rest_command`)**: útil si no deseas ejecutar un broker MQTT.

---

## Opción 1: MQTT Auto-Discovery (Recomendado)

### Requisitos en Home Assistant
1. Instala y arranca el Add-on **Mosquitto broker** (o usa un broker MQTT externo en tu red).
2. En Home Assistant, ve a **Ajustes → Dispositivos y servicios → Añadir integración → MQTT** y conéctalo a tu broker.

### Configurar el XIAO IR Hub
1. Abre el miniportal web (`http://xiao-ir.local` o la IP del ESP32) o la app Android en la pestaña **Ajustes**.
2. En la sección **MQTT y Home Assistant**:
   - Activa **Habilitar MQTT**.
   - **Host del broker**: IP de tu servidor Home Assistant / Mosquitto (ej. `192.168.1.50`).
   - **Puerto**: `1883`.
   - **Usuario / Contraseña**: las credenciales configuradas en Mosquitto.
   - **Prefijo MQTT**: `xiao_ir` (por defecto).
   - Activa **Home Assistant Auto-Discovery**.
3. Guarda los cambios. El ESP32 se conectará y publicará automáticamente todos tus controles bajo el dispositivo **`XIAO IR Hub (<deviceId>)`**.

### Entidades creadas automáticamente

- **Controles de TV, Audio, LED y Personalizados**:
  - Cada botón crea una entidad `button` (por ejemplo `button.tv_samsung_power`, `button.tv_samsung_vol_up`).
  - Topic de discovery: `homeassistant/button/<deviceId>/<remoteId>_<buttonId>/config`
  - Topic de comando: `<prefix>/<deviceId>/cmd/<remoteId>/<buttonId>`
- **Controles de Aire Acondicionado (`ac`)**:
  - Crea una entidad `climate` completa (por ejemplo `climate.minisplit_sala`) con soporte de:
    - Modos: `off`, `auto`, `cool`, `heat`, `dry`, `fan_only`
    - Temperatura objetivo: `16` a `30 °C` (paso `1 °C`)
    - Velocidad de ventilador: `auto`, `low`, `medium`, `high`
    - Swing: `on` / `off`
  - Topic de discovery: `homeassistant/climate/<deviceId>/<remoteId>/config`

> Si reinicias Home Assistant o creas/modificas controles desde otro lugar, el ESP32 escucha `homeassistant/status` (`online`) y vuelve a publicar el discovery automáticamente. También puedes forzarlo con el botón **Republicar en Home Assistant**.

---

## Opción 2: API REST sin MQTT (`configuration.yaml`)

Si prefieres no usar MQTT, puedes disparar cualquier botón o comando IR directamente desde automatizaciones de Home Assistant usando `rest_command`:

```yaml
rest_command:
  xiao_ir_send_button:
    url: "http://xiao-ir.local/api/remotes/{{ remote_id }}/send"
    method: POST
    content_type: "application/json"
    payload: '{"buttonId": "{{ button_id }}"}'

  xiao_ir_send_ac:
    url: "http://xiao-ir.local/api/remotes/{{ remote_id }}/send"
    method: POST
    content_type: "application/json"
    payload: >
      {
        "power": {{ power | default(true) | tojson }},
        "mode": "{{ mode | default('cool') }}",
        "temp": {{ temp | default(24) }},
        "fan": "{{ fan | default('auto') }}",
        "swingV": {{ swing_v | default(false) | tojson }},
        "swingH": {{ swing_h | default(false) | tojson }}
      }
```

Ejemplo de llamada en una automatización:

```yaml
action: rest_command.xiao_ir_send_button
data:
  remote_id: "rem_samsung_tv"
  button_id: "power"
```
