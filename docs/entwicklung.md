# Entwicklung: Aufbau, Persistenz, MockBukkit-Fallen

Begriffe: [GLOSSARY.md](../GLOSSARY.md). Bauen und Testserver: [README.md](../README.md).

## Versionen

- Paper 26.3, `paper-api:26.3.build.200-stable` ist gepinnt: genau der Build, gegen den MockBukkit gebaut ist. Neuere Builds werfen `InternalDataLoadException ... version mismatch`. Paper und MockBukkit nur gemeinsam anheben.
- MockBukkit `mockbukkit-v26.3:4.126.1`, JUnit 6. Java 25 kommt über die Gradle-Toolchain (foojay, nach `~/.gradle/jdks`).
- `plugin.yml`, kein `paper-plugin.yml`.
- `gradlew smokeTest` startet echtes Paper und prüft das Log (README, „Lokaler Testserver“). Nach Änderungen an Kapelle, Start oder Persistenz laufen lassen.
- Testergebnisse knapp: `grep -E 'testcase|failure message|skipped message' build/test-results/test/*.xml`

## Aufbau

Ein Paket `de.laurensrinke.hardcore`. `HardcorePlugin` registriert in `onEnable` je Feature einen Listener und bietet Getter an. Ein neues Feature bekommt eine eigene Klasse, in `onEnable` kommt nur die Registrierung.

| Klasse | Aufgabe | data.yml-Key |
|---|---|---|
| `HardcorePlugin` | Tot/Lebend, Login-Sperre, `isDead`, `revive`, `data()`/`saveData()` | `dead` |
| `WorldEnd` | Weltende, `hasEnded()` | `worldEnded` |
| `Grave` (record) / `Graves` | Grab: Blöcke, Schutz, `at(block)`, `remove(grave)` | `graves` |
| `GraveSite` | Ortsfindung für das Grab | – |
| `Revivals` | Wiederbelebung per Totem | `revivals.<uuid>` |
| `Chapel` / `ChapelDesign` | Kapelle: Platzsuche, Bau, Neubau bei neuer Bauversion, Frame-Slots, Friedhofsplätze, `addRow` | `chapel` |
| `ProtectedArea` | Schutz von Kapelle, Friedhof und Altar-Frames | – |
| `Cemetery` | Kreuz zieht nach der Wiederbelebung auf den Friedhof | `cemetery` |
| `Signposts` | Wegweiser in die Altar-Frames | – (die Frames sind der Zustand) |

Abhängigkeiten, die man leicht übersieht:

- Alles, was einen Toten zurückholt, muss vorher `plugin.worldEnd().hasEnded()` prüfen.
- `Revivals.removeCross` ist die einzige Stelle, die ein Kreuz abräumt: Sie ruft `Cemetery.bury`, entfernt Kreuz, Head und Namensschild (TextDisplay, UUID in `grave.nameTag()`) und dann `graves().remove(grave)`. `remove` füllt den Lodestone (Nether/End), nimmt aber das Namensschild nicht mit.
- `GraveSite.fits` lehnt Plätze ab, die die Kapelle (`inChapelArea`), ein anderes Grab oder einen Block mit Inventar treffen würden.
- `Chapel.addRow` besitzt `chapel.plots` und vergrößert die geschützte Box (`chapel.area`). Andere Klassen schreiben den Key `chapel` nicht.
- Bauversion: Jede Änderung an `ChapelDesign` erhöht `ChapelDesign.VERSION`. Beim nächsten Start baut `Chapel.loadOrBuild` dann neu (ADR 0001): erst `Signposts.takeDown` und `Cemetery.heads`, dann Abriss und Bau, dann `Signposts.hangUp` und `Cemetery.moveTo`, zuletzt speichert es `chapel.version`. Passt der neue Bauraum am alten Ort nicht (`Chapel.fits`: ein Grab darin), baut es an einem neuen Ort und räumt den alten frei. Deshalb entsteht `Cemetery` in `onEnable` vor der Kapelle.
- Der Schutzbereich steht in `chapel.area` und wird nie aus den Maßen der aktuellen Vorlage neu berechnet. Daten ohne `area` (Version 1) bekommen die alte Box x −10..10, z −1..35.
- `plugin.chapel()` ist null, wenn kein Platz gefunden wurde (auch in Testwelten aus Stein).

## Persistenz

