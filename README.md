# Avocado 🥑

**Entrenos, comida y medidas en una sola app para Android. Gratis, sin anuncios, sin cuenta y sin internet.**

## [⬇️ Descargar Avocado para Android (APK)](https://github.com/colodrigo/avocado/releases/latest/download/Avocado.apk)

Solo para **Android 8.0 o más nuevo**. **No funciona en iPhone.** Cómo instalarla: [Instalar](#instalar).

*[English below](#english)*

<p>
<img src="docs/capturas/inicio.png" width="200"> <img src="docs/capturas/entreno.png" width="200"> <img src="docs/capturas/nutricion.png" width="200"> <img src="docs/capturas/estadisticas.png" width="200">
</p>

## Qué hace

- **Entrenar.** Rutinas en carpetas, casi 250 ejercicios, 20 programas listos o entreno vacío. Durante el entreno: lo que hiciste la última vez, el peso que toca hoy (progresión doble), teclado propio, calculadora de discos, calentamientos, superseries, series descendentes, al fallo y de descarga, y descanso con aviso aunque el móvil esté bloqueado.
- **Ejercicios en 3D.** 68 ejercicios con un muñeco en movimiento que marca en rojo el músculo que trabaja en cada momento, de frente, de espaldas o «a través».
- **Plan a tu medida.** Responde unas preguntas (días, tiempo, material, nivel, objetivo) y la app arma un plan con sus series por músculo, explicando por qué.
- **Nutrición.** Escanea la tabla nutricional de una etiqueta con la cámara (todo se lee en el móvil, sin internet), guarda tus ingredientes y recetas, y apunta tus comidas del día con sus calorías, proteína, hidratos y grasas.
- **Progreso.** Gráficas, récords por ejercicio, mapa de músculos trabajados, calendario, comparaciones con semanas anteriores y gasto real de calorías.
- **Medidas y salud.** Peso, cintura y otras medidas con fotos; grasa corporal estimada, gasto en reposo, cintura y altura, índice de masa corporal.
- **Retos.** Metas de peso, de marcas, de medidas o de constancia, con su avance.
- **Recordatorios.** Suplementos y tomas con aviso a su hora.
- **Herramientas.** Cronómetro y cuenta atrás, intervalos, cálculo de 1RM y de discos.
- **Tus datos son tuyos.** Copias automáticas en la carpeta que elijas, con contraseña si quieres; pasar todo a otro móvil; exportar a CSV; importar entrenos de Hevy, Strong o FitNotes.
- **Español e inglés**, kilos o libras.

La guía completa, con capturas de cada pantalla, está en [docs/Guia-Avocado.pdf](docs/Guia-Avocado.pdf). Y un vídeo de un minuto con lo más destacado: [Avocado-trailer.mp4](https://github.com/colodrigo/avocado/releases/latest/download/Avocado-trailer.mp4) (en la página **Releases**).

## Privacidad

La app **no tiene permiso para usar internet** (puedes comprobarlo en [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml)). No hay cuentas, ni anuncios, ni estadísticas de uso. Tus datos solo salen del móvil si tú los compartes.

Permisos que pide y por qué:

| Permiso | Para qué |
|---|---|
| Cámara | Escanear etiquetas y hacer fotos de progreso. Opcional. |
| Notificaciones | El fin del descanso, el entreno en marcha y los recordatorios. |
| Alarmas exactas | Que el aviso del descanso llegue a su segundo, sin gastar batería en segundo plano. |
| Vibración | Avisar al acabar el descanso. |
| Al encender el móvil | Volver a poner los recordatorios después de reiniciar. |

## Instalar

1. Desde el móvil, pulsa este enlace: **[Descargar Avocado.apk](https://github.com/colodrigo/avocado/releases/latest/download/Avocado.apk)**. También está en la página [Releases](https://github.com/colodrigo/avocado/releases), dentro de «Assets».
2. Ábrelo en el móvil. Android te pedirá permiso para instalar apps de esa fuente: acéptalo solo para esta instalación.
3. Las siguientes versiones se instalan encima y conservan tus datos.

Hace falta **Android 8.0 o más nuevo, de 64 bits** (casi todos los móviles desde 2018). **No hay versión para iPhone.**

Para comprobar que el APK es el original, su firma debe tener esta huella SHA-256:
`5A:41:3F:B1:82:C4:3B:90:5E:1F:A3:BB:FB:7F:F4:48:D0:CA:9D:42:C8:32:D3:27:01:4A:3C:65:31:3E:F3:3B`

## Compilar desde el código

Necesitas **JDK 17 o más nuevo** y el **SDK de Android** (lo trae Android Studio).

```
gradlew :app:assembleRelease
```

El APK queda en `app/build/outputs/apk/release/`. Sin una clave propia se firma con la de pruebas de tu PC. Para la tuya: `tools/crear-clave.ps1`.

Pruebas: `gradlew :training:test :labelreader:test :app:testDebugUnitTest`.

Partes del código:
- `training`: entrenos, planes, cálculos y datos (Kotlin puro).
- `labelreader`: interpretar el texto de una etiqueta nutricional.
- `paddle`: herramienta de PC para medir el segundo lector de texto.
- `app`: la app de Android (Jetpack Compose).
- `diccionarios`: las palabras de las etiquetas en cada idioma; se pueden corregir y ampliar.

## Aviso

Las calorías, la grasa corporal y el resto de cifras son **estimaciones**. Las explicaciones de técnica son generales: si tienes una lesión o algo te duele, consulta a un profesional.

## Licencia

[PolyForm Noncommercial 1.0.0](LICENSE): cualquiera puede usar, copiar, cambiar y compartir Avocado gratis, pero **no venderlo ni ganar dinero con él**. Las piezas de otros que lleva (el lector de texto de Google, ONNX Runtime, los modelos de PaddleOCR y el modelo 3D de Harshit Prajapati, CC BY 4.0) tienen su propia licencia: ver [THIRD_PARTY.md](THIRD_PARTY.md).

---

## English

**Workouts, food and body measurements in one Android app. Free, no ads, no account, no internet.**

- **Train:** routines in folders, almost 250 exercises, 20 ready-made programmes, last time's numbers and today's target (double progression), its own keypad, plate calculator, warm-ups, supersets, and a rest timer that alerts even with the phone locked.
- **3D exercises:** 68 exercises with a moving figure that shows in red the muscle working at each moment.
- **Plan for you:** answer a few questions and get a plan with sets per muscle, explained.
- **Nutrition:** scan a nutrition label with the camera (read on the phone, offline), keep your foods and recipes, and log your meals with calories and macros.
- **Progress:** charts, records, muscle map, calendar, comparisons and real calorie burn.
- **Body and health:** weight and measurements with photos, estimated body fat, resting energy, waist-to-height ratio, BMI.
- **Goals, reminders and tools:** goals with progress, supplement reminders, stopwatch, intervals, 1RM and plates.
- **Your data is yours:** automatic encrypted copies to a folder you choose, move to a new phone, CSV export, import from Hevy, Strong or FitNotes.
- **Spanish and English**, kilograms or pounds.

**Privacy:** the app has **no internet permission**. No accounts, ads or analytics.

**Install:** on your phone, tap **[Download Avocado.apk](https://github.com/colodrigo/avocado/releases/latest/download/Avocado.apk)** and open it. Needs **Android 8.0+, 64-bit**. **Not available for iPhone.**

**Build:** JDK 17+ and the Android SDK, then `gradlew :app:assembleRelease`.

**Licence:** [PolyForm Noncommercial 1.0.0](LICENSE). Free for anyone to use, copy, change and share, but **not to sell or make money with**. Third-party parts keep their own licences: see [THIRD_PARTY.md](THIRD_PARTY.md).

Figures such as calories and body fat are **estimates**. Exercise advice is general: if you are injured or in pain, see a professional.
