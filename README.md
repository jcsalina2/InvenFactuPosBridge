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

> El volumen **exFAT** (`/Volumes/ADATTA`) rompe el build de Android por archivos `._*`.
> Compila desde disco local (APFS), p. ej. `/tmp` o `~/Developer`.

```bash
# Debug
./gradlew :app:assembleDebug

# Release firmado (requiere keystore.properties)
./gradlew :app:assembleRelease
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`  
APK release: `app/build/outputs/apk/release/app-release.apk`

Instalar por USB:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Notas

- Teléfono/tablet y el equipo con InvenFactuApp deben estar en la **misma red Wi‑Fi**.
- **ESC/POS (POS móvil)**: impresoras térmicas Bluetooth genéricas (Font B, letra más chica).
- **Zebra (ZPL)**: solo ZQ320 / ZQ* (no usar si cambiaste a POS mobile printer).
- Mantén la app en primer plano o con la notificación del puente activa mientras facturas.
