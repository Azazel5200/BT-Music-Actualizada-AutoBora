# BT-Music-Actualizada-AutoBora

Mejora experimental de Música BT para el autoradio Android del Volkswagen Bora. Azazel5200 & Nexo.

## Objetivos
- Mantener audio por Bluetooth, sin Wi-Fi ni root.
- Integración con Poweramp: carátulas, navegación por carpetas, progreso y letras (solo estacionado).
- Conservar un único reproductor definitivo y las funciones originales.
- Validar firma compatible antes de intentar actualizar la APK del sistema.

## Fase 0.1: diagnóstico temporal
APK independiente que inspecciona los paquetes del reproductor y BC03, comprueba la información pública del servicio y, por acción del usuario, solicita conexión Binder y consulta su descriptor. No envía comandos propietarios ni modifica firmware. Usar estacionado. Copiar resultados y desinstalar después de las pruebas.

## Compilaciones
GitHub Actions se ejecutará manualmente para evitar compilaciones redundantes. Java 17, Gradle 8.9, AGP 8.7.3 y SDK 35. Runner Linux, caché Gradle, APK de depuración con retención breve. Desde Actions se puede descargar el artefacto tras una ejecución exitosa.

## Estado
Pre-alpha. Acceso al servicio, compatibilidad de firma y funciones avanzadas pendientes de pruebas físicas. No es una actualización del sistema ni una APK final.

## Repositorio público
Solo código propio y documentación. No incluir APK originales, firmware, código descompilado, claves, registros privados ni información personal. Licencia pendiente de aprobación.
