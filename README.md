# InvenFactu POS Bridge

App Android compañera para imprimir tickets ESC/POS por **Bluetooth clásico** desde **InvenFactuApp** (web/tablet).

## Flujo

```
InvenFactuApp (navegador)
        │  POST http://IP:9101/print
        ▼
InvenFactuPosBridge (Android, misma Wi‑Fi)
        │  Bluetooth SPP
        ▼
Impresora térmica POS
```

1. Empareja la impresora en **Ajustes → Bluetooth** del teléfono/tablet.
2. Abre **InvenFactu POS**, selecciónala e **Inicia el puente**.
3. Copia la URL mostrada (`http://192.168.x.x:9101`).
4. En InvenFactuApp → **Configuraciones → Impresora POS** → modo **App Android** → pega la URL.

## API local

| Método | Ruta | Descripción |
|--------|------|-------------|
| GET | `/health` | Salud del servicio |
| GET | `/status` | Impresora, puerto, estado |
| POST | `/test` | Ticket de prueba |
| POST | `/print` | Imprime `{ "lines": ["..."], "cut": true }` o `{ "dataBase64": "..." }` |

Puerto por defecto: **9101**.

## Build

Requisitos: JDK 17, Android SDK (`local.properties` ya apunta a `~/Library/Android/sdk`).

```bash
cd ~/Developer/InvenFactuPosBridge
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Notas

- Teléfono/tablet y el equipo con InvenFactuApp deben estar en la **misma red Wi‑Fi**.
- Funciona con impresoras térmicas Bluetooth SPP (la mayoría de POS económicas).
- Mantén la app en primer plano o con la notificación del puente activa mientras facturas.
