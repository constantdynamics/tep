# Tep

Tep maakt van een Android-tablet een rustig dashboard in kleur, een beetje zoals een TRMNL, maar dan donker en
met je eigen apps. Het scherm wisselt langzaam tussen **Orbit** (taken, agenda, dagplan), **HabitRacer**,
**Habit Battle** en **Daily Happy Drawing**. Gemaakt voor de Lenovo Tab P11 (2000 × 1200, liggend), maar het
werkt op elke tablet vanaf Android 8.

| | |
|---|---|
| ![Orbit taken](docs/screenshots/orbitTasks.png) | ![Orbit agenda](docs/screenshots/orbitAgenda.png) |
| ![HabitRacer](docs/screenshots/racer.png) | ![Habit Battle](docs/screenshots/battleScore.png) |
| ![Daily Happy Drawing](docs/screenshots/dhd.png) | ![Instellingen](docs/screenshots/settings.png) |

## Wat het doet

- **Per scherm één groot ding**, in de stijl van de app zelf, gedempt op bijna-zwart.
- **Rotatie**: een schuif voor de tijd per scherm en per app een schuif voor hoe vaak die langskomt. De volgorde
  is willekeurig, maar wel gewogen. Hetzelfde scherm komt nooit twee keer achter elkaar, en waar het kan ook niet
  twee keer dezelfde app.
- **Overvloeien** van scherm naar scherm in 1 tot 4 seconden.
- **Swipen** naar links (volgende) en rechts (terug). Onderin staan stipjes; tik op een stipje om naar dat scherm
  te springen.
- **Belangrijke momenten** springen naar voren (per app aan of uit te zetten):
  - een verrassingscheck van Habit Battle, die je meteen met ja of nee beantwoordt;
  - een afspraak of taak in Orbit die over 10 minuten begint.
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
| HabitRacer | Dashboard → tablet-icoon → *Zet in de cloud* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Habit Battle | Instellingen → *Tep-dashboard* → *Koppelen met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Daily Happy Drawing | Instellingen → *Tep-dashboard* → *Delen met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |

Wat Tep van elke app krijgt:

- **Orbit**: dezelfde gegevens als een tweede Orbit-toestel. Tep schrijft alleen het afvinken van taken terug.
- **HabitRacer** en **Habit Battle**: alles wat nodig is voor streaks en scores. Tep schrijft alleen antwoorden op
  Habit Battle-checks terug (`via: "tep"`).
- **Daily Happy Drawing**: alleen de titel en de tekening van elk moment. Nooit het gesprek, de samenvatting of
  audio.

## Voor ontwikkelaars

- Kotlin + Jetpack Compose, minSdk 26, targetSdk 35. Er is geen Hilt; `TepStore` is de enige plek die gegevens
  bezit.
- `sync/`: de codec, PostgREST-RPC, de last-writer-wins-sync per app, en het koppelen. Voor Orbit is dat CPace
  als responder B, gecontroleerd tegen Orbit's eigen known-answer-waarden.
- `domain/`: pure Kotlin met de regels van elke app (Orbit-agenda en -herhalingen, HabitRacer-race en -streaks,
  Habit Battle-schema en -scores).
- `rotation/`: de gewogen rotatie met geschiedenis.
- Protocol voor HabitRacer, Habit Battle en Daily Happy Drawing: [`docs/PROTOCOL.md`](docs/PROTOCOL.md), met de
  JS-referentieclient in `clients/js/` en de servermigratie in `supabase/migrations/`.

```bash
./gradlew :app:testDebugUnitTest
```

```bash
./gradlew :app:assembleRelease
```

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
