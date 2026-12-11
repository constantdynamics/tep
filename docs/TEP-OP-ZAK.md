# Tep op zak

**Tep op zak** is de telefoon-app van Tep. Je regelt er Tep op je tablet mee zonder dat je bij de tablet hoeft
te zijn: teksten en foto's toevoegen, instellingen aanpassen, apps koppelen, en dingen op het tablet-scherm
omcirkelen en naar Claude sturen. Android 8 of nieuwer, staand.

## Wat het doet

- **Omcirkel**: de tablet maakt een schermafbeelding van wat hij nu laat zien. Daarop omcirkel je met je vinger
  wat je bedoelt, in rood, geel, groen of blauw, met per cirkel een getypte of ingesproken notitie. Met
  **Stuur naar Claude** gaat het naar je Claude-taak (zie *Claude koppelen*), die het doorvoert tot een nieuwe
  versie op de tablet. Antwoordt de tablet niet binnen een
  minuut, dan zegt Tep op zak dat ("Staat hij aan en heeft hij internet?").
- **Words of Wisdom**: korte teksten (tot 500 tekens) die de tablet om de beurt groot laat zien. Je kunt ze
  typen, een lijst plakken (elke regel wordt een tekst; je vinkt uit wat niet mee moet) of **uit een foto**
  halen: maak of kies een foto van een bladzijde of kaart, Tep op zak leest de tekst op de telefoon zelf, en een
  lege regel begint een nieuwe tekst. Die foto gaat nergens heen.
- **Foto's** voor de fotolijst op de tablet: kies er een paar tegelijk. Tep op zak draait ze rechtop en maakt ze
  kleiner (langste zijde hoogstens 1600 pixels). Er passen er 60 op de tablet.
- **Toon nu**: tik op een scherm en de tablet laat het binnen een paar seconden zien. Daarna gaat hij gewoon
  verder met de rij.
- **Instellingen** van de tablet: tijd per scherm, overvloeien, hoe vaak elk scherm langskomt (ook Words of
  Wisdom en de fotolijst), schermtijden, pauze en vakantie, helderheid en accu. Wat je verandert, neemt de
  tablet binnen een paar seconden over. De pincode van de tablet staat hier niet bij; die blijft op de tablet.
- **Koppelingen**: per app zie je of hij gekoppeld is en wanneer hij voor het laatst is bijgewerkt. Koppelen
  kan vanaf de telefoon: scan de koppel-QR-code van de app (of plak de link, of typ de Orbit-code van 8 tekens);
  Tep op zak geeft hem versleuteld door aan de tablet. Ontkoppelen kan ook.
- **Bovenaan** zie je hoe het met de tablet gaat: of het scherm aan is, wat hij laat zien, de accu, en wanneer
  hij voor het laatst iets liet horen.

## Installeren

1. Open op je telefoon de nieuwste release van Tep: <https://github.com/constantdynamics/tep/releases/latest>.
2. Download `tep-op-zak-x.y.z.apk` (niet `tep-x.y.z.apk`, dat is de tablet) en open hem. Android vraagt één keer
   of je browser apps mag installeren; zeg ja.
3. Een nieuwe versie installeer je op dezelfde manier; je koppeling en je instellingen blijven bewaard.

## Koppelen met je tablet

Tep op zak heeft zijn eigen versleutelde plek in de cloud, net als de andere apps. Die maak je op de telefoon:

1. Open Tep op zak en tik op **Koppel met je tablet**. De telefoon maakt de versleutelde plek.
2. Tik op **Toon de QR-code**. De code staat twee minuten in beeld, en verdwijnt ook als je de app verlaat. Er
   kan geen schermafbeelding van gemaakt worden.
3. Tik op de tablet op het tandwiel → **Koppelen met QR-code** en houd de camera van de tablet boven de code.

In de QR-code zit de sleutel van je gegevens. **Laat alleen je eigen tablet deze code scannen.** Later vind je
hem terug onder **Je tablet** onderaan het beginscherm.

**Nieuwe telefoon?** Kies op de nieuwe telefoon **Ik heb al een koppeling** en scan daar de QR-code van de oude
telefoon (Je tablet → Toon de QR-code), of plak de koppellink.

**Ontkoppelen** (Je tablet → Ontkoppel) kan op twee manieren:

