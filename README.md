# Instant Projectiles (Fabric, Minecraft 26.2)

Mod solo de cliente. Al lanzar una perla, bola de viento, bola de nieve, huevo o botella de
experiencia, muestra el proyectil en el mismo tick en vez de esperar a que lo confirme el
servidor. Cuando llega el proyectil real, el temporal se borra. El servidor sigue controlando
colisiones, teletransporte y danio.

Es una implementacion propia (sin copiar codigo de otros mods) y no usa mixins.

## Compilar

El proyecto no incluye el wrapper de Gradle. Lo mas facil:

1. Descarga el ejemplo oficial: https://github.com/FabricMC/fabric-example-mod (rama `26.2`).
2. Copia en ese proyecto las carpetas/archivos de este: `src/`, `build.gradle`,
   `gradle.properties`, `settings.gradle` y `LICENSE`.
3. Usa JDK 25 y ejecuta `./gradlew build`.
4. El .jar queda en `build/libs/`. Ponlo en tu carpeta `mods/` junto con Fabric API.

Si tu Loom o Fabric API son otros, actualiza las versiones en `gradle.properties`
(valores recomendados en https://fabricmc.net/develop).

## Ajustes

- `MAX_LIFETIME_TICKS`: cuanto vive el temporal si el servidor no lo confirma.
- `SPECS`: velocidad y altura de lanzamiento por item.
- Cambia el paquete `com.example.instantprojectiles`, el `group` y el autor antes de publicar.

## Limitaciones conocidas

- Pociones lanzables: pendientes (necesitan copiar el contenido de la pocion al temporal).
- Tridentes y arcos: no incluidos (se disparan al soltar, no al usar).
- En un mundo de un jugador el mod no hace nada, porque no hay latencia.
- Si el cliente no coincide con el servidor en la trayectoria, el proyectil puede dar un pequeno
  salto al cambiar del temporal al real.