- Eine Datei `plugins/Hardcore/data.yml` (YamlConfiguration), in `onEnable` geladen und bei jeder Änderung sofort gespeichert. Neue Daten bekommen einen eigenen Top-Level-Key.
- Zustand nur in `onEnable` aufbauen, nie per Feld-Initialisierer: Der Neustart-Test (`restartPlugin` = disable + enable derselben Instanz) beweist sonst nichts.
- Tote werden im `AsyncPlayerPreLoginEvent` abgelehnt, also auf einem Async-Thread. Daten, die dort gelesen werden, thread-safe halten.

## Tests

- Vorlage: `DeadPlayerTest`, mit den Helfern `die`, `logIn` und `restartPlugin`.
- Stirbt der einzige Lebende, tritt das Weltende ein. Tests lassen deshalb vorher einen zweiten Spieler joinen, z. B. `server.addPlayer().disconnect()`.
- `addSimpleWorld` hat Boden nur bis y=4, ein Tod bei y=64 gilt dort als „in der Luft“. Für Tests mit Grab-Positionen: `new WorldMock(Material.STONE, -64, 320, 63)`, dann `setName` und `server.addWorld`. Auf minHeight liegt immer Bedrock.
- Biome je Test: eine WorldMock-Subklasse mit überschriebenem `getBiome(x,y,z)` und `getBiome(Location)`.
- Stirbt in einem Test jemand in einer Overworld mit Kapelle, braucht der Test `MockBukkit.mock(new SignpostTest.MapServer())`, weil `MapViewMock` kein Center und kein Tracking kann.
- Kapellen-Vorschau: `gradlew compileJava`, dann `java -cp build/classes/java/main tools/ChapelPreview.java <ordner>` mit Java 25 aus `~/.gradle/jdks`.

## MockBukkit-Fallen

- Nicht implementierte Methoden werfen `UnimplementedOperationException`, JUnit wertet das als SKIPPED; `gradlew test` scheitert dann und nennt die übersprungenen Tests. Bekannte Fälle und Ersatz:
  - `player.damage(x, DamageSource)` → `player.setHealth(0)` (feuert PlayerDeathEvent)
  - `Entity.getFacing()` → aus dem Yaw berechnen
  - `Sign.setWaxed` → Text über `SignChangeEvent` schützen
  - `MapView` Center/Tracking → `SignpostTest.MapServer`
- Die Plugin-Klasse darf nicht `final` sein (MockBukkit subklassiert sie).
- `JavaPlugin.getPlugin(...)` wirft. Stattdessen `Bukkit.getPluginManager().getPlugin("Hardcore")`.
- `PlayerKickEvent`: Die Kick-Nachricht steht in `leaveMessage()`, nicht in `reason()`.
- Nach `kick()` geht `PlayerMock.reconnect()` nicht. Neuer Login: `server.addPlayer(new PlayerMock(server, name, uuid))`. `addPlayer` feuert PreLogin, Login und Join; bei Ablehnung ist der Spieler danach offline.
- Geplante Tasks laufen erst mit `server.getScheduler().performOneTick()`.
- `BlockMock.getLocation()` gibt das interne Objekt zurück, und `.add()` verschiebt den Block. Immer `clone()` oder `new Location(...)`.
- Chest-Inhalt über `((Chest) block.getState()).getBlockInventory()` schreiben, danach kein `update()`, sonst wird der Inhalt zurückgesetzt (auch auf Paper). Skull: erst Owner + `update()`, dann die Rotation per `setBlockData`.
- Tags wie `Tag.DIRT` und `Tag.LEAVES` sind leer, daher eigene Material-Sets.
- `createBlockData` kennt manche States nicht (iron_bars east/north, iron_chain axis, soul_lantern hanging). `Chapel.blockData` fällt dann auf den nackten Block zurück und loggt „Kapelle: unbekannter Block-State“; auf echtem Paper lässt `gradlew smokeTest` diese Warnung scheitern. Den Text nur zusammen mit dem Muster in `build.gradle.kts` ändern.
- `ItemStack.clone()` (auch in `ItemFrame.setItem`) verliert Data Components wie MAP_DECORATIONS; Meta bleibt. `setData` nach `editMeta` aufrufen, nicht davor.
- `HangingBreakByEntityEvent` braucht eine `DamageSource`: `DamageSource.builder(DamageType.PLAYER_ATTACK).withDirectEntity(p).build()`.
- `player.assertSoundHeard(Sound)` hört auch `world.playSound`. `ItemStack.subtract()` auf dem Live-Stack aus `getInventory().getItem(slot)` wirkt.
