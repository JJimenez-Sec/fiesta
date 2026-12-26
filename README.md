# Fiesta

Quick party games for your Paper server. Install it, type `/fiesta start` and play: the arenas build themselves.

*[En español, más abajo.](#en-español)*

> **Made with AI.** The code and these texts were written with AI (Claude). See [how it was made and tested](#how-it-was-made-and-tested).

- **8 games, 5 at random each party:** Colors, The bomb, Sumo, Anvil rain, Crumbling floor, Odd block out, Simon says and Spleef.
- **2 to 12 players.** Nobody is knocked out of the party: whoever falls watches until the next round. Points for each place and a podium at the end.
- **Nothing to set up.** No maps to download, no lobbies, no other plugins needed.
- **Everybody gets their things back.** Inventory, place, health, effects and game mode are written to disk before the party begins, and given back when it ends, when a player leaves, or after a server crash.
- **English and Spanish.** Each player sees their own language, and every text can be edited.

## Requirements

Paper 26.2, 26.3 or 26.4.1 and Java 25. Folia and Spigot are not supported.

## Install

1. Download the `.jar` from [Releases](https://github.com/JJimenez-Sec/fiesta/releases), put it in `plugins/` and restart the server.
2. Type `/fiesta start`. Players click the invitation in the chat, or type `/fiesta join`.

| Command | What it does | Permission | Who has it |
|---|---|---|---|
| `/fiesta join`, `/fiesta leave` | Join in, get out | `fiesta.play` (to join) | Everyone |
| `/fiesta start`, `/fiesta begin` | Open a party, begin without waiting | `fiesta.start` | Operators |
| `/fiesta stop`, `/fiesta reload` | Cancel it, reload settings and texts | `fiesta.admin` | Operators |

Settings are in `plugins/Fiesta/config.yml` (rounds, games, players, waiting time, language and allowed commands) and texts in `plugins/Fiesta/lang/`.

## Good to know

- One party at a time, in an empty world of its own (`fiesta:board`) that is never saved.
- During a party players cannot use other commands, drop items or be teleported out.
- **Before removing the plugin,** check that `plugins/Fiesta/saved/` is empty. A file there belongs to a player who left in the middle of a party and has not come back yet.
- It has not been tested together with plugins that keep a separate inventory for each world.

## How it was made and tested

The code and these texts were written with AI (Claude). The plugin is tested with automatic tests and with bots that play the eight games on Paper 26.2, 26.3 and 26.4.1 (beta). Parties of 8, disconnections and a server killed in the middle of a party were tested on 26.3 only. Parties of 9 to 12 have not been tested.

## Custom work

Need another game, a change to this one, or a plugin of your own? [Open an issue](https://github.com/JJimenez-Sec/fiesta/issues/new) with what you want, your server version and when you need it. You get a fixed price and a date before anything starts. I work with AI tools, and test everything on a real server before delivery.

## Build it yourself

With Java 25 and Gradle 9.9 or later: `gradle build`. The `.jar` appears in `build/libs/`.

## License

[GPL-3.0](LICENSE). Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.

---

## En español

Minijuegos rápidos para tu servidor Paper. Lo instalas, escribes `/fiesta start` y a jugar: las arenas se crean solas.

- **8 juegos, 5 al azar en cada fiesta:** Colores, La bomba, Sumo, Lluvia de yunques, Suelo frágil, El bloque distinto, Simón dice y Spleef.
- **De 2 a 12 jugadores.** Quien cae mira hasta la ronda siguiente. Hay puntos por puesto y podio final.
- **Sin preparar nada:** ni mapas, ni salas de espera, ni otros plugins.
- **Cada uno recupera lo suyo.** El inventario, el sitio, la vida, los efectos y el modo de juego se guardan en disco antes de empezar. Se devuelven al acabar, al salirse o si el servidor se cae.
- **Español e inglés,** según el idioma de cada jugador, con todos los textos editables.

**Necesitas** Paper 26.2, 26.3 o 26.4.1 y Java 25. No funciona en Folia ni en Spigot.

**Instalación:** baja el `.jar` de [Releases](https://github.com/JJimenez-Sec/fiesta/releases), ponlo en `plugins/`, reinicia y escribe `/fiesta start`. Los jugadores pulsan la invitación del chat o escriben `/fiesta join`.

**Antes de quitar el plugin,** comprueba que `plugins/Fiesta/saved/` está vacía. Si hay un archivo, es de un jugador que se fue a mitad de una fiesta y aún no ha vuelto.

**Cómo se ha hecho:** el código y estos textos están escritos con IA (Claude). El plugin está probado con pruebas automáticas y con bots. Las fiestas de 9 a 12 jugadores aún no se han probado.

**Encargos:** si quieres otro juego, un cambio en este o un plugin propio, [abre una «issue»](https://github.com/JJimenez-Sec/fiesta/issues/new) con lo que buscas, la versión de tu servidor y para cuándo. Recibes precio cerrado y fecha antes de empezar. Trabajo con herramientas de IA y lo pruebo todo en un servidor real antes de entregarlo.

**Licencia:** [GPL-3.0](LICENSE). No es un producto oficial de Minecraft ni está aprobado por Mojang o Microsoft.
