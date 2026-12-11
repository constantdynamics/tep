# Onderdelen van derden

## Outfit (lettertype)

`app/src/main/res/font/outfit_*.ttf` zijn vaste gewichten (400, 500, 600, 700) van het variabele lettertype Outfit,
zoals Orbit het gebruikt.

Copyright 2021 The Outfit Project Authors (https://github.com/Outfitio/Outfit-Fonts)

This Font Software is licensed under the SIL Open Font License, Version 1.1. The license is available with a FAQ
at https://openfontlicense.org.

## Inter (lettertype)

`app/src/main/res/font/inter_*.ttf` (400, 500, 600, 700, 800), zoals Habit Battle v4 het gebruikt, en dezelfde
gewichten 400 tot 700 in `tijdlijn/src/main/res/font/` voor de telefoon-app Tijdlijn.

Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter)

Licensed under the SIL Open Font License, Version 1.1; see `licenses/Inter-OFL-1.1.txt`.

## Fraunces, Source Serif 4 en Space Grotesk (lettertypes)

`geschiedenis/src/main/res/font/` voor de Tijdlijn: Fraunces (400, 600 en cursief 400) en Source Serif 4 (400, 600
en cursief 400) voor de atlas op Tep, Space Grotesk (500, 600, 700) voor de telefoon-app. Vaste gewichten van de
variabele lettertypes, gemaakt met fontTools.
`lessen/src/main/res/font/fraunces_{regular,semibold}.ttf` zijn dezelfde Fraunces-bestanden (400 en 600), voor
Ffeerder.

- Fraunces: Copyright 2018 The Fraunces Project Authors (https://github.com/undercasetype/Fraunces). SIL Open Font
  License 1.1; see `licenses/Fraunces-OFL.txt`.
- Source Serif 4: Copyright 2014 The Source Serif 4 Project Authors (https://github.com/adobe-fonts/source-serif).
  SIL Open Font License 1.1; see `licenses/SourceSerif4-OFL.txt`.
- Space Grotesk: Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk).
  SIL Open Font License 1.1; see `licenses/SpaceGrotesk-OFL.txt`.

## Natural Earth (wereldkaart)

`geschiedenis/src/main/assets/geschiedenis/world.bin` is gemaakt met `tools/tijdlijn-map.mjs` uit *Admin 0 –
Countries* (1:50m) van Natural Earth, vereenvoudigd en met de Nederlandse landnamen. Natural Earth is publiek
domein (https://www.naturalearthdata.com/about/terms-of-use/).

## game-icons.net (iconen van HistoRoads)

De iconen van de gebeurtenissen en thema's in HistoRoads (op Tep en op de telefoon) komen van
https://game-icons.net (https://github.com/game-icons/icons), van Lorc, Delapouite en de andere makers die per
icoon in `geschiedenis/src/main/assets/geschiedenis/icons.json` (`authors`) staan. Licentie: Creative Commons
Attribution 3.0 Unported (CC BY 3.0, https://creativecommons.org/licenses/by/3.0/). Ze zijn alleen omgezet naar
paden (de zwarte achtergrond is weggelaten) en in de apps in één kleur getekend.

## Bebas Neue en Barlow Condensed (lettertypes)

`app/src/main/res/font/bebas_neue_regular.ttf` en `barlow_condensed_{500,600,700}.ttf`, zoals HabitRacer 2.5 ze
gebruikt.

- Bebas Neue: Copyright 2010 Dharma Type. SIL Open Font License 1.1; see `licenses/BebasNeue-OFL.txt`.
- Barlow Condensed: Copyright 2017 The Barlow Project Authors (https://github.com/jpt/barlow). SIL Open Font
  License 1.1; see `licenses/BarlowCondensed-OFL.txt`.

## Anthropic Java SDK (Ffeerder)

De telefoon-app Ffeerder gebruikt voor *Vraag Claude* de officiële Java-bibliotheek van Anthropic
(`com.anthropic:anthropic-java`, https://github.com/anthropics/anthropic-sdk-java), met OkHttp en Jackson.
Alle drie: Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0).

## Material Icons (Ffeerder)

De iconen in `lessen` (Ffeerder op de telefoon en op Tep) komen uit Material Icons Extended (Rounded) van
`androidx.compose.material:material-icons-extended`. Copyright Google LLC. Apache License, Version 2.0; see
`licenses/MaterialSymbols-Apache-2.0.txt`.

## Material Symbols Rounded

`app/src/main/res/drawable/hb_ic_*.xml` zijn 80 iconen uit Material Symbols Rounded, dezelfde als in Habit Battle
v4.

Copyright Google LLC. Licensed under the Apache License, Version 2.0; see `licenses/MaterialSymbols-Apache-2.0.txt`.

## Code uit de eigen apps

- `geschiedenis/src/main/assets/geschiedenis/events.json` zijn de gebeurtenissen van Geschiedeniskanalen (zelfde
  eigenaar), gemaakt met `tools/tijdlijn-data.mjs`; `places.json` geeft bij elke gebeurtenis de plaats voor de
  kaart. De kleuren van de thema's en regio's volgen die web-app.

- `app/src/main/java/nl/constantdynamics/tep/racer/Circuit*.kt` komt uit HabitRacer 2.5 (zelfde eigenaar), zodat
  Tep hetzelfde circuit tekent.
- `app/src/main/java/nl/constantdynamics/tep/domain/BattleIcons.kt` komt uit Habit Battle v4
  (`core/HabitIcons.kt`, zelfde eigenaar).

## Phosphor Icons

`app/src/main/java/nl/constantdynamics/tep/ui/OrbitIcons.kt` bevat de paden van 210 iconen uit Phosphor
"regular", dezelfde als in Orbit's `public/icons.svg`.

MIT License

Copyright (c) 2023 Phosphor Icons

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
