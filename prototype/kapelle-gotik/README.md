# Prototyp: verwunschene Kapelle (Design-Runde zu #13)

Wegwerf-Render aus der Design-Runde, kein Plugin-Code. Er zeigt das Zielbild der Spec #13.

- Gewählt: `gothicDark()` (Westturm von Variante 1, Material und Licht von Variante 4).
- Umgebung: `site()`, `cemeteryWall()`, `overgrow()`, `plots()`.
- Bausteine: `gNave`, `apse`, `steepRoof`, `octTower`, `octSpire`, `pinnaclesAround`, `cornerPinnacles`, `rose`, `portal`.
- Koordinaten wie in `ChapelDesign`: x = Osten, y = oben, z = Süden; Ursprung ist der Boden vor der Altarwand.

Zum Rendern braucht das Skript die Block-Texturen aus dem eigenen Minecraft-Client (entpackt nach `tmp/varianten/tex`). Sie liegen bewusst nicht im Repo.
Aufruf: `java -cp build/classes/java/main prototype/kapelle-gotik/EnchantedChapels.java <ausgabeordner> dunkel`
