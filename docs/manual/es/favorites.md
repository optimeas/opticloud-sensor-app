---
title: Favoritos
description: Abrir directamente, con la sesión iniciada, Dashboards, dispositivos y otras páginas de optiCLOUD desde la app optiCLOUD Sensor.
sidebar_label: Favoritos
sidebar_position: 8
image: "/img/om_social_card.png"
keywords:
  - Favoritos
  - Dashboard
  - Dashboard predeterminado
  - Safari
last_update:
  date: 2026-10-27
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH y optiMEAS Switzerland GmbH
---

# Favoritos

La pestaña **Favoritos** abre páginas de la aplicación web de optiCLOUD directamente en la app, con la sesión ya iniciada: Dashboards, dispositivos y listas. Con un toque pasas del teléfono a los datos que envía.

## Qué muestra la pestaña

| Sección | Contenido |
|---|---|
| arriba del todo | El Dashboard predeterminado. Si no hay ninguno, el **Inicio de optiCLOUD**. |
| **En optiCLOUD** | Los favoritos que has creado en la aplicación web de optiCLOUD, en el mismo orden. Pertenecen a tu rol en el Tenant. |
| **En este teléfono** | Las páginas que has añadido en la app |

Los favoritos de optiCLOUD se cambian en la aplicación web; la app solo los muestra. Los lee cada vez que abres la pestaña y cuando deslizas la lista hacia abajo. Sin red muestra el último estado.

Sin iniciar sesión, la pestaña solo muestra la primera entrada.

## Añadir favoritos en el teléfono

Toca **+** arriba a la derecha y elige:

- **Dashboard …**: un Dashboard del proyecto en el que has iniciado sesión,
- **Dispositivo …**: un dispositivo de este proyecto, de cualquier tipo,
- **Dispositivo de este teléfono**: el dispositivo al que envía este teléfono,
- **Lista de Dashboards** o **Lista de dispositivos**: las listas en optiCLOUD.

Con **Editar** cambias el orden y borras favoritos. Los favoritos del teléfono pertenecen al servidor y al Tenant; si inicias sesión en otro Tenant, ves los suyos.

Mantén pulsado un favorito de optiCLOUD para adoptarlo con **Añadir a este teléfono**.

## Dashboard predeterminado

Mantén pulsado un Dashboard y elige **Establecer como Dashboard predeterminado**. Aparecerá arriba del todo. Para elegir cualquier otro Dashboard del proyecto, toca **Elegir Dashboard predeterminado …** debajo de la primera entrada. Con **Quitar Dashboard predeterminado** en la primera entrada, la app vuelve a mostrar ahí el Inicio de optiCLOUD.

El Dashboard predeterminado también puede guardarse con el dispositivo en optiCLOUD, en el Shared Attribute `dashboard` (consulta [El dispositivo en optiCLOUD](device-in-opticloud.md)). Es así cuando la app creó el Dashboard junto con el dispositivo. Si eliges entonces otro Dashboard predeterminado, la app cambia el atributo en optiCLOUD. Para ello debes haber iniciado sesión, y el cambio vale para todos los teléfonos que usan este dispositivo. Un Dashboard predeterminado así solo se puede quitar en optiCLOUD, borrando el atributo.

## Abrir páginas

Una página de optiCLOUD se abre en la app, con la sesión de tu cuenta, en el Tenant y el proyecto en los que has iniciado sesión en la app. No tienes que volver a iniciar sesión.

- Con **Atrás** y **Volver a cargar** abajo te mueves por la página; **OK** la cierra.
- **Abrir en Safari** abre la página actual en Safari. Allí inicias sesión tú.
- La app no guarda nada de la página en el teléfono. Al cerrarla, termina la sesión que contiene.
- Un favorito que lleva a otro sitio web se abre en Safari.
- Un dispositivo de otro proyecto o una página de otro Tenant no se abre.

---

Esta documentación está publicada bajo la licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.es). Atribución: optiMEAS GmbH y optiMEAS Switzerland GmbH.
