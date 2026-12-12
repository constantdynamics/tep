# Tep

Tep maakt van een Android-tablet een rustig dashboard in kleur, een beetje zoals een TRMNL, maar dan donker en
met je eigen apps. Het scherm wisselt langzaam tussen **Orbit** (taken, agenda, dagplan, weekdoelen), **HabitRacer**,
**Habit Battle**, **Daily Happy Drawing** en **Power Booster**, met daartussen elke keer een stukje geschiedenis op
**HistoRoads** (voorheen de Tijdlijn). En een paar keer per dag vraagt hij je iets te onthouden voor
**Memorytrimmert**, en **Ffeerder** laat je af en toe een levensles zien die je niet te laat wilt leren. Gemaakt
voor de Lenovo Tab P11 (2000 × 1200, liggend), maar het werkt op elke tablet vanaf
Android 8.

| | |
|---|---|
| ![Orbit: nu, de dagklok met Wat nu?](docs/screenshots/orbitNow.png) | ![Orbit: Taken](docs/screenshots/orbitTasks.png) |
| ![Orbit: Je dag](docs/screenshots/orbitPlan.png) | ![Orbit: de week](docs/screenshots/orbitWeek.png) |
| ![Orbit: weekdoelen en spaarpot](docs/screenshots/orbitGoals.png) | ![Orbit: aftellen](docs/screenshots/orbitCountdown.png) |
| ![HabitRacer: het circuit van vandaag](docs/screenshots/racer.png) | ![HabitRacer: het circuit van de week](docs/screenshots/racerWeek.png) |
| ![HabitRacer: een lopende stopwatch](docs/screenshots/racerStopwatchSolo.png) | ![HabitRacer: twee lopende stopwatches](docs/screenshots/racerStopwatch.png) |
| ![HabitRacer: inchecken op de tablet](docs/screenshots/racerCheckIn.png) | |
| ![Habit Battle](docs/screenshots/battleHome.png) | ![Habit Battle: verrassingscheck](docs/screenshots/battleCheck.png) |
| ![Power Booster: het volgende moment met Gedaan, Later en Andere optie](docs/screenshots/powerBooster.png) | ![Power Booster: Andere optie](docs/screenshots/powerBoosterOptions.png) |
| ![Power Booster: een moment als banner linksboven op Orbit](docs/screenshots/powerBoosterBanner.png) | ![Power Booster: de banner open, met Gedaan, Later en Andere optie](docs/screenshots/powerBoosterBannerOpen.png) |
| ![HistoRoads: rond één bekende gebeurtenis](docs/screenshots/tijdlijn.png) | ![HistoRoads: een thema in een periode, met een weetje](docs/screenshots/tijdlijnThema.png) |
| ![HistoRoads: een gebeurtenis als plaat uit een atlas](docs/screenshots/tijdlijnDetail.png) | ![HistoRoads: het register met thema's en regio's](docs/screenshots/tijdlijnFilters.png) |
| ![Daily Happy Drawing](docs/screenshots/dhd.png) | ![Instellingen](docs/screenshots/settings.png) |
| ![Memorytrimmert: onthoud dit](docs/screenshots/memoryRemember.png) | ![Memorytrimmert: wat was het?](docs/screenshots/memoryAsk.png) |
| ![Ffeerder: een levensles, bewaard](docs/screenshots/ffeerderTep.png) | ![Ffeerder: na Niet interessant](docs/screenshots/ffeerderTepLearned.png) |
| ![Een nieuwe versie met iets wat je omcirkelde](docs/screenshots/updateBanner.png) | ![Na de update: het vinkje bij de pen, open](docs/screenshots/updateDone.png) |

## Wat het doet

