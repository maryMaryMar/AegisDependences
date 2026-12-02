# AegisDependences

Micro-plugin ligero para **Paper 1.21+** que soluciona el renderizado de modelos 3D animados de elitras y cosméticos corporales (colas, mochilas, capas, carcaj) usando entidades nativas `ItemDisplay` sincronizadas con el `bodyYaw` del torso.

## Características
- **Elitras 3D Animadas:** Al equipar cualquier elitra 3D de `asterea_elitras` en el pecho, `AegisDependences` proyecta su modelo 3D animado en la espalda del jugador (con inclinación aerodinámica al planear).
- **Colas, Mochilas y Capas fijas al torso:** Al hacer clic derecho con una cola (`*_tail`, `cola_*`) o mochila/capa (`*backpack*`, `*cape*`, `*_3d`), se equipa en un slot virtual sincronizado únicamente con el torso (`bodyYaw`, `pitch = 0`), sin girar con la mirada del jugador y dejando libres los slots de casco y pechera.
- **Sombreros y orejas con clic derecho:** Los cosméticos de cabeza (`hat`, `crown`, `ears`, `horns`, `mask`, etc.) se equipan directamente en el slot de casco al hacer clic derecho.
- **Cero dependencias sombreadas:** Usa únicamente la API nativa de Paper 1.21 y reflexión ligera opcional sobre ItemsAdder.

## Comandos
- `/cosmeticos` — Muestra los cosméticos equipados en espalda y cola.
- `/cosmeticos quitar [espalda|cola|todos]` — Retira y devuelve los ítems al inventario.
- `/cosmeticos reload` — Recarga datos y actualiza entidades activas (requiere `aegisdependences.admin`).