- **Alleen op deze telefoon**: de telefoon vergeet de koppeling; de tablet houdt je teksten en foto's.
- **Ook de cloudkopie wissen**: de plek in de cloud verdwijnt. De tablet laat zien wat hij al had (je Words of
  Wisdom en foto's) en meldt dat de koppeling niet meer werkt. Ontkoppel hem daar ook (tandwiel → Apps → Ontkoppelen) om
  ze ook van de tablet te wissen.

## Nieuwe tablet of Tep opnieuw geïnstalleerd: alles in één keer terugkoppelen

Vanaf Tep 1.5.0 bewaart de tablet de koppeling van elke app die je koppelt (Orbit, HabitRacer, Habit Battle,
Daily Happy Drawing) versleuteld in de plek van Tep op zak. Moet je Tep ooit opnieuw installeren, of krijg je een
nieuwe tablet, dan hoef je niet elke app los te koppelen:

1. Koppel de tablet met Tep op zak (Je tablet → Toon de QR-code, en scan die op de tablet).
2. De tablet vraagt meteen: **"3 apps terugkoppelen?"**. Vink aan welke terug moeten en tik op **Terugkoppelen**.
   De tablet zegt dan: *Open Tep op zak om te bevestigen*.
3. In Tep op zak staat de vraag bovenaan het beginscherm. Tik op **Bevestig** en bevestig met je vingerafdruk,
   gezicht of schermvergrendeling. Binnen een paar seconden zijn de apps weer gekoppeld; Tep op zak laat zien hoe
   het ging. Een vraag zonder antwoord vervalt na 10 minuten.

Het kan ook andersom: **Koppelingen → Koppel alles opnieuw** op de telefoon, apps aanvinken, bevestigen met je
vingerafdruk. Weggeklikt op de tablet? Tandwiel → Apps → **Terugkoppelen** opent de vraag opnieuw.

Je instellingen, Words of Wisdom, foto's en de Claude-koppeling komen al vanzelf terug zodra de tablet met Tep op zak
gekoppeld is. Ontkoppel je op de tablet een app, dan vergeet de bewaarde koppeling hem ook.

## Foto's alleen via wifi

Foto's gaan alleen naar de tablet als de telefoon op wifi zit (of een ander netwerk zonder datalimiet). Zit je
op mobiele data, dan blijven ze op de telefoon staan met **wacht op wifi** erbij; zodra er wifi is, gaan ze
vanzelf, ook als de app dicht is. Een foto **wissen** gaat wel meteen, want dat kost bijna niets. Teksten,
instellingen en de rest gaan altijd meteen.

## Wanneer het bijwerkt

- Een wijziging op de telefoon gaat na anderhalve seconde naar de cloud.
- Als je de app opent, haalt hij op wat er nieuw is. Terwijl hij open is, hoort hij binnen een paar seconden als
  de tablet iets nieuws heeft (een schermafbeelding, zijn status). Lukt dat seintje niet, dan kijkt hij elke
  30 seconden.
- Op de achtergrond kijkt de telefoon ongeveer elk half uur, zolang hij gekoppeld is.

## Claude koppelen

Voor **Omcirkel** heeft Tep op zak een Claude-taak nodig die hij kan wekken:

1. Vraag Claude in je chat om een geplande taak met een **API-trigger** die Tep-feedback verwerkt. Claude geeft
   je daarna een URL (of alleen de code die met `trig_` begint) en een token. (De taak *Omcirkelen* bestaat al: die
   voert je cirkels zelf door tot een nieuwe versie, zie de README, *Omcirkelen: van cirkel tot nieuwe versie*.)
2. Open in Tep op zak **Claude**, plak de URL en de token, en tik op **Bewaar**. De tablet krijgt ze ook, zodat
   omcirkelen op de tablet dezelfde taak gebruikt.
3. Tik op **Test**: Claude krijgt dan het bericht "Test vanuit Tep op zak: de koppeling werkt." en antwoordt alleen
   kort dat de koppeling werkt; er wordt niets veranderd en er komt geen nieuwe versie.

Lukt het wekken van Claude niet (bijvoorbeeld omdat Claude even druk is), dan staat het plaatje al klaar. Tik
dan later op **Opnieuw**; het plaatje wordt niet nog een keer verstuurd.

## Privacy

- Alles in de plek van Tep op zak is **end-to-end versleuteld**: je teksten, foto's, de instellingen, de
  schermafbeeldingen van de tablet, de koppelcodes en bewaarde koppelingen van je apps en de Claude-token. De server ziet alleen
  versleutelde blokjes. De sleutel staat alleen op je telefoon en je tablet, en gaat via de QR-code van de een
  naar de ander.
- Tekst uit een foto lezen gebeurt **op de telefoon**. De foto gaat nergens heen.
- Wat je **omcirkelt en naar Claude stuurt** is de uitzondering: het plaatje met je cirkels en je notities is
  **niet** versleuteld, want Claude moet het kunnen lezen. Het staat in een aparte inbox, los van je andere
  gegevens; niemand kan die inbox doorzoeken, een item is alleen op te halen met de code uit het bericht aan
  Claude, en alles wordt **na 7 dagen gewist**. Je teksten, foto's en sleutels gaan niet mee.
- Tep op zak maakt geen back-up van zichzelf in je Google-account, zodat de sleutel niet in een back-up belandt.
- Omdat de tablet de koppelingen van je apps in deze plek bewaart, kan wie Tep op zak (of de QR-code ervan) heeft,
  ook bij die apps. Terugkoppelen vraagt daarom altijd om je vingerafdruk, gezicht of schermvergrendeling. Houd je
  telefoon dus op slot, en laat de QR-code van Tep op zak alleen je eigen tablet scannen.

Voor ontwikkelaars: de gegevens en commando's staan in [PROTOCOL.md](PROTOCOL.md) §6.5 (`tep`) en §8
(feedback aan Claude); de code in de module `zak/`.
