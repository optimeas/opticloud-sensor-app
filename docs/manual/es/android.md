---
title: optiCLOUD Sensor en Android
description: Qué cambia en la app optiCLOUD Sensor en Android respecto a iOS.
sidebar_label: Android
sidebar_position: 13
image: "/img/om_social_card.png"
keywords:
  - Android
  - segundo plano
  - notificación
  - ajustes rápidos
  - permisos
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# optiCLOUD Sensor en Android

La app para Android tiene las mismas pestañas y funciones que la app para iOS y envía con las mismas claves. Por eso las demás páginas de este manual también valen para ella, salvo en los puntos de esta página. Donde hablan de Siri, de Safari o de la Actividad en Vivo, en Android vale lo que se dice aquí.

La app necesita Android 12 o posterior. Está en desarrollo y aún no está en Play Store.

## Enviar en segundo plano

Mientras la app envía, Android muestra una notificación. Gracias a ella, la app también envía con la pantalla apagada y mientras usas otra app. Funciona también sin el grupo **Ubicación**; la app no necesita el acceso «Siempre».

La notificación muestra el dispositivo, cuánto tiempo lleva enviando la app y cuántas muestras esperan todavía. Con **Detener** terminas el envío sin abrir la app. La primera vez que inicias el envío, Android pregunta si la app puede mostrar notificaciones. Si lo rechazas, la app envía de todos modos, pero falta la notificación.

Después de reiniciar el teléfono, abre la app una vez para que siga enviando.

## Mosaico en los ajustes rápidos

El mosaico **optiCLOUD Sensor** inicia y detiene el envío. Añádelo editando los ajustes rápidos. Para iniciar abre la app, porque Android solo permite el inicio desde la app abierta.

## Permisos

En **Ajustes → Envío → Sensores**, la app muestra solo los sensores que tiene tu teléfono. Si seleccionas un sensor que necesita un permiso, Android lo pide. Si en un sensor pone **Falta el permiso**, toca **Permitir**. Hasta entonces faltan sus valores; la app sigue enviando los demás.

## Sensores

| Valor | En Android |
|---|---|
| `light` | Luz ambiental, solo en Android |
| `cellularSignal` | Intensidad de la señal móvil, solo en Android |
| `activityType` | No existe en Android |
| `steps` | Solo desde la primera medianoche que la app ha pasado midiendo los pasos sin pausa. Después de reiniciar el teléfono, esto empieza de nuevo. |
| `altitude` | Solo desde Android 14 |
| `speed`, `course` | Solo si la posición tiene una precisión de 20 m o mejor |

Los valores de los grupos movimiento, entorno, actividad y sonido dependen además de los sensores que lleva el teléfono. También en Android la app mide el nivel sonoro solo mientras está abierta.

## Notas

En la pestaña **Live** escribes una nota con el botón **Nota** de abajo a la derecha y la guardas con **Guardar**. Si mantienes pulsado el icono de la app, aparece **Nueva nota de optiCLOUD**. También puedes arrastrar este acceso directo a la pantalla de inicio. Abre la app con el formulario. En Android no se puede escribir una nota con un asistente de voz.

## Páginas de optiCLOUD

Con **Navegador** abres la página actual en el navegador del teléfono. Allí inicias sesión tú. Las páginas de otros sitios web también se abren en el navegador.

## Eliminar la cuenta

En **Ajustes → Cuenta** encuentras **Eliminar cuenta**. Si creaste tu cuenta con **Probar optiCLOUD**, la eliminas ahí con tu contraseña, junto con tu Tenant, sus dispositivos y todos los datos. No se puede deshacer. La app detiene el envío y quita del teléfono el dispositivo y las notas que aún no se han enviado. Si un administrador creó tu cuenta, dirígete al administrador de tu Tenant.

## Idioma

La app sigue el idioma del teléfono. Desde Android 13 puedes elegir un idioma propio para la app en sus ajustes del sistema.

## Qué se guarda en el teléfono

La app guarda cifrados el access token del dispositivo, la sesión de tu cuenta y el identificador de la instalación. La clave está en el Keystore de Android.

---

Esta documentación está publicada bajo la licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.es). Atribución: optiMEAS GmbH y optiMEAS Switzerland GmbH.
