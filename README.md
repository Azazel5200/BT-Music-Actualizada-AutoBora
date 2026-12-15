# BT-Music-Actualizada-AutoBora

Actualización de Música BT del Volkswagen Bora. Desarrolladores: Azazel5200 & Nexo.

## Objetivo
- Control remoto de Poweramp: reflejar la canción actual y su carátula, navegar por carpetas, álbumes y listas, buscar y elegir una canción desde el autoradio. Letras solo con el vehículo estacionado.
- Bluetooth sin Wi-Fi ni root.
- Un único reproductor definitivo, conservando las funciones originales.

## Estado actual: 0.4 Pre-Alpha
Diagnóstico temporal de BC03: conexión Binder, estados A2DP/AVRCP/SPP, metadatos mediante eventos, controles de reproducción y solicitudes experimentales de lista y carpetas. Solo BC03 1.3.9; no modifica firmware.

Validado en el Bora (14/12/2026): compilación y lint exitosos, instalación, Android API 33, ABI armeabi-v7a/armeabi, BC03 1.3.9, Música BT 1.0. Servicio exportado y habilitado sin permiso declarado; conexión Binder establecida y descriptor `com.bt.BTFeature` confirmado sin root.

0.2: compilación y lint exitosos; instalación y prueba física confirmadas. Controles musicales y metadatos (título, artista, álbum, posición y duración) funcionan. A2DP=true, AVRCP=false y SPP=false reportados por BC03; el valor AVRCP no impide los controles probados. Las solicitudes de lista y carpetas no muestran respuestas en la captura. Posición/duración aparentemente en milisegundos; actualizaciones aproximadamente cada 3 segundos. Transferencia de APK mediante Bada/Quick Share confirmada por el usuario; no forma parte del reproductor.

0.3: compilada; BC03, metadatos y cambios de canción confirmados. Android declara Bluetooth clásico y BLE; adaptador activo, publicidad múltiple no disponible. La apertura del servidor GATT devolvió null y el usuario reportó bloqueo al probar BLE. Listas/carpetas sin datos útiles.

0.3.1: compilación y lint exitosos tras corregir permisos heredados. Prueba física: escaneo BLE rechazado con código 2 (registro de aplicación fallido); no se observa nuevo cierre. Adaptador activo, 3 dispositivos vinculados, publicidad múltiple no disponible. BC03 continúa entregando metadatos y controles; listas/carpetas sin resultados útiles. Se pospone BLE.

0.4: prueba RFCOMM segura con la misma APK en ambos equipos. Con el Bora estacionado y el audio Bluetooth activo, abrir Diagnóstico en ambos. En el móvil pulsar Escuchar SPP; cuando indique servidor listo, en el autoradio pulsar Conectar SPP y elegir el móvil entre los dispositivos vinculados. Conceder permiso Bluetooth y repetir si procede. Tiempo límite 40 s; intercambio PING/PONG fijo, sin datos musicales, sin Wi-Fi, sin cambiar emparejamientos. No prueba todavía el SPP propietario de BC03. Si la firma debug impide actualizar, desinstalar solo el diagnóstico anterior. Pendiente de compilación y validación física.

Pendiente: canal de datos, integración con API Poweramp (https://github.com/maxmpz/powerampapi), carátulas, navegación y firma para actualizar Música BT original.

## Compilación y publicaciones
- GitHub Actions bajo demanda: Run workflow o cambio explícito de `.ci/build-request.txt` en main. Agrupar cambios antes de compilar.
- Java 17, Gradle 8.9, AGP 8.7.3, SDK 35, Linux y caché Gradle.
- APK de prueba: solo en Actions, con eliminación automática del artefacto a los 7 días. No crear releases de pruebas.
- APK estable: publicar únicamente tras validación física; conservar en Releases solo la última versión estable de cada componente. Retirar la anterior después de verificar su reemplazo.
- No borrar el historial Git. Los registros de ejecución tienen una retención independiente de los artefactos.

## Documentación
Mantener este README en español, breve y actualizado: objetivo, versión vigente, instalación, cambios relevantes y limitaciones comprobadas. No duplicar informes de pruebas ni conservar instrucciones obsoletas.

## Repositorio público
Solo código propio y documentación. Excluir APK originales, firmware, código descompilado, claves, registros privados e información personal. Licencia pendiente de aprobación.