- **Elk scherm is de app zelf**, nagebouwd vanaf de echte schermen: dezelfde kleuren, lettertypes, iconen en
  dezelfde berekeningen.
  - **Orbit**: zes rustige schermen voor een liggende tablet, elk met één ding en grote letters. *Nu* met de
    ronde dagklok en "Wat nu?", *Taken* met de lijstplaneten, *Je dag* met de tijdlijn en *de week*. Tep neemt
    het palet en de achtergrond over die je in Orbit hebt gekozen. Vanaf Orbit 2.2 komen er twee bij:
    - *Weekdoelen*: de doelen van deze week met hun voortgang en punten, de weekscore met de grenzen voor brons,
      zilver en goud, en de spaarpot met de beloning waar je voor spaart ("Nog 12 tot Avondje bioscoop").
    - *Aftellen*: de eerstvolgende afspraak of taak met een tijd, als die binnen het venster uit Orbit valt
      (standaard 2 uur). Een ring loopt leeg naar de start en kleurt van je accentkleur via oranje (15 minuten)
      naar rood (5 minuten); in de laatste minuut staat er "begint nu".
  - **HabitRacer**: het circuit van HabitRacer 2.5 in de Grand Prix-stijl. Om en om de race van vandaag (jij
    tegen gisteren, vorige week, je beste dag en je gemiddelde, op hetzelfde moment van de dag) en de race van
    de week, met het klassement ernaast. Vanaf Tep 1.11.0 (HabitRacer 2.8) staat het circuit in de kleur van je
    plek: paars op P1, dan groen, geel en oranje, en rood als je laatste bent; de dag en de week hebben elk hun
    eigen kleur. Vanaf Tep 1.17.0 (HabitRacer 2.10) telt elke sector zoals in de app: een waarde of een
    stopwatch-poging vult hem naar je plek tussen je eerdere waarden of pogingen (P1 een hele sector, de laatste plek
    niets), of tegen je gemiddelde en je langste poging, wat je in HabitRacer bij *Score per sector* kiest. Ook
    stopwatch-gewoontes rijden dan mee, voor jou en je spookauto's. Onder het circuit hangen de kettingen van je gewoontes met een lopende reeks (hooguit vier): een
    langzaam draaiende ring met een gouden kraal voor elke dag (of week) van je reeks en het aantal in het midden.
    Is je reeks in gevaar en ben je later dan normaal, dan komt er een barst in de laatste kraal die met de dag
    dieper wordt, tot hij in het laatste uur voor 23:00 bijna breekt. Loopt er een poging van een stopwatch-gewoonte
    (zoals "Niet roken" of "Vasten"), dan komt er een eigen scherm bij: de tijd groot in dagen en uren ("3 d 4 u")
    in een ring die volloopt naar je doel of je volgende mijlpaal.
  - **Habit Battle**: de stijl van Habit Battle v4. Vandaag met de dagring en je score, het weekduel tegen
    vorige week en je gevechten, elk in zijn eigen kleur en met zijn eigen icoon. Een verrassingscheck
    beantwoord je op de tablet (Ja links, Nee rechts) en daarna zie je je score omhoog of omlaag gaan. Tijdens
    een pauze staat dat er rustig bij, en je streak blijft gewoon staan.
  - **Daily Happy Drawing**: de tekening van een moment.
  - **Words of Wisdom**: één tekst tegelijk, groot en rustig in crème, boven een gouden zon die opkomt aan een
    sterrenhemel. Je eigen levenslessen en losse quotes; elke keer een andere, en pas als ze allemaal geweest zijn
    komt er een terug. Je voegt ze toe in Tep op zak: typen, een lijst plakken of een foto van een tekst.
  - **Fotolijst**: foto's die je in Tep op zak uit je galerij kiest, zo groot als past.
  - **Ffeerder**: een levensles uit de telefoon-app Ffeerder, met *waarom*, *hoe* en *let op*, op een donkere
    achtergrond met een band in de kleur van de categorie. De eerste keer op een dag de tip van de dag, daarna elke keer een andere. Tik op het hart om hem te
    bewaren, of op *Niet interessant*: dan komt hij nooit terug en krijg je minder van dat soort tips (vanaf Tep
    1.12.0, zie [Ffeerder](#ffeerder)).
  - **Power Booster**: je energiedag van de telefoon. Links groot het volgende moment (koffie, water, thee,
    bewegen of wandelen) met *waarom nu*, en zodra het bijna zover is ook de stappen. Je tikt op de tablet
    **Gedaan**, **Later** (15 min, 30 min of 1 uur) of **Andere optie**, en dat gaat terug naar je telefoon.
    Rechts hoe ver je bent met koffie, water, beweging, wandelen en thee, en wat er straks nog komt. Na
    *Gedaan* kun je het tien seconden ongedaan maken. Eerder of later wakker geworden? Tik rechtsboven op
    **Wakker 07:00** en kies de echte tijd: de rest van de dag schuift op je telefoon mee (vanaf Tep 1.8.0).
    Is het een oefening met een filmpje (vanaf Tep 1.16.0 en Power Booster 1.5.0: alle beweegoefeningen, niet
    ademhaling en ogen), dan staat zolang hij aan de beurt is rechts groot een figuur die hem voordoet, steeds
    opnieuw, zonder achtergrond; vanaf Tep 1.16.1 beweegt hij meteen. Tep haalt elk filmpje één keer op via wifi (van de GitHub-release van Power
    Booster) en bewaart het; zonder wifi staat er gewoon de voortgang.
  - **HistoRoads** (voorheen Tijdlijn): elke keer een klein stukje geschiedenis uit Geschiedeniskanalen (ruim 1000
    gebeurtenissen, die zitten in Tep zelf; er hoeft niets gekoppeld), in de stijl van een oude atlas. Elke
    gebeurtenis heeft een eigen icoon in inkt, van [game-icons.net](https://game-icons.net). Om en om een tijdvak rond één
    bekende gebeurtenis (*Anno 1492: wat gebeurde er nog meer in de wereld?*) en een thema in een periode
    (*Uitvindingen in de 19e eeuw*). Bovenin die gebeurtenis groot, met een echte wereldkaart (Natural Earth) waarop
    de stad met een speld staat, of de streek zacht oplicht, en *Wist je dat…*: tik voor het volgende weetje.
    Daaronder de tijdlijn als liniaal met banen en namen; wat door het hele beeld loopt staat apart op de regel
    *Lopend*. Sleep en knijp door de tijd, of gebruik *← 100 jaar / 100 jaar →*, − en + en de schuif onderin; ↺
    brengt je terug bij het begin. Tik op een gebeurtenis voor de plaat: weetjes, de denkprikkel, de kaart, wat er
    tegelijkertijd gebeurde (tik om ernaartoe te springen) en de verhaallijn. In het *Register* (Filters) zet je
    thema's en regio's aan en uit; dat blijft bewaard en bepaalt ook welke stukjes langskomen. Zolang je het scherm
    aanraakt blijft het staan; anderhalve minuut na de laatste aanraking gaat Tep verder.
- **Rotatie**: een schuif voor de tijd per scherm en per app een schuif voor hoe vaak die langskomt. De volgorde
  is willekeurig, maar wel gewogen. Hetzelfde scherm komt nooit twee keer achter elkaar, en waar het kan ook niet
  twee keer dezelfde app.
- **Overvloeien** van scherm naar scherm in 1 tot 4 seconden.
- **Swipen** naar links (volgende) en rechts (terug). Onderin staan stipjes; tik op een stipje om naar dat scherm
  te springen.
- **Belangrijke momenten** springen naar voren (per app aan of uit te zetten):
  - een verrassingscheck van Habit Battle, die je meteen met ja of nee beantwoordt;
  - een spookauto van HabitRacer die je inhaalt (gisteren, vorige week, je beste dag of je gemiddelde). Dan komt
    het racescherm met de race van vandaag, één keer per inhaalmoment, tot 20 minuten erna en alleen als hij je dan
    nog voor is (vanaf Tep 1.11.0). Dit staat aan, ook op een tablet die je al had; uitzetten kan bij
    Instellingen, HabitRacer;
  - een afspraak in Orbit die over 10 minuten begint, of een taak met een tijd. Dan komt *Aftellen*; staat dat
    scherm uit, dan *Nu* (met "Zo meteen" in Wat nu?) of *Taken*.

  Een moment van **Power Booster** springt niet naar voren en houdt geen scherm meer vast (vanaf Tep 1.13.0). Van
  een paar minuten ervoor (net als de herinnering op je telefoon) tot je het afvinkt staat het als kleine banner
  linksboven, over elk scherm heen, en de schermen wisselen gewoon door: *Glas water · 14:30*, en *nu* zodra het
  zover is. Tik op de banner en eronder komen **Gedaan**, **Later** en **Andere optie**, met het filmpje van de
  oefening erboven als die er een heeft (vanaf Tep 1.16.0). *Later* en *Andere optie*
  tonen hun keuzes op dezelfde plek; na *Gedaan* kun je het tien seconden ongedaan maken. Tik je niets, dan klapt
  hij na een halve minuut weer in. Op het Power Booster-scherm zelf staat geen banner, daar staan de knoppen al.

  Tik je op het Power Booster-scherm **Gedaan**, **Later** of **Andere optie**, dan staat er twee seconden een groen
  vinkje en gaat Tep door naar het volgende scherm; *Ongedaan maken* staat dan tien seconden linksboven, op de plek
  van de banner (vanaf Tep 1.14.0). Je telefoon neemt een tik binnen een paar seconden over zolang zijn scherm aan
  staat, en de herinnering daar verdwijnt vanzelf (vanaf Power Booster 1.4.0, zie hieronder).
- **Afvinken**: Orbit-taken vink je op de tablet af. Een herhalende taak krijgt meteen zijn volgende keer, net
  als in Orbit zelf.
- **Inchecken voor HabitRacer** (vanaf HabitRacer 2.7): tik op een HabitRacer-scherm en kies *Inchecken*. Per
  gewoonte vink je af, vul je een waarde in met − en + en *Bewaar*, maak je het ongedaan, of start en stop je een
  stopwatch (*Einde* vraagt het nog één keer). De telefoon neemt het binnen een paar seconden over zolang
  HabitRacer open is. Na anderhalve minuut zonder aanraking gaat het scherm vanzelf dicht.
- **Instellingen** via het tandwiel dat verschijnt als je het scherm aanraakt. Je kunt er een pincode op zetten.
- **Inspreken voor Orbit**: met Orbit gekoppeld staat er naast het tandwiel ook een microfoon. Je spreekt in, de
  tablet maakt er zelf tekst van (er gaat geen geluid weg), en Orbit's *Opruimen* zet de leestekens goed en
  stelt voor of het een notitie, taak of afspraak is ("Tandarts bellen · morgen 14:30"). Jij kiest wat er
  bewaard wordt en kunt de tekst eerst nog aanpassen. Opruimen loopt via Orbit's functie `orbit-tidy` op
  Supabase (de sleutel voor Claude staat alleen daar); zonder die functie wordt het gewoon een notitie.
- **Omcirkelen en Stuur naar Claude**: naast het tandwiel staat een pen. Daarmee omcirkel je wat je op het scherm
  ziet, in rood, geel, groen of blauw, met per cirkel een getypte of ingesproken notitie. Met *Stuur naar Claude*
  gaat het naar Claude, die het zelf doorvoert en zo nodig een nieuwe versie uitbrengt; alleen als iets echt
  onduidelijk is, vraagt Claude het je eerst in de chat (zie [Omcirkelen: van cirkel tot nieuwe versie](#omcirkelen-van-cirkel-tot-nieuwe-versie)).
- **Updates**: Tep kijkt elk kwartier of er een nieuwe versie is. Dan staat er rechtsonder een banner, *Tep 1.15.1
  staat klaar* (of *Je omcirkeling is verwerkt* als er iets in zit wat je omcirkelde), met wat er nieuw is. Tik erop:
  Tep haalt de update zelf op en opent het installatiescherm van Android, en jij tikt alleen op *Installeren*.
  Daarna gaat Tep vanzelf weer open, met een groen vinkje bij de pen; tik erop om te zien wat er is verwerkt (vanaf
  Tep 1.15.0). De eerste keer vraagt Android of Tep apps mag installeren; zet dat aan.

## Tep op zak

De telefoon-app bij Tep ([`docs/TEP-OP-ZAK.md`](docs/TEP-OP-ZAK.md)). Daarmee stel je de tablet in vanaf je
telefoon (alles achter het tandwiel, *toon nu* en de schermtijden), voeg je teksten en foto's toe, koppel je apps
door hun QR-code met je telefoon te scannen, en omcirkel je wat de tablet op dat moment laat zien.

- Koppelen: open Tep op zak → *Koppel met je tablet* → *Toon QR-code*, en scan die op de tablet (tandwiel →
  *Koppelen met QR-code*). Alles gaat end-to-end versleuteld, net als bij de andere apps; foto's alleen via wifi.
- **Stuur naar Claude** gebruikt een geplande taak in Claude met een API-trigger. Plak in Tep op zak onder *Claude*
  de URL (of alleen het id, `trig_…`) en de token van die taak. Het omcirkelde plaatje met je notities gaat naar
  een aparte, afgeschermde inbox (bewust niet end-to-end versleuteld, zodat Claude het kan lezen). Alleen met een
  eenmalige sleutel per bericht is het op te halen, en na 7 dagen wordt het gewist.

## Omcirkelen: van cirkel tot nieuwe versie

Vanaf Tep 1.15.0 gaat omcirkelen vanzelf door tot een nieuwe versie op de tablet:

1. Je omcirkelt iets (op de tablet of in Tep op zak) en tikt op *Stuur naar Claude*.
2. De Claude-taak *Omcirkelen* (Opus 5.5, extra hoge inspanning) haalt het plaatje op, bekijkt je cirkels en
   notities, en voert het door op een eigen branch. De kleuren hebben geen vaste betekenis: je notitie bepaalt wat
   er gebeurt. Alleen als iets echt onduidelijk is, stelt Claude eerst vragen in de chat. Claude verhoogt het
   versienummer en maakt een pull request met het label `omcirkel`, met als titel in één zin wat er voor jou
   verandert.
3. De robot in GitHub ([`.github/workflows/omcirkel.yml`](.github/workflows/omcirkel.yml)) merget die pull request
   zodra de build groen is, en start dan de release met je eigen sleutel. Hij merget alleen een branch `claude/…`
   uit deze repository naar de hoofdbranch, en nooit iets dat de workflows, `.claude/`, de database (`supabase/`),
   de Gradle-wrapper, de root-buildbestanden of de ondertekening verandert. Dan zet hij er een reactie bij en wacht
   hij op jou.
4. Claude wacht op de release ([`tools/wacht-op-release.sh`](tools/wacht-op-release.sh)). Mislukt de build, dan
   repareert Claude het nog twee keer zelf. Daarna krijg je een pushmelding met wat er per cirkel is gedaan en de
   link. Zit de oorzaak in een andere app (zoals Orbit), dan maakt Claude daar een pull request die je zelf merget.
5. Binnen een kwartier staat de banner op de tablet: *Je omcirkeling is verwerkt*. Wat er nieuw is, komt uit de
   release (*Nieuw in Tep x.y.z*, met *(omcirkeld)* achter wat van een cirkel kwam).

De Claude-taak heet *Omcirkelen* en staat in Claude bij je geplande taken, met als model Opus 5.5. Zijn opdracht zegt
alleen dat hij [`.claude/omcirkelen.md`](.claude/omcirkelen.md) moet volgen; daar staat de werkwijze, zodat een
verbetering alleen een pull request is (die de robot nooit vanzelf merget). Dat Claude in deze repository standaard met
extra hoge inspanning werkt, staat in [`.claude/settings.json`](.claude/settings.json).

## HistoRoads op je telefoon

Dezelfde geschiedenis als losse app voor je telefoon (gemaakt voor de Samsung A52), als *Nachtlijn*: de tijd
loopt van boven naar beneden, met de gebeurtenissen als lichtpuntjes en lijnen op de nacht en hun namen ernaast.
Sleep door de tijd en knijp om te zoomen; bovenin de tijdperken en *Lopend* (wat door het hele beeld loopt),
onderin de hele geschiedenis als stippen om naartoe te springen. Tik op een naam voor de gebeurtenis op het hele
scherm: de jaren groot in goud met het icoon van de gebeurtenis, een kaart met stippen, de weetjes een voor een, de denkprikkel, wat ermee
verbonden is en de verhaallijn. Verder zoeken, filters op thema en regio, kleuren per thema of regio en de gouden
knop *Ontdek*. Een gebeurtenis die je vanuit een andere opent, begint bovenaan; met terug kom je weer waar je was.
Alles werkt zonder internet; alleen om te zien of er een nieuwe versie is, kijkt hij in de nieuwste
release van Tep.

| | | |
|---|---|---|
| ![HistoRoads op de telefoon](docs/screenshots/tijdlijnPhone.png) | ![Een gebeurtenis op de telefoon](docs/screenshots/tijdlijnPhoneDetail.png) | ![Filters op de telefoon](docs/screenshots/tijdlijnPhoneFilters.png) |

De gebeurtenissen komen uit de web-app [Geschiedeniskanalen](https://github.com/constantdynamics/geschiedeniskanalen)
(nu 2.13.1, 1027 gebeurtenissen; wat er dan nog dubbel in staat, met dezelfde naam in dezelfde tijd, laten de apps
één keer zien). Bij elke gebeurtenis hoort een plaats op de kaart (`places.json`). Na een nieuwe versie haal je de
gebeurtenissen zo opnieuw op, vanuit de map van Tep:

```bash
node --experimental-strip-types tools/tijdlijn-data.mjs ../geschiedeniskanalen
```

Een nieuwe gebeurtenis zonder plaats krijgt op de kaart alleen zijn regio, en de test `CatalogTest` meldt hem: zet
zijn plaats (naam, breedte, lengte en `city`, `exact` of `region`) dan in `places.json`. De wereldkaart
(`world.bin`) komt uit [Natural Earth](https://www.naturalearthdata.com/) (1:50m, landen) en maak je zo opnieuw:

```bash
node tools/tijdlijn-map.mjs pad/naar/ne_50m_admin_0_countries.geojson
```

Geen emoji: elke gebeurtenis heeft een eenkleurig icoon van [game-icons.net](https://game-icons.net) (CC BY 3.0),
per gebeurtenis gekozen, met het icoon van zijn thema als reserve. Welke gebeurtenis welk icoon heeft, staat in
`icons.json`, samen met de tekeningen die de apps gebruiken en hun makers. Na een nieuwe keuze of nieuwe
gebeurtenissen maak je dat bestand zo opnieuw (een nieuwe gebeurtenis zonder eigen icoon krijgt dat van zijn thema):

```bash
git clone --depth 1 https://github.com/game-icons/icons.git /tmp/game-icons
python3 tools/game-icons.py /tmp/game-icons [keuzes.json]
```

## Memorytrimmert

Een app voor je telefoon die je **kortetermijn- en werkgeheugen** traint, met Tep erbij voor het vasthouden. Het gaat
niet om dingen blijvend onthouden, maar om hoeveel je even kunt vasthouden en hoe lang.

| | | |
|---|---|---|
| ![Memorytrimmert: vandaag](docs/screenshots/memoryToday.png) | ![Memorytrimmert: een ronde cijfers](docs/screenshots/memoryPlay.png) | ![Memorytrimmert: voortgang](docs/screenshots/memoryProgress.png) |

- **Op de telefoon: snel onthouden.** Tien spellen: *Cijfers* (vooruit en achterstevoren), *Blokjes* (Corsi),
  *Kleuren*, *Letters*, *Op volgorde* (letters en cijfers door elkaar), *Wat is er veranderd?*, *Wat stond waar?*,
  *Kleur bij vorm* en *Met afleiding* (letters onthouden terwijl je tussendoor sommen controleert). Een ronde is
  12 keer. Elke dag is er een **uitdaging van de dag**: steeds een ander spel. Daarnaast speel je vrij.
- **Op Tep: vasthouden.** Een paar keer per dag (standaard 8, verspreid over de schermtijden) toont de tablet
  *Onthoud dit*. Een paar minuten en schermen later vraagt hij *Wat was het?*. Je antwoordt op de tablet zelf. Na
  10 minuten vervalt de vraag; dat telt niet mee. Het aantal stel je in op de tablet (tandwiel → Memorytrimmert) of
  in Tep op zak, met 0 als uit.
- **Het niveau past zich aan**, per spel: twee keer goed op rij is een stap moeilijker, één fout is een stap
  makkelijker. Zo zit je steeds rond 70 % goed, waar je het meeste leert. Op Tep worden het aantal dingen en de
  wachttijd (1 tot 15 minuten) samen langer.
- **Voortgang** per dag, week, maand en jaar: een geheugenscore (100 is waar je begon) met een stippellijn voor de
  trend, en per spel je niveau, je beste en een lijntje. Snel onthouden (telefoon) en Vasthouden (Tep) staan los,
  of samen.
- **Lessen en tips**: zeven korte lessen over hoe je werkgeheugen werkt (groeperen, herhalen in je hoofd, zien in
  plaatjes, verbinden, afleiding de baas, en eerlijk: wat training wel en niet doet) en een tip per spel.
- Alles staat op je telefoon. Met Tep gekoppeld gaan de uitslagen end-to-end versleuteld heen en weer
  ([protocol §6.6](docs/PROTOCOL.md)).

Koppelen: open Memorytrimmert → tandwiel → *Koppel met Tep* → *Toon QR-code*, en scan die op de tablet (tandwiel →
*Koppelen met QR-code*). Ontkoppelen wist de gegevens op de server; je uitslagen blijven op je telefoon.

## Ffeerder

Een app voor je telefoon met **levenslessen** die je liever niet te laat leert (voorheen de web-app *Te Laat
Geleerd*), over geld en later, wonen, gezondheid, vervoer, opvoeding, de tuin, werk, sport,
juridische zaken, persoonlijke dingen en (vanaf 1.1) je ouders en zorg. 305 tips, elk met *waarom*, *hoe* en
*let op*; de lijst groeit. Komt er met een update een nieuw onderwerp bij, dan vraagt Ffeerder één keer of je het wilt.

| | | |
|---|---|---|
| ![Ffeerder: de tip van vandaag](docs/screenshots/ffeerderToday.png) | ![Ffeerder: na Niet interessant](docs/screenshots/ffeerderNotInteresting.png) | ![Ffeerder: je acties](docs/screenshots/ffeerderActions.png) |
| ![Ffeerder: welkom](docs/screenshots/ffeerderWelcome.png) | ![Ffeerder: kies je onderwerpen](docs/screenshots/ffeerderCategories.png) | ![Ffeerder: Vraag Claude](docs/screenshots/ffeerderClaude.png) |

- **Elke dag een tip** uit de onderwerpen die je koos, met een melding op werkdagen (standaard om 8:00, zelf in te
  stellen of uit te zetten). Wil je meer, dan tik je op *Nog een tip*.
- **Bewaren, een actie maken, duim omhoog, delen.** Bewaarde tips en je acties (met een eigen notitie en afvinken)
  hebben elk een eigen tab. Bij *Profiel* zie je je statistieken.
- **Niet interessant** (de duim omlaag): die tip komt nooit meer terug, en Ffeerder leert
  ervan. Elke tip heeft een categorie en onderwerpen (koophuis, kinderen, auto, pensioen, …); wat je bewaart,
  oppakt of nuttig vindt komt vaker, wat je overslaat minder. Bij *Profiel → Wat Ffeerder van je leert* zie je
  waarvan je meer en minder krijgt, en daar kun je ook opnieuw beginnen.
- **Eén rustige stijl**, op de telefoon en op Tep: een donkere kaart met een band in de kleur van de categorie.
  Overal iconen in één kleur, geen emoji.
- **Op Tep** krijgt Ffeerder een eigen scherm (met een eigen schuif voor hoe vaak). De eerste keer op een dag is het
  de tip van de dag van je telefoon, daarna elke keer een andere. Geen herhaling: een tip komt pas terug als alle
  tips uit je onderwerpen een keer geweest zijn, en de tablet onthoudt dat ook na een update of herstart (vanaf
  Tep 1.15.1). Met het hartje bewaar je hem, met *Niet interessant* leert Ffeerder het ook van de tablet.
- **Vraag Claude (optioneel)**: met een eigen API-sleutel van Anthropic (Profiel → Claude) vraag je bij een tip hoe
  die voor jóu werkt. Je typt er zelf iets bij als je wilt; Ffeerder stuurt alleen de tip, je vraag en de
  onderwerpen die je interessant vindt. De sleutel staat versleuteld op je telefoon en gaat nooit naar Tep.
- Alles staat op je telefoon. Met Tep gekoppeld gaat het end-to-end versleuteld heen en weer
  ([protocol §6.7](docs/PROTOCOL.md)).

Koppelen: open Ffeerder → *Profiel* → *Koppel met Tep* → *Toon QR-code*, en scan die op de tablet (tandwiel →
*Koppelen met QR-code*).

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
4. Staat er een nieuwe versie klaar, dan verschijnt rechtsonder een banner. Tik erop en daarna op *Installeren*
   (vanaf Tep 1.15.0; daarvoor een klein update-icoon dat de download in de browser opende).

**Tep op zak** (de telefoon-app) staat vanaf Tep 1.4.0 in dezelfde release: download op je telefoon `tep-op-zak-x.y.z.apk` en
installeer hem op dezelfde manier. Een nieuwe versie haal je daar ook weer op.

**HistoRoads** (de geschiedenis-app voor je telefoon, tot 1.1.0 *Tijdlijn*) staat vanaf Tep 1.9.0 in die release als
`historoads-x.y.z.apk` (en voor Tijdlijn 1.1.0 ook nog als `tijdlijn-x.y.z.apk`, hetzelfde bestand).
Staat er een nieuwere klaar, dan staat bovenin de app een groen knopje met het nieuwe versienummer; tik erop om hem
te downloaden.

**Memorytrimmert** (geheugentraining voor je telefoon) staat vanaf Tep 1.10.0 in die release als
`memorytrimmert-x.y.z.apk`. Is er een nieuwe versie, dan zie je dat in de app bij het tandwiel → *Over*.

**Ffeerder** (levenslessen voor je telefoon) staat vanaf Tep 1.12.0 in die release als `ffeerder-x.y.z.apk`. Een
nieuwe versie zie je in de app onder *Profiel* → *Over*.

**Vaste links** (vanaf Tep 1.14.1): deze geven altijd de nieuwste versie, handig als bladwijzer op de tablet of je
telefoon.

| App | Link |
|---|---|
| Tep (tablet) | <https://github.com/constantdynamics/tep/releases/latest/download/tep.apk> |
| Tep op zak | <https://github.com/constantdynamics/tep/releases/latest/download/tep-op-zak.apk> |
| HistoRoads | <https://github.com/constantdynamics/tep/releases/latest/download/historoads.apk> |
| Memorytrimmert | <https://github.com/constantdynamics/tep/releases/latest/download/memorytrimmert.apk> |
| Ffeerder | <https://github.com/constantdynamics/tep/releases/latest/download/ffeerder.apk> |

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
| Tep op zak | *Koppel met je tablet* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Memorytrimmert | Tandwiel → *Koppel met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Ffeerder | *Profiel* → *Koppel met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |
| Power Booster (vanaf 1.1, alleen via wifi thuis) | Instellingen → *Tablet (Tep)* → *Koppel met Tep* → *Toon QR-code* | Tandwiel → *Koppelen met QR-code* |

Power Booster gebruikt geen server: telefoon en tablet praten rechtstreeks met elkaar, alleen als ze op
hetzelfde wifi-netwerk zitten. De telefoon vindt Tep vanzelf. Lukt dat niet (sommige routers blokkeren dat),
dan staat in Tep bij Power Booster het adres, zoals `192.168.1.23:47474`; typ dat in Power Booster bij
*Tablet (Tep)*.

**Tep opnieuw geïnstalleerd of een nieuwe tablet?** Vanaf 1.5.0 bewaart Tep de koppelingen versleuteld in de plek
van Tep op zak. Koppel dan alleen Tep op zak opnieuw: de tablet vraagt *"3 apps terugkoppelen?"*, en na je
vingerafdruk (of gezicht of schermvergrendeling) in Tep op zak zijn ze allemaal weer gekoppeld. Zie
[docs/TEP-OP-ZAK.md](docs/TEP-OP-ZAK.md).

Wat Tep van elke app krijgt:

- **Orbit**: dezelfde gegevens als een tweede Orbit-toestel. Tep schrijft het afvinken van taken terug, en wat je
  inspreekt als notitie (`source: "tep"`), taak of afspraak (zie `orbit/docs/TEP.md`).
- **HabitRacer** en **Habit Battle**: alles wat nodig is voor streaks en scores. Tep schrijft voor HabitRacer
  (vanaf 2.7) het inchecken terug en Start en Einde van een stopwatch (zie `habitracer/docs/TEP-KOPPELING.md`), en
  antwoorden op Habit Battle-checks (`via: "tep"`), en het schema van een dag als de tablet die als eerste nodig heeft.
  Tep volgt de weekdagen en de frequentie per gewoonte, vraagt per check alleen de gewoontes die dan aan de beurt
  zijn en laat op een pauzedag de checks weg. Staat er een check open, dan synct Tep elke minuut.
- **Daily Happy Drawing**: alleen de titel en de tekening van elk moment. Nooit het gesprek, de samenvatting of
  audio.
- **Memorytrimmert**: alleen de uitslagen van de spellen (welk spel, wanneer, niveau, goed of fout). Tep schrijft
  zijn eigen uitslagen terug, zodat je ze in de app ziet.
- **Ffeerder**: je onderwerpen en wat je met tips deed (bewaard, nuttig, niet interessant, acties en de
  tip van elke dag). De tips zelf zitten in beide apps. Tep schrijft alleen bewaren en *niet interessant* terug
  (`via: "tep"`). Je Claude-sleutel gaat nooit mee.
- **Power Booster**: alleen de dag van vandaag zoals de app hem toont (momenten, voortgang, dagtype), elke
  minuut zolang de app open is en anders elk kwartier en vlak voor elk moment. Zolang er een moment "nu" is, vraagt
  de telefoon (vanaf Power Booster 1.4.0) elke 10 seconden met het scherm aan en elke minuut met het scherm uit of
  er iets is aangetikt. Tep stuurt alleen *Gedaan*, *Later*, *Andere optie*, *ongedaan maken* en de wektijd terug.
  De filmpjes van de oefeningen haalt Tep zelf op bij de GitHub-release van Power Booster (alleen dat adres,
  alleen op wifi); daarbij gaat niets van jou mee.

## Voor ontwikkelaars

- Kotlin + Jetpack Compose, minSdk 26, targetSdk 35. Er is geen Hilt; `TepStore` is de enige plek die gegevens
  bezit.
- Modules: `core` (wat de tablet en Tep op zak delen: sync, de Tep-ruimte, omcirkelen en de feedback-inbox,
  kleuren, lettertypes en instellingen), `app` (de tablet), `zak` (Tep op zak), `geschiedenis` (de tijdlijn met
  zijn gebeurtenissen als JSON, voor het Tep-scherm en de telefoon-app), `tijdlijn` (de telefoon-app), `geheugen`
  en `trimmert` (Memorytrimmert) en `lessen` en `ffeerder` (Ffeerder: de tips, het leren, de schermen voor Tep en de
  telefoon, en de telefoon-app zelf). De tips maak je met `node tools/ffeerder-data.mjs <map met de Ffeerder-repo>`;
  plaatjes: `./gradlew :lessen:testDebugUnitTest -Pshots` (in `lessen/build/shots`).
- `geschiedenis`: `logic/` is pure Kotlin (filters, schaal, banen, de stukjes voor Tep), `ui/` tekent de tijdlijn
  op een canvas zoals de web-app, met `phone/` en `tablet/` als de twee indelingen. Plaatjes om naar te kijken:
  `./gradlew :geschiedenis:testDebugUnitTest -Pshots` (in `geschiedenis/build/shots`).
- `sync/`: de codec, PostgREST-RPC, de last-writer-wins-sync per app, en het koppelen. Voor Orbit is dat CPace
  als responder B, gecontroleerd tegen Orbit's eigen known-answer-waarden.
- `domain/`: pure Kotlin met de regels van elke app (Orbit-agenda en -herhalingen, HabitRacer-race en -streaks,
  Habit Battle-schema, -scores en -iconen).
- `racer/`: het circuit van HabitRacer 2.5 (geometrie, plaatsing, tekenen), overgenomen uit de app, plus
  `RacerCircuit` dat de dag- en weekrace uit de gesynchroniseerde gegevens opbouwt (met de inhaalmomenten van 2.8
  en de score per sector van 2.10),
  `RacerChains` voor de reeksen en kettingen, en `Nudges` met de plekkleur, de gewone tijd en de barst uit 2.8.
- `rotation/`: de gewogen rotatie met geschiedenis.
- Protocol voor HabitRacer, Habit Battle en Daily Happy Drawing: [`docs/PROTOCOL.md`](docs/PROTOCOL.md), met de
  JS-referentieclient in `clients/js/` en de servermigratie in `supabase/migrations/`.
- `sync/lan/`: de rechtstreekse koppeling met Power Booster in het thuisnetwerk (een kleine HTTP-server plus
  mDNS) in `app`, zie §9 van het protocol.

```bash
./gradlew :core:testDebugUnitTest :app:testDebugUnitTest :zak:testDebugUnitTest :geschiedenis:testDebugUnitTest :tijdlijn:testDebugUnitTest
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

Android installeert een update alleen over de vorige heen als beide met dezelfde sleutel zijn ondertekend. Tep en
Tep op zak gebruiken dezelfde sleutel.

- Elke push wordt in GitHub Actions getest en gebouwd, met een tijdelijke sleutel (om te testen). Komt er op de
  hoofdbranch een nieuwe `tepVersionName` (in `app/build.gradle.kts`), dan bouwt een aparte stap beide APK's
  opnieuw **met de eigen sleutel**, controleert dat ze echt met die sleutel zijn ondertekend, en zet ze in een
  release. Zonder sleutel komt er geen release: zet dan de secrets hieronder en start de workflow opnieuw: Actions
  → Android → *Run workflow*.
- Een pull request van omcirkelen merget de robot `.github/workflows/omcirkel.yml`. Een merge met het token van
  GitHub Actions start zelf geen workflow, dus de robot start daarna de release met *Run workflow* op de hoofdbranch
  (zie [Omcirkelen](#omcirkelen-van-cirkel-tot-nieuwe-versie)).
- De sleutel staat alleen in de beschermde omgeving `release`, en die mag alleen de hoofdbranch gebruiken. Een
  andere branch, een pull request of een aangepaste workflow op een andere branch kan er dus niet bij.
- De sleutel maak je één keer op je eigen computer, met `keytool` (zit bij Java en bij Android Studio):

  ```
  keytool -genkeypair -keystore tep-release.jks -storetype PKCS12 -alias tep -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Tep"
  ```

  Het vraagt twee keer een wachtwoord. Bewaar `tep-release.jks` en dat wachtwoord goed (bijvoorbeeld in je
  wachtwoordkluis): zonder kan er nooit meer een update over Tep heen.
- Zet daarna eenmalig de omgeving en twee secrets klaar:
  1. Settings → Environments → **release** (bestaat hij nog niet, dan *New environment* met die naam).
  2. Bij *Deployment branches and tags*: kies *Selected branches and tags* → *Add deployment branch or tag rule*
     → de naam van de hoofdbranch (`claude/vibrant-allen-1k3noa`).
  3. Bij *Environment secrets* → *Add environment secret*:
     - `TEP_KEYSTORE_B64`: de keystore in base64. Op een Mac kopieert `base64 -i tep-release.jks | pbcopy` hem
       naar het klembord; op Windows (PowerShell)
       `[Convert]::ToBase64String([IO.File]::ReadAllBytes("tep-release.jks")) | Set-Clipboard`;
     - `TEP_KEYSTORE_PASSWORD`: het wachtwoord;
     - optioneel `TEP_KEY_ALIAS` (standaard `tep`) en `TEP_KEY_PASSWORD` (standaard hetzelfde wachtwoord).
  4. Staan dezelfde secrets nog als *repository secret* (Settings → Secrets and variables → Actions)? Verwijder
     ze daar, anders kan elke branch er nog bij.
- Tep 1.3.0 en ouder zijn met een tijdelijke sleutel ondertekend. Van daar naar 1.4.0 verwijder je Tep eerst en
  koppel je daarna opnieuw; dat is eenmalig.
