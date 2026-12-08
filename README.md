# Tep

Tep maakt van een Android-tablet een rustig dashboard in kleur, een beetje zoals een TRMNL, maar dan donker en
met je eigen apps. Het scherm wisselt langzaam tussen **Orbit** (taken, agenda, dagplan), **HabitRacer**,
**Habit Battle**, **Daily Happy Drawing** en **Power Booster**. Gemaakt voor de Lenovo Tab P11 (2000 × 1200, liggend), maar het
werkt op elke tablet vanaf Android 8.

| | |
|---|---|
| ![Orbit: nu, de dagklok met Wat nu?](docs/screenshots/orbitNow.png) | ![Orbit: Taken](docs/screenshots/orbitTasks.png) |
| ![Orbit: Je dag](docs/screenshots/orbitPlan.png) | ![Orbit: de week](docs/screenshots/orbitWeek.png) |
| ![HabitRacer: het circuit van vandaag](docs/screenshots/racer.png) | ![HabitRacer: het circuit van de week](docs/screenshots/racerWeek.png) |
| ![HabitRacer: een lopende stopwatch](docs/screenshots/racerStopwatchSolo.png) | ![HabitRacer: twee lopende stopwatches](docs/screenshots/racerStopwatch.png) |
| ![Habit Battle](docs/screenshots/battleHome.png) | ![Habit Battle: verrassingscheck](docs/screenshots/battleCheck.png) |
| ![Power Booster: het volgende moment met Gedaan, Later en Andere optie](docs/screenshots/powerBooster.png) | ![Power Booster: Andere optie](docs/screenshots/powerBoosterOptions.png) |
| ![Daily Happy Drawing](docs/screenshots/dhd.png) | ![Instellingen](docs/screenshots/settings.png) |

## Wat het doet

- **Elk scherm is de app zelf**, nagebouwd vanaf de echte schermen: dezelfde kleuren, lettertypes, iconen en
  dezelfde berekeningen.
  - **Orbit**: vier rustige schermen voor een liggende tablet, elk met één ding en grote letters. *Nu* met de
    ronde dagklok en "Wat nu?", *Taken* met de lijstplaneten, *Je dag* met de tijdlijn en *de week*. Tep neemt
    het palet en de achtergrond over die je in Orbit hebt gekozen.
  - **HabitRacer**: het circuit van HabitRacer 2.5 in de Grand Prix-stijl. Om en om de race van vandaag (jij
    tegen gisteren, vorige week, je beste dag en je gemiddelde, op hetzelfde moment van de dag) en de race van
    de week, met het klassement ernaast. Loopt er een poging van een stopwatch-gewoonte (zoals "Niet roken" of
    "Vasten"), dan komt er een eigen scherm bij: de tijd groot in dagen en uren ("3 d 4 u") in een ring die
    volloopt naar je doel of je volgende mijlpaal.
  - **Habit Battle**: de stijl van Habit Battle v4. Vandaag met de dagring en je score, het weekduel tegen
    vorige week en je gevechten, elk in zijn eigen kleur en met zijn eigen icoon. Een verrassingscheck
    beantwoord je op de tablet (Ja links, Nee rechts) en daarna zie je je score omhoog of omlaag gaan. Tijdens
    een pauze staat dat er rustig bij, en je streak blijft gewoon staan.
  - **Daily Happy Drawing**: de tekening van een moment.
  - **Power Booster**: je energiedag van de telefoon. Links groot het volgende moment (koffie, water, thee,
    bewegen of wandelen) met *waarom nu*, en zodra het bijna zover is ook de stappen. Je tikt op de tablet
    **Gedaan**, **Later** (15 min, 30 min of 1 uur) of **Andere optie**, en dat gaat terug naar je telefoon.
    Rechts hoe ver je bent met koffie, water, beweging, wandelen en thee, en wat er straks nog komt. Na
    *Gedaan* kun je het tien seconden ongedaan maken.
- **Rotatie**: een schuif voor de tijd per scherm en per app een schuif voor hoe vaak die langskomt. De volgorde
  is willekeurig, maar wel gewogen. Hetzelfde scherm komt nooit twee keer achter elkaar, en waar het kan ook niet
  twee keer dezelfde app.
- **Overvloeien** van scherm naar scherm in 1 tot 4 seconden.
- **Swipen** naar links (volgende) en rechts (terug). Onderin staan stipjes; tik op een stipje om naar dat scherm
  te springen.
