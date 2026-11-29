# Kapelle wird bei neuer Bauversion an Ort und Stelle neu gebaut

Eine bestehende Welt hatte schon die erste Kapelle, als die gotische Kapelle mit Westturm kam. Wir bauen eine Kapelle deshalb beim Serverstart neu, wenn ihre gespeicherte Bauversion älter ist als die aktuelle: an derselben Stelle, und Wegweiser, Kreuze und Friedhofsreihen ziehen in gleicher Reihenfolge mit um. Das geht ohne Admin-Befehl und gilt auch für spätere Design-Änderungen; es ist vertretbar, weil die Spieler die Kapelle noch nicht kannten und um sie herum nichts gebaut war.

Rückfall: Passt der neue Bauraum am alten Ort nicht (ein Grab liegt darin), entsteht die Kapelle an einem neuen Ort und der alte Ort wird freigeräumt (Gras, darüber Luft). Die Bauversion wird erst gespeichert, wenn Wegweiser und Kreuze umgezogen sind; bricht der Start mittendrin ab, zieht der nächste Start erneut um.

## Considered Options

- Alte Kapelle behalten, neue nur für neue Welten: verworfen, die bestehende Welt soll die neue Kapelle bekommen.
- Neubau an neuem Ort mit Abriss der alten als Regelfall: verworfen, mehr Code und eine ungeschützte zweite Kapelle, falls der Abriss scheitert. Er bleibt nur der Rückfall, wenn am alten Ort ein Grab im neuen Bauraum liegt.
- Admin-Befehl statt automatischem Neubau: verworfen, braucht Rechte und muss erst jemand ausführen.

## Consequences

Der geschützte Bereich darf nicht mehr nur aus den Maßen der aktuellen Bauvorlage berechnet werden, sonst passt er nach einer Änderung nicht zur gebauten Kapelle.
