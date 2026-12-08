# Conexiones de Hardware (Wiring)

## Tabla de pines exacta

| Componente | Pin del módulo | Pin en Seeed Studio XIAO ESP32C3 | GPIO interno |
| :--- | :--- | :--- | :--- |
| **Receptor IR (3 pines)** | `VCC (+)` | `3V3` | - |
| | `GND (-)` | `GND` | - |
| | `OUT / S (Señal)` | `D7` | `GPIO20` (`IR_RX_PIN = 20`) |
| **Emisor IR (3 pines)** | `VCC (+)` | `3V3` | - |
| | `GND (-)` | `GND` | - |
| | `DAT / S (Señal)` | `D10` | `GPIO10` (`IR_TX_PIN = 10`) |

---

## Diagrama ASCII

```text
                    +---------------------------+
                    |  Seeed Studio XIAO        |
                    |        ESP32C3            |
                    |                           |
   Receptor IR      |  [USB-C]                  |      Emisor IR
   (3 pines)        |                           |      (3 pines)
   +---------+      |  D0/A0               5V   |      +---------+
   | VCC (+) |---+  |  D1/A1              GND   |--+---| GND (-) |
   | GND (-) |--+|  |  D2                 3V3   |--|-+-| VCC (+) |
   | OUT / S |---+--+--> D7/RX (GPIO20)   D10   |--+-|-| DAT / S |
   +---------+  ||  |  D3                 D9    |  | | +---------+
                ||  |  D4/SDA             D8    |  | |
                ||  |  D5/SCL  (GPIO20) D7/RX   |  | |
                ||  |  D6/TX              (GND) |  | |
                ||  +---------------------------+  | |
                |+---------------------------------+ |
                +------------------------------------+
                (Compartir GND y 3V3 en protoboard/regleta)
```

---

## Notas importantes de hardware

### 1. Polaridad del módulo Emisor IR (`irTxInverted`)
Muchos módulos emisores IR de 3 pines (como KY-005 o placas con transistor MOSFET/BJT) son **activos en ALTO** (`HIGH` enciende el LED IR), pero algunos módulos con transistor PNP o optoacoplador son **activos en BAJO** (`LOW` enciende el LED IR).

- El firmware inicia por defecto con `irTxInverted = false` (activo en ALTO).
- Si al emitir no ves parpadear el LED indicador del módulo (o no responde ningún aparato, ni mirando el LED IR con la cámara de un celular), cambia **"Emisor IR invertido (activo en BAJO)"** en **Ajustes** del miniportal o de la app Android.

### 2. Alcance del emisor IR y alimentación
- La mayoría de módulos emisores IR de 3 pines con LED de 5 mm y transistor integrado funcionan correctamente a `3V3`, aunque si tu módulo tiene etapa de potencia/transistor diseñada para 5V y necesitas mayor distancia, puedes alimentar únicamente el pin `VCC (+)` del módulo emisor con `5V` (VBUS) manteniendo `GND` común y la señal `DAT` en `D10 (GPIO10)`. **Nunca conectes el pin `OUT` del receptor IR a 5V si el receptor opera a 5V directo sin divisor**, ya que los GPIO del ESP32C3 toleran un máximo de 3.3V (con `3V3` el receptor TSOP/VS1838B funciona de forma segura y estable).

### 3. Prevención de auto-captura (Eco IR)
El firmware pausa automáticamente el receptor (`irrecv->pause()`) durante cada emisión y espera 20 ms antes de reanudarlo (`irrecv->resume()`), evitando capturar sus propios pulsos cuando el emisor y el receptor están montados en la misma carcasa.