- **Belangrijke momenten** springen naar voren (per app aan of uit te zetten):
  - een verrassingscheck van Habit Battle, die je meteen met ja of nee beantwoordt;
  - een afspraak in Orbit die over 10 minuten begint (dan komt *Nu*, met "Zo meteen" in Wat nu?) of een taak
    met een tijd (dan komt *Taken*);
  - een moment van Power Booster, van een paar minuten ervoor (net als de herinnering op je telefoon) tot je
    het afvinkt. Swipe je weg, dan komt het na de normale schermtijd terug.
- **Afvinken**: Orbit-taken vink je op de tablet af. Een herhalende taak krijgt meteen zijn volgende keer, net
  als in Orbit zelf.
- **Instellingen** via het tandwiel dat verschijnt als je het scherm aanraakt. Je kunt er een pincode op zetten.

## Zuinig en zuinig op het scherm

- Donkere achtergrond, nergens puur wit, en een helderheidsschuif (standaard 35 %).
- **Pixelverschuiving**: het hele beeld schuift elke twee minuten een paar pixels, zodat niets uren stilstaat.
  Elk scherm wisselt bovendien regelmatig.
- **Schermtijden**: standaard aan van 09:00 tot 17:00 en in het weekend uit.
  - Buiten die tijden houdt Tep het scherm niet meer wakker, dus het gaat uit na de schermtime-out van de tablet.
    Wil je dat het meteen uitgaat? Zet dan "Scherm vergrendelen op de eindtijd" aan; dat vraagt eenmalig om
    apparaatbeheer.
  - Op de begintijd zet een wekker het scherm vanzelf weer aan.
  - Tik je buiten de tijden op het scherm, dan zie je Tep vijf minuten.
- **Pauze of vakantie**: kies "Tot morgen", "Een week" of "Tot ik hem aanzet".
- **Gegevens** worden elk kwartier bijgewerkt, alleen zolang het scherm aan is.

## Accu

Rechtsboven staat alleen een icoontje als het ertoe doet:

- **rood** zodra de accu onder de drempel komt (standaard 20 %, met een schuif in te stellen);
- **een bliksem** zolang de tablet laadt;
- **blauw met een stekker** zodra hij tijdens het laden 80 % haalt. Dat is het teken dat je de stekker eruit kunt
  halen; zo gaat de accu langer mee.

## Installeren

1. Open op de tablet de nieuwste release: <https://github.com/constantdynamics/tep/releases/latest>.
2. Download `tep-x.y.z.apk` en open hem. Android vraagt één keer of je browser apps mag installeren; zeg ja.
3. Open Tep. Wil je eerst zien hoe het eruitziet? Tik op het scherm, kies het tandwiel en zet **Demo** aan.
4. Staat er een nieuwe versie klaar, dan verschijnt rechtsonder een klein update-icoon. Tik erop om hem te
   downloaden.

Tip: zet in de Android-instellingen de schermtime-out op een paar minuten. Tep houdt het scherm zelf aan zolang
het aan moet blijven.

## Koppelen

Alles wordt **end-to-end versleuteld**: de server ziet alleen versleutelde blokjes. De sleutel gaat via de
QR-code rechtstreeks van je telefoon naar de tablet. Scan zo'n code dus alleen met je eigen tablet.

| App | Op de telefoon | Op de tablet |
|---|---|---|
| Orbit (vanaf 2.1) | Meer → *Apparaten koppelen* → *Toon mijn QR-code* | Tandwiel → *Koppelen met QR-code*, of typ de code van 8 tekens |
| HabitRacer (vanaf 2.6) | Instellingen → blok *Tep* → *Koppel met Tep* → *Zet in de cloud* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Habit Battle (vanaf 4.4, alleen via wifi) | Instellingen → *Tep-dashboard* → *Koppelen met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Daily Happy Drawing | Instellingen → *Tep-dashboard* → *Delen met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Power Booster (vanaf 1.1, alleen via wifi thuis) | Instellingen → *Tablet (Tep)* → *Koppel met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |

Power Booster gebruikt geen server: telefoon en tablet praten rechtstreeks met elkaar, alleen als ze op
hetzelfde wifi-netwerk zitten. De telefoon vindt Tep vanzelf. Lukt dat niet (sommige routers blokkeren dat),
dan staat in Tep bij Power Booster het adres, zoals `192.168.1.23:47474`; typ dat in Power Booster bij
*Tablet (Tep)*.

