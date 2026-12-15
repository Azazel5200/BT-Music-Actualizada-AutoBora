# BT-Music-Actualizada-AutoBora

Actualización de Música BT del Volkswagen Bora. Desarrolladores: Azazel5200 & Nexo.

## Objetivo
- Control remoto de Poweramp: reflejar la canción actual y su carátula, navegar por carpetas, álbumes y listas, buscar y elegir una canción desde el autoradio. Letras solo con el vehículo estacionado.
- Bluetooth sin Wi-Fi ni root.
- Un único reproductor definitivo, conservando las funciones originales.

## Estado actual: 0.4.1 Pre-Alpha
Diagnóstico temporal de BC03: conexión Binder, estados A2DP/AVRCP/SPP, metadatos mediante eventos, controles de reproducción y solicitudes experimentales de lista y carpetas. Solo BC03 1.3.9; no modifica firmware.

Validado en el Bora (14/12/2026): compilación y lint exitosos, instalación, Android API 33, ABI armeabi-v7a/armeabi, BC03 1.3.9, Música BT 1.0. Servicio exportado y habilitado sin permiso declarado; conexión Binder establecida y descriptor `com.bt.BTFeature` confirmado sin root.

0.2: compilación y lint exitosos; instalación y prueba física confirmadas. Controles musicales y metadatos (título, artista, álbum, posición y duración) funcionan. A2DP=true, AVRCP=false y SPP=false reportados por BC03; el valor AVRCP no impide los controles probados. Las solicitudes de lista y carpetas no muestran respuestas en la captura. Posición/duración aparentemente en milisegundos; actualizaciones aproximadamente cada 3 segundos. Transferencia de APK mediante Bada/Quick Share confirmada por el usuario; no forma parte del reproductor.

0.3: compilada; BC03, metadatos y cambios de canción confirmados. Android declara Bluetooth clásico y BLE; adaptador activo, publicidad múltiple no disponible. La apertura del servidor GATT devolvió null y el usuario reportó bloqueo al probar BLE. Listas/carpetas sin datos útiles.

0.3.1: compilación y lint exitosos tras corregir permisos heredados. Prueba física: escaneo BLE rechazado con código 2 (registro de aplicación fallido); no se observa nuevo cierre. Adaptador activo, 3 dispositivos vinculados, publicidad múltiple no disponible. BC03 continúa entregando metadatos y controles; listas/carpetas sin resultados útiles. Se pospone BLE.

0.4: compilación y lint exitosos. Prueba física del autoradio: servidor RFCOMM falla con IOException Error: -1; cliente aborta por comprobación local de vínculo (Dispositivo no vinculado), antes de abrir socket. Android informa tres dispositivos vinculados; BC03 conserva A2DP y controles. Teléfono (Android API 37, arm64-v8a): servidor RFCOMM seguro abierto correctamente, cliente falla con IOException read failed / ret -1; no se confirma canal RFCOMM. BC03 propietario: revisión DEX confirma que SppConnect delega a HdLinkManager.sppConnect, que devuelve true sin iniciar conexión. No usar ese retorno como evidencia de enlace. No cambiar emparejamientos ni firmware todavía. Próximo paso: distinguir identidad/estado de vínculo de BC03 frente al adaptador Android mediante consultas de solo lectura verificadas en DEX: getBtModule (87), getLocalDeviceAddress (21), getConnectDevice (39). No repetir conexión RFCOMM hasta identificar la causa.

0.4.1: compilación y lint exitosos; prueba física: módulo BC03=0, direcciones no disponibles, adaptador Android activo con 3 vínculos. Revisión posterior del DEX original: el selector de BTManager asigna 0 a AtBtOptionManager, 1 a QualcommBtOptionManager y 2 a AndroidBtOptionManager. getConnectDevice devuelve mConnectHFPRemoteDevice, no el remoto A2DP; no interpretar su falta de dirección como ausencia de conexión musical.

## Hallazgos técnicos
- AtBtOptionManager usa UartWorker y SerialPort (biblioteca externa serial_port); valores predeterminados /dev/goc_serial y 57600, configurables en UartConfig.ini bajo ro.nwd.config.path (por defecto /config/app).
- SPP: la implementación AT tiene métodos de conexión y envío, pero BTFeature.SppConnect delega a HdLinkManager.sppConnect, que retorna true sin llamar al controlador. La solicitud de carpeta raíz también llama al método de lista actual. No se confirma soporte físico del módulo para estas funciones.
- BTService consulta persist.sys.bt_module, contempla AIC8800D40/RK3562 y busca GocSdk en /system/app antes de decidir si inicia PlayerService. PlayerService usa sockets locales goc_control/goc_data y AudioTrack. No se ha confirmado qué proceso proporciona los sockets en este equipo.
- Servicios adicionales consultados por BC03: com.nwd.kernel.service.KernelService y com.nwd.othertool.service (acción com.nwd.ACTION_OTHER_TOOL_SERVICE).
- Siguiente evidencia: GocSdk si está instalado; APK com.nwd.kernel y com.nwd.othertool.service si aparecen; copia de solo lectura de UartConfig.ini y valores de propiedades del sistema, si accesibles sin root. No publicar archivos originales ni datos privados.
- No cambiar selección de controlador, UART, MCU ni firmware. Conservar audio y controles validados. Canal de datos, carátulas, biblioteca Poweramp y firma de actualización siguen pendientes.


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
