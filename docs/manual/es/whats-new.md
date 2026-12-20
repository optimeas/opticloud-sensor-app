---
title: Novedades
description: Qué hay de nuevo, de mejorado y de corregido en las versiones de la app optiCLOUD Sensor.
sidebar_label: Novedades
sidebar_position: 12
image: "/img/om_social_card.png"
keywords:
  - novedades
  - versiones
  - registro de cambios
  - bienvenida
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH y optiMEAS Switzerland GmbH
---

# Novedades

Esta página lista todas las versiones de la app para iOS, la más reciente primero.

## Bienvenida y novedades en la app

- En el primer inicio, la app te recibe con una **pantalla de bienvenida**. Muestra en pocos puntos lo que hace la app. Con **Empezar** pasas al inicio de sesión.
- Después de una actualización, la app muestra una vez **Novedades de optiCLOUD Sensor** con los cambios más importantes de la versión. Si te has saltado versiones, muestra los de cada versión desde la última que viste. Con **Continuar** cierras la pantalla. Los builds nuevos de la misma versión no la vuelven a mostrar.
- Encuentras las dos pantallas en cualquier momento en **Ajustes** → **Acerca de optiCLOUD Sensor**: **Bienvenida** e **Historial de versiones**. En el historial, cada cambio está marcado como nuevo (✦), mejorado (↑) o corregido (llave).

## Versión 1.2.0

20 de diciembre de 2026

- **Nuevo:** En Ajustes → Cuenta puedes eliminar tu cuenta. Si la creaste con Probar optiCLOUD, también se elimina tu Tenant con sus dispositivos y datos.
- **Mejorado:** Si eliges otro dispositivo, los ajustes que optiCLOUD gestionaba para el dispositivo anterior vuelven a sus valores predeterminados. Tus propios ajustes se mantienen.
- **Corregido:** Con una posición imprecisa, por ejemplo en interiores, la app podía enviar una velocidad muy equivocada. Ahora envía la velocidad y el rumbo solo si la posición tiene una precisión de 20 m o mejor.
- **Corregido:** Con el teléfono orientado al norte, la app podía enviar la dirección yaw como 360°. Ahora envía 0°.
- **Corregido:** La sección En optiCLOUD de la pestaña Favoritos quedaba vacía. Ahora muestra los favoritos de tu rol en el Tenant.

## Versión 1.1.0

15 de diciembre de 2026

- **Nuevo:** cuando creas un dispositivo, la app crea además un Dashboard para él en optiCLOUD y lo convierte en el Dashboard predeterminado. Un interruptor del formulario lo desactiva.
- **Nuevo:** en la pestaña Favoritos puedes elegir cualquier Dashboard del proyecto como Dashboard predeterminado, también cuando optiCLOUD lo guarda con el dispositivo.
- **Mejorado:** El Dashboard predeterminado de un dispositivo aparece en la pestaña Favoritos en cuanto eliges el dispositivo, antes de que el teléfono envíe.
- **Corregido:** Hacerse cargo de un dispositivo vinculado a otro teléfono fallaba con HTTP 400. Ahora funciona.

## Versión 1.0.0

13 de diciembre de 2026

- **Nuevo:** la primera versión para pruebas públicas. Las funciones son las mismas que en la versión 0.9.0.

## Versión 0.9.0

28 de octubre de 2026

- **Nuevo:** mientras la app envía, una Actividad en Vivo en la pantalla bloqueada y en la Dynamic Island muestra el estado, el dispositivo y los valores en espera, con un botón para detener. Consulta [Segundo plano y ubicación](background.md).
- **Nuevo:** el control «Enviar a optiCLOUD» inicia y detiene el envío desde el centro de control, la pantalla bloqueada o el botón de acción.
- **Mejorado:** tras una actualización de varias versiones, «Novedades de optiCLOUD Sensor» muestra lo más destacado de cada una.

## Versión 0.8.0

27 de octubre de 2026

- **Nuevo:** la pestaña Favoritos muestra el dashboard predeterminado, tus favoritos de la aplicación web y favoritos propios, y los abre con la sesión iniciada. Consulta [Favoritos](favorites.md).
- **Nuevo:** nota rápida desde la vista en directo. El título es opcional; sin él, la nota toma la primera línea del texto. Consulta [Notas](notes.md).
- **Nuevo:** Siri y la app Atajos: «Nueva nota de optiCLOUD» guarda una nota dictada sin abrir la app.
- **Nuevo:** sin red o sin sesión, las notas esperan y se envían más tarde. La pestaña Diagnóstico las muestra.
- **Nuevo:** pantalla de bienvenida, este resumen de novedades y el historial de versiones.
- **Corregido:** la app ya no se detiene cuando se corta la conexión mientras llegan datos, por ejemplo en el tren.
- **Corregido:** el tenant sigue visible después de elegir un dispositivo.
- **Corregido:** la lista de dispositivos solo muestra los dispositivos del proyecto elegido.

## Versión 0.1.0 (build 74)

26 de octubre de 2026

- **Mejorado:** el envío en segundo plano sigue con la pantalla bloqueada, con posiciones actuales.
- **Nuevo:** señal de prueba para comprobar en optiCLOUD que ha llegado cada valor.
- **Mejorado:** el registro de diagnóstico se conserva cuando la app se reinicia.
- **Corregido:** el registro ya no muestra el identificador de la instalación.

## Versión 0.1.0 (build 66)

26 de octubre de 2026. La primera versión en TestFlight.

- **Nuevo:** inicio de sesión en optiCLOUD y elección del dispositivo de este teléfono.
- **Nuevo:** sensores de movimiento, entorno, ubicación, actividad, dispositivo y sonido.
- **Nuevo:** envío en segundo plano y una cola sin conexión que entrega los valores más tarde.
- **Nuevo:** comandos y ajustes desde optiCLOUD, y el volumen de datos de la app.
- **Nuevo:** diagnóstico con registro y valores de prueba, en cinco idiomas, con un manual.

---

Esta documentación está publicada bajo la licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.es). Atribución: optiMEAS GmbH y optiMEAS Switzerland GmbH.