Wat Tep van elke app krijgt:

- **Orbit**: dezelfde gegevens als een tweede Orbit-toestel. Tep schrijft alleen het afvinken van taken terug.
- **HabitRacer** en **Habit Battle**: alles wat nodig is voor streaks en scores. Tep schrijft alleen antwoorden op
  Habit Battle-checks terug (`via: "tep"`), en het schema van een dag als de tablet die als eerste nodig heeft.
  Tep volgt de weekdagen en de frequentie per gewoonte, vraagt per check alleen de gewoontes die dan aan de beurt
  zijn en laat op een pauzedag de checks weg. Staat er een check open, dan synct Tep elke minuut.
- **Daily Happy Drawing**: alleen de titel en de tekening van elk moment. Nooit het gesprek, de samenvatting of
  audio.
- **Power Booster**: alleen de dag van vandaag zoals de app hem toont (momenten, voortgang, dagtype), elke
  minuut zolang de app open is en anders elk kwartier en vlak voor elk moment. Tep stuurt alleen *Gedaan*,
  *Later*, *Andere optie* en *ongedaan maken* terug.

## Voor ontwikkelaars

- Kotlin + Jetpack Compose, minSdk 26, targetSdk 35. Er is geen Hilt; `TepStore` is de enige plek die gegevens
  bezit.
- `sync/`: de codec, PostgREST-RPC, de last-writer-wins-sync per app, en het koppelen. Voor Orbit is dat CPace
  als responder B, gecontroleerd tegen Orbit's eigen known-answer-waarden.
- `domain/`: pure Kotlin met de regels van elke app (Orbit-agenda en -herhalingen, HabitRacer-race en -streaks,
  Habit Battle-schema, -scores en -iconen).
- `racer/`: het circuit van HabitRacer 2.5 (geometrie, plaatsing, tekenen), overgenomen uit de app, plus
  `RacerCircuit` dat de dag- en weekrace uit de gesynchroniseerde gegevens opbouwt.
- `rotation/`: de gewogen rotatie met geschiedenis.
- Protocol voor HabitRacer, Habit Battle en Daily Happy Drawing: [`docs/PROTOCOL.md`](docs/PROTOCOL.md), met de
  JS-referentieclient in `clients/js/` en de servermigratie in `supabase/migrations/`.
- `sync/lan/`: de rechtstreekse koppeling met Power Booster in het thuisnetwerk (een kleine HTTP-server plus
  mDNS), zie §8 van het protocol.

```bash
./gradlew :app:testDebugUnitTest
```

```bash
./gradlew :app:assembleRelease
```

### Lettertype en iconen

- [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL Open Font License 1.1), zoals in Orbit.
- [Phosphor Icons](https://github.com/phosphor-icons/core) "regular" (MIT), dezelfde 210 iconen als Orbit.
- [Inter](https://github.com/rsms/inter) (SIL Open Font License 1.1) en
  [Material Symbols Rounded](https://github.com/google/material-design-icons) (Apache 2.0), zoals in Habit Battle.
- [Bebas Neue](https://github.com/dharmatype/Bebas-Neue) en
  [Barlow Condensed](https://github.com/jpt/barlow) (beide SIL Open Font License 1.1), zoals in HabitRacer 2.5.

Zie [`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md).

### Ondertekenen

Android installeert een update alleen over de vorige heen als beide met dezelfde sleutel zijn ondertekend.

- Elke push wordt in GitHub Actions getest en gebouwd. Komt er op de hoofdbranch een nieuwe `tepVersionName`
  (in `app/build.gradle.kts`), dan wordt dat vanzelf een release met de APK.
- Voor een vaste sleutel zet je eenmalig deze repository-secrets (Settings → Secrets and variables → Actions):
  - `TEP_KEYSTORE_B64`: de keystore in base64;
  - `TEP_KEYSTORE_PASSWORD`;
  - optioneel `TEP_KEY_ALIAS` (standaard `tep`) en `TEP_KEY_PASSWORD`.
- Zonder die secrets ondertekent de build met een tijdelijke sleutel. Een volgende versie installeert dan niet
  over de vorige heen: je moet Tep eerst verwijderen en daarna opnieuw koppelen.
