# Tep-koppelprotocol (appsync v1)

Hoe HabitRacer, HabitBattle, Daily Happy Drawing (en later andere apps) hun gegevens versleuteld delen
met het Tep-dashboard. Orbit gebruikt zijn eigen, gelijkwaardige protocol (Orbit `PROTOCOL v2`, schema
`orbit2`, koppelen met een code via CPace); Tep spreekt beide. Power Booster gaat niet via de server maar
rechtstreeks over je wifi thuis (§9).

Referentie-implementaties:

- JavaScript: [`clients/js/appsync.js`](../clients/js/appsync.js) (geen afhankelijkheden; kopieer het bestand zo).
  Tests: `node --test clients/js/appsync.test.mjs`.
- Kotlin: `app/src/main/java/nl/constantdynamics/tep/sync/appsync/` in deze repo (zelfde testwaarden).

Server: [`supabase/migrations/20261208000000_appsync_e2e.sql`](../supabase/migrations/20261208000000_appsync_e2e.sql),
staat in het Supabase-project van Orbit (`wmdopfocqufsquzvemka`), privé-schema `appsync`.

## 1. Uitgangspunten

- **Eind-tot-eind versleuteld.** De server ziet alleen `sha256(auth)`, onleesbare documentsleutels, het
  tijdstip `updated_at` (in klare tekst, voor "laatste schrijver wint") en AES-GCM-versleutelde blobs.
- **Geen accounts.** Een app-installatie maakt een *ruimte* (space) aan. Wie de ruimte-id en de
  hoofdsleutel `M` kent, hoort erbij. `M` gaat nooit naar de server.
- **Eén ruimte per app**, met de app-naam erbij (`habitracer`, `habitbattle`, `dailyhappydrawing`).
- **Laatste schrijver wint per document**, op `updatedAt`. Verwijderen = een grafsteen (`deletedAt` gezet),
  nooit echt weghalen.

## 2. Sleutels

```
M      = 32 willekeurige bytes, als base64url zonder opvulling (43 tekens)
bits(l)= HKDF-SHA-256(IKM = M, salt = utf8("appsync/v1"), info = utf8(l), 32 bytes)
auth   = base64url(bits("auth"))          → het enige dat de server krijgt (hij bewaart sha256(auth))
enc    = AES-256-GCM-sleutel uit bits("data")
name   = HMAC-SHA-256-sleutel uit bits("name")
```

## 3. Documenten

Elk gesynchroniseerd record is een JSON-object met minstens:

| veld | type | betekenis |
|---|---|---|
| `id` | string, 1–200 tekens | uniek binnen de collectie |
| `updatedAt` | canoniek ISO-tijdstip `YYYY-MM-DDTHH:MM:SS.mmmZ` (`toISOString()`) | laatste wijziging; elke wijziging zet een strikt later tijdstip (`stamp(vorige)`) |
| `deletedAt` | idem of `null` | grafsteen |

Op de lijn:

```
k     = eerste 32 tekens van base64url(HMAC-SHA-256(name, utf8(coll + "\u0000" + id)))
P     = utf8(JSON.stringify({ c: coll, d: doc }))
AAD   = utf8("appsync/v1|1|" + k + "|" + updated_at)
blob  = "1." + base64url(iv(12 willekeurige bytes) || AES-GCM(enc, iv, P, AAD))     (≤ 262 144 tekens)
wire  = { k, updated_at: doc.updatedAt, blob }
```

`coll` voldoet aan `^[a-z][A-Za-z0-9]{0,39}$`. Bij openen: AAD opnieuw opbouwen, ontsleutelen, en eisen
dat `d.id` een niet-lege string is en `d.updatedAt === updated_at`. Een blob met een hoger versienummer
dan `1.` wordt overgeslagen (nieuwer formaat).

## 4. Server-aanroepen en synchroniseren

PostgREST-RPC op `https://wmdopfocqufsquzvemka.supabase.co/rest/v1/rpc/<naam>` met de publieke anon-key
(zie `appsync.js`) in `apikey` en `Authorization: Bearer`.

| functie | invoer | uitvoer |
|---|---|---|
| `appsync_create_space` | `p_auth, p_app` | `{space}` |
| `appsync_check` | `p_space, p_auth` | `{docs, bytes, rev, app}` |
| `appsync_push` | `p_space, p_auth, p_docs: [wire]` (≤ 500 stuks, ≤ 2 MiB) | `{results: ["ok"|"stale"|"invalid"|"clock"|"quota"], rev}` |
| `appsync_pull` | `p_space, p_auth, p_since, p_limit` | `{docs: [wire + rev], rev, more}` (≤ 2 MiB per pagina) |
| `appsync_delete_space` | `p_space, p_auth` | `{ok}` |

Foutcodes (veld `code` in het foutantwoord): `28000` verkeerde ruimte/sleutel ("koppeling werkt niet
meer"), `OR429` te druk, `OR413` te groot, `22023` ongeldige invoer.

Synchroniseren (zoals Orbit): eerst de uitgaande wachtrij duwen, dan trekken vanaf `cursor − 100`
(overlap, zodat een laat vastgelegde schrijfactie nooit gemist wordt), eens per dag volledig vanaf 0.
Een binnenkomend document wint alleen als het nieuwer is dan wat het toestel kent, en nooit van een
lokale wijziging die nog in de wachtrij staat. `stale` betekent: de server heeft iets nieuwers, dat komt
bij de volgende pull binnen. `clock`: de klok van het toestel loopt meer dan 5 minuten voor.

### 4.4 Live seintje

Na elke push die een ruimte verandert, stuurt de server via Supabase Realtime een klein bericht
`{"rev": <nieuwe rev>}` (event `changed`) op een openbaar kanaal. De naam van dat kanaal kan alleen een
gekoppeld toestel uitrekenen:

```
topic = "as-" + eerste 32 hex-tekens van sha256( sha256(utf8(auth)) || utf8("tep-live") )
```

De server rekent hetzelfde uit met de opgeslagen `secret_hash = sha256(auth)` (migratie
`supabase/migrations/20261208120000_appsync_live.sql`). Er gaat geen inhoud mee, alleen het nieuwe
revisienummer; de gegevens blijven end-to-end versleuteld.

Luisteren: websocket `wss://wmdopfocqufsquzvemka.supabase.co/realtime/v1/websocket?apikey=<anon>&vsn=1.0.0`,
per ruimte `phx_join` op `realtime:<topic>` met
`{"config":{"broadcast":{"ack":false,"self":false},"presence":{"key":""},"private":false},"access_token":<anon>}`,
en elke 25 seconden een `heartbeat` op topic `phoenix`. Komt er een `broadcast` met event `changed` en een `rev`
groter dan je cursor, trek dan meteen (een paar honderd milliseconden samenvoegen). Het seintje is een
gemak: wie het mist, krijgt de wijziging bij de volgende gewone pull. Valt de verbinding weg, trek dan
vaker tot hij terug is (Tep: elke 30 seconden).

## 5. Koppelen met een QR-code

1. De app maakt (eenmalig) een ruimte: nieuwe `M`, `auth` afleiden, `appsync_create_space(auth, app)`.
   Alle bestaande gegevens gaan meteen de wachtrij in.
2. In de instellingen van de app staat **"Koppel met Tep"**. Pas na een tik verschijnt de QR-code met:

   ```
   tep://koppel?v=1&app=<app>&s=<space-uuid>&m=<M>
   ```

   Omdat de hoofdsleutel in de code staat: alleen tonen na een bewuste tik, na 2 minuten of bij het
   verlaten van het scherm weer verbergen, en erbij zeggen "Laat alleen je eigen tablet deze code scannen".
3. Tep scant, leidt `auth` af, roept `appsync_check` aan en controleert dat `app` klopt.
4. Een tweede toestel van dezelfde app kan dezelfde link gebruiken (`join`): lokale en cloudgegevens
   worden samengevoegd.
5. **Ontkoppelen** in de app: stoppen op dit toestel, of ook de cloudkopie wissen
   (`appsync_delete_space`; Tep meldt dan "Deze koppeling werkt niet meer").

## 6. Gegevens per app

Alle tijden in epoch-milliseconden tenzij anders vermeld; datums als lokale `YYYY-MM-DD`.

### 6.1 `habitracer` (volledige sync; vanaf 2.7 schrijft Tep het inchecken)

**Vanaf HabitRacer 2.7 gaat het twee kanten op.** Tep vinkt af (ja/nee en met een waarde), maakt afvinken ongedaan,
en start en beëindigt een stopwatch-poging. De precieze documenten staan in `docs/TEP-KOPPELING.md` van HabitRacer;
in het kort:

- Een afvinkmoment heeft een vaste id: `UUID.nameUUIDFromBytes(utf8(habitId + "|" + date))` (versie 3), zodat Tep en
  de telefoon hetzelfde document schrijven. Testwaarde: `1d0640a5-e093-3a97-a9f4-f7c516f9b351` en `2026-11-28` geven
  `37b920bc-29fb-3881-9941-05a013515c58`.
- `completed` volgt de regel van de app: bij `direction` `"MINIMIZE"` telt elke waarde ≥ 0, anders elke waarde > 0.
  Ongedaan maken is een grafsteen van hetzelfde document.
- Start en Einde: het hele `habits`-document met alleen `runningSince` (start) of `lastEndedAt` en `runningSince: null`
  (einde) veranderd; met `stopwatch.autoRestart` begint de volgende poging op hetzelfde moment. `endedAttempts`
  (vanaf 2.10) laat Tep staan zoals het was; de telefoon vult het aan.
- Al het andere aan een gewoonte blijft van de telefoon: die zet zijn eigen versie terug.

Tot en met 2.6 ging het één kant op: de telefoon stuurt, Tep leest. Er is geen `join` en de app haalt niets
op. Ontkoppelen wist alleen de sleutel op de telefoon; de cloudkopie blijft en Tep toont de laatste stand. De ids
zijn naam-gebaseerde UUID's per koppeling, dus opnieuw koppelen geeft een nieuwe ruimte met nieuwe ids. Een
verwijderd document is een grafsteen `{id, updatedAt, deletedAt}`. In de app: Instellingen → blok "Tep" →
*Koppel met Tep*. De uitwerking staat in `docs/specs/2.6.md` van HabitRacer.

| coll | id | velden (naast id/updatedAt/deletedAt) |
|---|---|---|
| `habits` | uuid | `name, icon, type: "BOOLEAN"\|"QUANTIFIABLE", metricType: "COUNT"\|"DURATION"\|"DISTANCE"\|"WEIGHT"\|"PERCENTAGE"\|null, direction: "MAXIMIZE"\|"MINIMIZE"\|null, targetValue: number\|null, unit: string\|null, createdAt, isArchived, frequency: "DAILY"\|"WEEKLY"\|"SPECIFIC_DAYS"`; optioneel (2.5/2.6): `sortOrder: number`, `days: [1..7]` (ISO-weekdagen bij `SPECIFIC_DAYS`; de andere dagen zijn rustdagen), `timesPerWeek: 1..7` (bij `WEEKLY`), `color` (naam uit `HabitColor`, zoals `"PINK"`), `colorArgb: number` (0xAARRGGBB). `icon` is een naam uit `HabitIcons` (zoals `"run"`). `type` kan ook `"STOPWATCH"` zijn, met `stopwatch: { mode: "COUNT_UP"\|"COUNT_DOWN", targetMinutes: number\|null, quietHours: { start: "HH:MM", end: "HH:MM" }\|null }` (de uren die niet meetellen), `runningSince: number\|null` (start van de poging die nu loopt), vanaf 2.7 `lastEndedAt: number\|null` en vanaf 2.10 `endedAttempts: [{ startedAt: number, endedAt: number }]` (elke beëindigde poging, de vroegste eerst) |
| `entries` | uuid | `habitId (uuid van de gewoonte), date: "YYYY-MM-DD", completed, quantityValue: number\|null, notes: string\|null, timestamp` (stopwatch-gewoontes hebben geen entries) |
| `meta` | `"app"` | `app: "habitracer", format: 3, circuitScore: "PLACE"\|"MEASURE"` (vanaf 2.6, altijd aanwezig, zodat de server een lege ruimte niet na een dag opruimt; `format` is de versie van deze indeling: 1 in 2.6, 2 vanaf 2.7, 3 vanaf 2.10). Tep leest alleen `circuitScore` (2.10, de instelling *Score per sector*; ontbreekt hij, dan `"MEASURE"`) |

Streaks en race-positie rekent elk toestel zelf uit de entries (zelfde regels als `HabitRepository`).
Het circuit van HabitRacer 2.5 gebruikt `timestamp` (epoch-ms van de laatste wijziging van het afvinken) voor het
moment van de dag; een entry zonder `timestamp` op de eigen datum telt als 23:59.

Wat Tep daarmee doet in het circuit:

- **"x keer per week"** staat op de ronde van een dag als hij die dag gedaan is of nog nodig is: minder keer gedaan
  eerder in die ISO-week dan `timesPerWeek` (zoals `ScheduleLogic.isScheduledOn`).
- **Score per sector** (vanaf Tep 1.17.0, de regels van HabitRacer 2.9 en 2.10): de voortgang van een auto is de som
  van wat elke gewoonte van de ronde van zijn sector vulde. Een ja/nee-afvinkmoment en een waarde zonder getal zijn
  een hele sector. Een waarde, en de langste poging van een stopwatch-dag tot het moment van kijken, vullen hem naar
  `circuitScore`:
  - `"PLACE"`: de plek tussen de waarden van de dagen vóór vandaag, of tussen de pogingen die vóór vandaag eindigden
    (hun getelde tijd, zonder `quietHours`). Wat gescoord wordt, is nooit zijn eigen tegenstander. Plek = 1 + wie
    echt beter is (hoger, lager bij `"MINIMIZE"`, langer); score = (totaal − plek) / (totaal − 1): P1 een hele
    sector, de laatste plek niets, zonder tegenstanders een hele sector.
  - `"MEASURE"`: waarde / gemiddelde van de dagen vóór vandaag (gemiddelde / waarde bij `"MINIMIZE"`), poging /
    langste poging die vóór vandaag eindigde; hooguit 1,5 sector, zonder maatstaf een hele sector.

  Jij en de spookauto's worden met hetzelfde veld van vandaag gemeten. Het klassement vergelijkt op één decimaal
  sector, zoals Tep al deed ("0,6 van 1").
- **Stopwatch**: vanaf HabitRacer 2.10 stuurt de telefoon elke beëindigde poging mee (`endedAttempts`), dus rijden
  stopwatch-gewoontes mee in het circuit: een dag waarop een poging liep is gereden, vanaf de start van de poging die
  dag (00:00 als hij al liep). Een inhaalmoment wordt dan ook elke 5 minuten bekeken, omdat een lopende poging
  plekken wint. De sectorkleur: paars als de huidige poging langer is dan elke eerdere, groen als langer dan hun
  gemiddelde, anders geel. Zonder `endedAttempts` (een telefoon van vóór 2.10) blijven stopwatch-gewoontes buiten
  het circuit, voor jou en de spookauto's. Zijn er dan alleen stopwatch-gewoontes, dan slaat Tep het circuit over.
- **Lopende pogingen** krijgen een eigen scherm, "HabitRacer · stopwatch": per gewoonte met `runningSince` de
  getelde tijd sinds de start (zonder de `quietHours` van een optellende stopwatch; een "d" is dan het deel van de
  dag dat telt) en een ring die volloopt naar `targetMinutes` (aftellen) of naar de volgende mijlpaal (1 dag,
  3 dagen, 1 week, 2 weken, 1 maand, 3 maanden, 6 maanden, 1 jaar), met de regels van de app.

### 6.2 `habitbattle` (volledige sync; Tep beantwoordt checks)

Habit Battle spreekt dit vanaf v4.4.0. De koppeling staat in de app standaard uit en gaat aan via
*Instellingen → Tep-dashboard → Koppelen met Tep → Toon QR-code*; de app synct alleen via wifi.
De volledige beschrijving aan de kant van de app staat in `docs/TEP-KOPPELING.md` van
`constantdynamics/habitbattle`.

| coll | id | richting | velden |
|---|---|---|---|
| `settings` | `"settings"` | beide | `checksPerDay, windowStart: "HH:MM", windowEnd: "HH:MM", graceMinutes` (alleen het ritme; meldingen/trillen/geluid blijven per toestel) |
| `habits` | habit-id | beide | `name, question, createdAt, archived`; optioneel `icon` (naam uit Material Symbols, zoals `water_drop`), `color` (`purple`, `cyan`, `mint`, `lime`, `gold`, `amber`, `pink`, `blue`), `days` en `frequency` (zie hieronder). Zonder `icon` kiest Tep er een bij de naam; zonder `color` is hij paars (de standaard van v4) |
| `days` | `"YYYY-MM-DD"` | beide | `schedule: [minuut-van-de-dag, ...]` (de geheime checkmomenten van die dag); optioneel `asks: {"<minuut>": [habit-id, ...]}` |
| `checks` | `"YYYY-MM-DD@<minuut>"` | beide | `date, time (minuut), answers: {habitId: "yes"\|"no"\|"skip"}, answeredAt, via: "app"\|"tep"` |
| `extras` | willekeurig | beide | `date, time, answers, answeredAt` (zelf gestarte extra check) |
| `pauses` | uuid | beide | `startDate: "YYYY-MM-DD", endDate: "YYYY-MM-DD"\|null` |
| `legacy` | `"legacy"` | app → Tep | `legacy: {...}` (gemigreerde v2-geschiedenis, ongewijzigd) |
| `records` | sleutel | app → Tep | `title, text, value, brokenOn, habitId` |
| `moments` | `ingehaald`, `besteweek` of `record` | app → Tep | `title, date` |

Optionele velden (v4.4):

- **`habits.days`**: de weekdagen waarop de gewoonte meedoet, `[1..7]` met 1 = maandag (ISO). Ontbreekt het
  veld, dan verandert er niets; een nieuwe gewoonte doet alle dagen mee. Op een dag die er niet in staat, doet
  de gewoonte niet mee: geen vraag, geen score.
- **`habits.frequency`**: `100`, `75`, `50` of `25` (procent van de checks van een dag waarin de gewoonte
  gevraagd wordt). Ontbreekt het of is het iets anders, dan geldt `100`.
- **`days.asks`**: per checkmoment de gewoontes die dan gevraagd worden, in de volgorde van de gewoontes.
  Ontbreekt `asks` (of een minuut erin), dan worden alle gewoontes van die dag gevraagd. Wie het schema maakt,
  kiest `asks` zoals `DayPlanner`: eerst de tijden met `generateTimes`, dan per gewoonte
  `checksForFrequency(n, frequency)` willekeurige tijden (`n` als `frequency ≥ 100`, anders
  `max(1, round(n × frequency / 100))`, hooguit `n`; halven naar boven), en tijden zonder gewoonte vallen weg.
- **`pauses`**: een pauze geldt van `startDate` tot en met `endDate`; `endDate: null` is "tot je hervat".
  Op een pauzedag zijn er geen checks en blijft de streak staan. Een grafsteen betekent: de pauze is weg.
- **`records`** (sleutels `best_day`, `best_week`, `streak_overall`, `checks_in_row` en
  `streak_habit:<habit-id>`) en **`moments`** (`ingehaald`, `besteweek`, `record`) zijn alleen ter
  informatie; de app is de bron en negeert wat Tep erin zou schrijven. Tep toont ze (nog) niet.

Regels:

- Een gepland moment is **gedaan** als er een levend `checks`-document voor `datum@minuut` is, **gemist** als
  dat er niet is en `nu > minuut + graceMinutes` (of de dag voorbij is), anders **open**. Een grafsteen op een
  check zet het moment dus terug op open of gemist.
- Dagscores en streaks tellen *alle* `checks` en `extras` van een datum, ook als een check bij een
  schema hoort dat later door een ander toestel is vervangen; antwoorden van een verwijderde gewoonte
  tellen niet meer mee.
- Per ronde eerst trekken, dan duwen.
- **`days`**: de app duwt zijn eigen plan. Staat er al een plan van Tep op de server en heeft de app voor die
  dag nog niets gestuurd, dan neemt de app dat over; een nieuwer plan van Tep neemt hij ook over.
  Beantwoorde checks blijven altijd staan. Er komt alleen een `days`-document voor een datum met checks: wie
  een dag als eerste nodig heeft (app of Tep) en na een pull nog geen document vindt, plant de dag zoals
  hierboven (halverwege de dag alleen het resterende deel, naar rato) en duwt het, behalve op een pauzedag of
  als er die dag geen gewoontes meedoen.
- `days` en `settings` krijgen nooit een grafsteen; een binnenkomende grafsteen wordt genegeerd.
- `checks`: alleen afgeronde checks gaan over de lijn, met `via: "app"` of `via: "tep"`. Een check
  `via: "tep"` rondt in de app de check af en haalt de melding op de telefoon stil weg. Tep beantwoordt
  alleen de gewoontes uit `asks`.
- `habits`: een grafsteen betekent definitief verwijderen, met de hele geschiedenis.
- `settings` van Tep neemt de app over zonder vandaag opnieuw te plannen.
- `legacy`, `records` en `moments` gaan alleen van de app naar Tep. Onbekende velden van Tep negeert de app.
- **Wanneer**: de app synct bij elke wijziging (1,5 s uitgesteld), elke 15 minuten, en elke minuut zolang
  er een check open staat. Tep synct op zijn eigen ritme en daarbij elke minuut zolang er een check open staat.

### 6.3 `dailyhappydrawing` (alleen van de app naar Tep; nooit tekst of audio)

| coll | id | velden |
|---|---|---|
| `moments` | entry-id | `title (de titel van het moment; leeg als er geen is — nooit de samenvatting of het transcript), createdAt, date, favorite, hasImage` |
| `images` | entry-id | `mime: "image/webp"\|"image/jpeg", w, h, pixelated, data (standaard base64, zonder "data:"-voorvoegsel)` |

- Beelden: langste zijde ≤ 768 px, zo gecomprimeerd dat de blob onder 262 144 tekens blijft
  (richtwaarde ≤ 120 kB binair). Pixelkunst (`pixelated: true`) mag kleiner, Tep schaalt die scherp op.
- Beelden alleen van de nieuwste 120 momenten plus favorieten (maximaal 200); oudere beelden krijgen
  een grafsteen. `moments` gaan er allemaal heen.
- Nooit: transcript, samenvatting-van-het-gesprek, gesprek, audio, namen van naasten, sleutels.

### 6.4 Orbit

Orbit gebruikt `orbit2` met zout `orbit2/v1` en dezelfde codec (§3, met `orbit2/v1|1|` in de AAD en
blobs ≤ 65 536 tekens). Koppelen gaat met Orbit's eigen code (`XXXX-XXXX`, CPace-ristretto255). Tep is
daarbij de *responder* (B). Tep schrijft in Orbit alleen `tasks` (afvinken; een herhalende taak krijgt
net als in Orbit meteen zijn volgende exemplaar).

### 6.5 `tep` (Tep ↔ Tep op zak, beide kanten op)

Tep's eigen ruimte, gedeeld met de telefoon-app **Tep op zak**. Tep op zak maakt de ruimte en toont de QR-code
(`app=tep`); de tablet scant hem zoals bij de andere apps. Daarna synchroniseren beide toestellen volledig (push,
pull, live seintje). De vormen staan in `core/…/space/TepSpace.kt`.

| coll | id | velden (naast id/updatedAt/deletedAt) | wie schrijft |
|---|---|---|---|
| `settings` | `"tablet"` | `settings`: de instellingen van Tep als JSON (`TepSettings`), zonder `pinHash` en `demo` (die blijven op de tablet). Velden die een toestel niet kent, houden hun eigen waarde | beide |
| `wisdom` | uuid | `text` (1–500 tekens, regeleinden mogen), `createdAt` | telefoon |
| `photos` | uuid | `mime: "image/webp"\|"image/jpeg", w, h, data` (base64; langste zijde ≤ 1600 px, ≤ 140 kB, zodat de blob onder 262 144 tekens blijft), `createdAt`. Hoogstens 60 | telefoon, alleen via wifi |
| `commands` | uuid | `kind: "show"\|"shot"\|"pair"\|"unpair"\|"sync", at` (epoch-ms), en per soort `screen` (naam uit `Screen`, bij `show`), `text` (wat de telefoon scande, bij `pair`: een `tep://koppel`-link of Orbit-code), `app` (bij `unpair`) | telefoon |
| `shots` | id van het `shot`-commando | `mime, w, h, data` (zoals `photos`), `screen, at`: wat de tablet op dat moment toonde | tablet |
| `status` | `"tablet"` | `version, screen, awake, battery, charging, apps: [{id, paired, lastOk, error}], at` | tablet |
| `claude` | `"routine"` | `url` (de fire-URL van de Claude-taak, of alleen `trig_…`), `token` | beide (in de praktijk de telefoon) |
| `meta` | `"app"` | `app: "tep", format: 1`. Zo is de ruimte nooit leeg (een lege ruimte ruimt de server na een dag op); de tablet negeert hem | telefoon, bij het maken van de ruimte |
| `links` | id van de app (`orbit`, `habitracer`, `habitbattle`, `dhd`; nooit `tep`) | `space` (uuid), `master` (base64url, 32 bytes): de koppeling van die app, zodat een nieuwe tablet ze terug kan krijgen | tablet |
| `restore` | uuid | `apps` (lijst met app-ids), `at` (epoch-ms), `from: "tablet"\|"phone"`, `state: "asked"\|"ok"\|"no"\|"done"`, `decidedAt`, en na afloop `result` (één regel Nederlands) en `doneAt` | beide |

- **Commando's** voert de tablet één keer uit als `at` niet ouder is dan 10 minuten, en daarna begraaft hij ze
  (grafsteen, zodat bijvoorbeeld de koppelcode van `pair` niet op de server blijft staan). Ouder of onbekend:
  meteen begraven.
- **Schermafbeeldingen** (`shots`) begraaft de tablet na een uur; de telefoon gebruikt ze om op te omcirkelen.
- De **status** schrijft de tablet alleen als er iets veranderd is, en anders hoogstens elk half uur.
- **Foto's en wijsheden** wissen gebeurt met een grafsteen; de tablet ruimt dan het bestand op.
- **Koppelingen bewaren** (`links`): de tablet schrijft er één zodra hij een app koppelt, en vult na elke sync aan
  wat ontbreekt of veranderd is. Ontkoppelt iemand een app op de tablet, dan begraaft hij die koppeling. Ontkoppelen
  van Tep op zak laat ze staan: juist dan zijn ze nodig. De sleutels staan versleuteld in de ruimte, net als de
  rest; wie de sleutel van de `tep`-ruimte heeft (de tablet en Tep op zak), kan ze lezen.
- **Terugkoppelen** (`restore`): de tablet vraagt (`from: "tablet"`, `state: "asked"`); Tep op zak toont de vraag
  bovenaan en zet hem na de vingerafdruk, het gezicht of de schermvergrendeling op `ok` (of op `no`). Vanaf de
  telefoon (`from: "phone"`) is een verzoek meteen `ok`. De tablet voert een `ok` uit als `decidedAt` niet ouder is
  dan 10 minuten: per app `check` met de bewaarde sleutel en dan koppelen zoals bij een QR-code. Daarna zet hij
  `state: "done"` met `result`; de telefoon toont dat, en na 10 minuten begraaft de tablet het verzoek. Een vraag
  zonder antwoord vervalt na 10 minuten. Een koppeling die de server niet meer kent, begraaft de tablet in `links`.
  Let op: de bevestiging zit in de apps, niet in de versleuteling. Wie de sleutel van de `tep`-ruimte heeft, kan
  ook zelf een `ok` schrijven.

### 6.6 `memorytrimmert` (Memorytrimmert ↔ Tep, beide kanten op)

De ruimte van de telefoon-app **Memorytrimmert** (geheugentraining). Memorytrimmert maakt de ruimte en toont de
QR-code (`app=memorytrimmert`); de tablet scant hem zoals bij de andere apps. Daarna synchroniseren beide volledig.
Elk toestel schrijft alleen zijn eigen dagen, zodat laatste-schrijver-wint nooit een uitslag kwijtraakt. De vormen
staan in `geheugen/…/logic/Records.kt`.

| coll | id | velden (naast id/updatedAt/deletedAt) | wie schrijft |
|---|---|---|---|
| `days` | `phone-JJJJ-MM-DD` of `tep-JJJJ-MM-DD` (de lokale datum) | `ctx: "phone"\|"tep"`, `date` (`JJJJ-MM-DD`), `results`: lijst van `{g, t, l, ok, n, d, dc}`, oudste eerst. `g` is het spel (`cijfers`, `cijfers-terug`, `blokjes`, `patroon`, `kleuren`, `letters`, `op-volgorde`, `veranderd`, `waar`, `kleur-vorm`, `afleiding`), `t` het moment van antwoorden (epoch-ms), `l` het niveau, `ok` goed/fout of `null` (op Tep niet op tijd beantwoord: telt niet mee), `n` hoeveel dingen te onthouden, `d` (Tep) de minuten tussen zien en vragen, `dc` (telefoon) deel van de uitdaging van de dag. `n`, `d` en `dc` vallen weg als ze 0 of `false` zijn | `phone-…` de telefoon, `tep-…` de tablet |
| `meta` | `"app"` | `app: "memorytrimmert", format: 1`. Zo is de ruimte nooit leeg | telefoon, bij het maken van de ruimte |
| `meta` | `"tep"` | `pairedAt` (ISO-tijd). Zo weet de telefoon dat de tablet de code heeft gescand | tablet, na de eerste geslaagde sync |

- Een uitslag voegt het toestel toe aan het dagdocument van die dag en schrijft het hele document opnieuw. Onbekende
  spellen en kapotte uitslagen slaan beide kanten over.
- Het **niveau** bewaart niemand: elk toestel speelt de uitslagen van zijn eigen kant (`ctx`) opnieuw af met een
  trap per spel (2 goed op rij: een stap omhoog, 1 fout: een stap omlaag). Op Tep gaan het aantal dingen en de
  wachttijd (1 tot 15 minuten) samen omhoog.
- **Op Tep** toont de tablet per dag een vast aantal uitdagingen (instelling `memoryPerDay`, standaard 8, 0 is uit),
  verspreid over de schermtijden: eerst *Onthoud dit*, minuten later *Wat was het?*. Wie niet binnen 10 minuten
  antwoordt, krijgt `ok: null`.
- Ontkoppelen op de telefoon wist de ruimte op de server; de uitslagen blijven op de telefoon, en bij opnieuw
  koppelen gaan ze mee naar de nieuwe ruimte.

### 6.7 `ffeerder` (Ffeerder ↔ Tep, beide kanten op)

De ruimte van de telefoon-app **Ffeerder** (levenslessen; voorheen de web-app *Te Laat Geleerd*). Ffeerder maakt
de ruimte en toont de QR-code (`app=ffeerder`); de tablet scant hem zoals bij de andere apps. Daarna synchroniseren
beide volledig. De tips zelf staan niet in de ruimte: beide apps hebben dezelfde lijst ingebouwd
(`lessen/src/main/assets/lessen/tips.json`, gemaakt met `tools/ffeerder-data.mjs` uit de repo van Ffeerder), en de
ruimte bewaart alleen wat je ermee deed. De vormen staan in `lessen/…/logic/Records.kt`.

| coll | id | velden (naast id/updatedAt/deletedAt) | wie schrijft |
|---|---|---|---|
| `profile` | `"me"` | `categories` (ids van categorieën; leeg is alles), `notifyOn`, `notifyTime` (`UU:MM`), `offered` (vanaf 1.1: de categorieën die je hebt kunnen kiezen; ontbreekt het, dan 1–10) | telefoon |
| `tips` | het nummer van de tip (`"42"`) | `saved` (ISO-tijd of `null`), `feedback: "relevant"\|"irrelevant"\|null` (duim omhoog of *niet interessant*), `feedbackAt` (ISO-tijd of `null`), `via: "phone"\|"tep"` | beide |
| `actions` | `act-…` | `tipId`, `note` (of `null`), `createdAt`, `completed`, `completedAt` (of `null`) | telefoon |
| `days` | `JJJJ-MM-DD` (de lokale datum) | `date`, `tipId` (de tip van de dag), `more` (de extra tips van die dag, *Nog een tip*) | telefoon |
| `meta` | `"app"` | `app: "ffeerder", format: 1`. Zo is de ruimte nooit leeg | telefoon, bij het maken van de ruimte |
| `meta` | `"tep"` | `pairedAt` (ISO-tijd). Zo weet de telefoon dat de tablet de code heeft gescand | tablet, na de eerste geslaagde sync |

- Elke tip waar iets mee gebeurde heeft een eigen document, zodat de telefoon en Tep allebei een tip kunnen bewaren
  of *niet interessant* kunnen vinden zonder elkaar te overschrijven (laatste-schrijver-wint per tip). *Niet
  interessant* haalt ook `saved` weg.
- **Leren**: bewaren, een actie, een afgeronde actie en een duim omhoog tellen vóór de categorie en de onderwerpen
  (tags) van die tip, *niet interessant* telt ertegen. Beide apps rekenen dat zelf uit de `tips`- en
  `actions`-documenten (`Taste.kt`); er wordt geen score bewaard. Een tip die *niet interessant* is, komt nooit terug.
- **Op Tep** toont het Ffeerder-scherm de eerste keer op een dag de tip van de dag van de telefoon (`days`), en daarna
  elke keer een andere tip uit je categorieën, gewogen naar wat Ffeerder geleerd heeft. Dat gaat in rondes: een tip
  komt pas terug als alle tips uit je categorieën een keer geweest zijn, en een nieuwe ronde begint niet met de
  laatste van de vorige. Welke tips al geweest zijn, houdt Tep zelf bij (lokaal op de tablet, niet in de ruimte),
  zodat een update of herstart ze niet vergeet. Tep schrijft alleen `tips` (met `via: "tep"`).
- **Nieuwe categorieën** (zoals *Ouders & zorg* in 1.1) komen niet vanzelf bij je onderwerpen: de telefoon vraagt
  het één keer (*Nieuw onderwerp*) en zet het id daarna in `offered`. Wie *alles* koos (`categories` leeg), krijgt
  ze meteen.
- Ontkoppelen op de telefoon wist de ruimte op de server; alles blijft op de telefoon, en bij opnieuw koppelen gaat
  het mee naar de nieuwe ruimte.
- De Claude-sleutel (optioneel, voor *Vraag Claude hoe dit voor jou werkt*) staat nooit in de ruimte: alleen
  versleuteld op de telefoon.

## 7. Testwaarden

```
M        = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8          (bytes 0..31)
auth     = yJHoijrBa6_h7tTv2fJqaL-Wwl5WFyuU-4wLaiXAWVs
k(habits, "h1") = 2oUdDqqvYPF-uV96KrLiCdWaIATsdoXa
doc      = {"id":"h1","updatedAt":"2026-12-08T09:30:00.000Z","deletedAt":null,"name":"Hardlopen"}
iv       = 000102030405060708090a0b
blob     = 1.AAECAwQFBgcICQoLpNQhM5d3QAVFax68YBYS1lRMW2fovcIrqmD3CMLvNgnACHgf449ypjhVZlUZ6GiFfa2DyYCm0sSOrMGHbWgPrpXNktQ5eh0ogOHo5rQ28qdiceHfQ4WdXfy9nIAV4a3mUUq9659FvIe7hbnG6npLcyWDvxSzBk-OeQ
link     = tep://koppel?v=1&app=habitracer&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8
```

(`P` is precies `{"c":"habits","d":<doc hierboven>}` met de velden in deze volgorde.)

## 8. Feedback aan Claude (omcirkelen)

Op de tablet (pen-icoon, verschijnt bij aanraken) of in Tep op zak (op een verse schermafbeelding, `shot`) omcirkel
je dingen in vier kleuren: rood, geel, groen en blauw, met per cirkel een getypte of ingesproken notitie (het
toestel maakt van spraak tekst; alleen de tekst gaat mee). Daarna tik je op **Stuur naar Claude**.

1. Het toestel tekent de cirkels met hun nummer op de afbeelding (JPEG, langste zijde ≤ 1600 px) en zet die met
   de cirkels als JSON in de **feedback-inbox**: `tep_feedback_submit(p_space, p_auth, p_read_hash, p_source,
   p_screen, p_mime, p_image, p_marks)` → `{id}` (migratie `supabase/migrations/20261208150000_tep_feedback.sql`).
   Alleen een toestel van een `tep`-ruimte mag dat (met de `auth` van die ruimte). Dit deel is bewust **niet**
   end-to-end versleuteld, zodat Claude het kan lezen; het staat apart van appsync, niemand kan de inbox
   opvragen, en alles wordt na 7 dagen gewist.
2. `p_read_hash` = hex(sha256(utf8(token))), met `token` = 32 willekeurige bytes als base64url. Met dat token (en
   alleen daarmee) haalt Claude dit ene item op: `tep_feedback_fetch(p_id, p_token)` →
   `{id, createdAt, source, screen, mime, image, marks}`.
3. Het toestel wekt de Claude-taak (een geplande taak met API-trigger, uit `claude/routine`):
   `POST <url>` met `Authorization: Bearer <token van de taak>`, `anthropic-version: 2023-06-01`,
   `anthropic-beta: experimental-cc-routine-2026-04-01` en `{"text": …}`. De tekst noemt de bron, het scherm, per
   nummer de kleur en de notitie, en hoe het item op te halen is (`Marks.fireText`).
4. Claude haalt het item op, bekijkt de afbeelding en voert het door: een pull request met het label `omcirkel`
   en een hoger versienummer. Alleen als iets echt onduidelijk is, vraagt Claude het eerst in de chat.
5. De robot `.github/workflows/omcirkel.yml` merget die pull request zodra de build groen is (alleen een branch
   `claude/…` uit de repository zelf, en niets aan workflows, `.claude/`, `supabase/`, Gradle-wrapper, root-build of
   ondertekening) en start de release. De release-notitie begint met `Nieuw in Tep x.y.z:` en daaronder `- <titel>`
   per pull request, met ` (omcirkeld)` erachter voor het label `omcirkel`; de tablet laat dat zien op zijn
   update-banner en als vinkje bij de pen (`Updates.news`).

`marks` = `{v: 1, w, h, screen, marks: [{n, color: "rood"|"geel"|"groen"|"blauw", note, via: "tekst"|"spraak"|"geen",
box: [x0, y0, x1, y1], points: [[x, y], …]}]}` met coördinaten 0..1 van de afbeelding (hoogstens 12 cirkels,
60 punten per cirkel, 600 tekens per notitie).

## 9. Power Booster (thuisnetwerk, `pblan/v1`)

Power Booster praat zonder server met Tep: de telefoon stuurt zijn dag rechtstreeks naar de tablet, binnen
het eigen wifi-netwerk. De inhoud is net zo eind-tot-eind versleuteld als hierboven; het netwerk ziet alleen
een ruimte-label, een volgnummer en onleesbare blobs.

Referentie: `app/src/main/java/nl/constantdynamics/tep/sync/lan/`. `PbLan.kt` en `Wire.kt` zijn, op de
package-naam na, gelijk aan die in `tablet/` van de Power Booster-repo, en beide hebben dezelfde testwaarden
(§9.6).

### 9.1 Sleutels en koppelen

```
M     = 32 willekeurige bytes, base64url zonder opvulling (43 tekens), gemaakt door de telefoon
salt  = utf8("powerbooster/lan/v1")
room  = base64url(HKDF-SHA-256(M, salt, info = "room", 9 bytes))       → 12 tekens, mag over het netwerk
enc   = AES-256-GCM-sleutel uit HKDF-SHA-256(M, salt, info = "data", 32 bytes)
```

De QR-code (Power Booster: Instellingen → Tablet (Tep) → Koppel met Tep → Toon QR-code):

```
tep://koppel?v=1&app=powerbooster&m=<M>
```

Er is geen ruimte-id (`s`): de telefoon maakt geen ruimte op een server aan. Dezelfde regels als in §5: pas
tonen na een tik, na 2 minuten weer weg, en "Laat alleen je eigen tablet deze code scannen". Na het scannen
start Tep een kleine HTTP-server en meldt zich in het netwerk aan.

### 9.2 Vinden en verbinden

- Tep luistert op poort **47474** (bezet: een vrije poort) en registreert de NSD/mDNS-dienst `_tep._tcp.`
  met de naam `Tep`, alleen zolang Power Booster gekoppeld is.
- De telefoon probeert achter elkaar: het laatste adres dat werkte, een zelf ingetypt adres (Tep toont het in
  zijn instellingen bij Power Booster), en daarna wat NSD binnen 4 seconden vindt (IPv4 eerst).
- Eén aanroep: `POST http://<host>:<poort>/powerbooster/v1/sync`, `Content-Type: application/json`, hooguit
  512 kB. Andere methodes krijgen 405, andere paden 404.

### 9.3 Envelop

```
AAD   = utf8("pblan/v1|" + richting + "|" + room + "|" + seq)          richting = "req" of "res"
blob  = "1." + base64url(iv(12) ‖ ciphertext ‖ tag(16))
```

Verzoek van de telefoon:

```json
{"v":1,"room":"MqJFgyuhV13R","seq":8,"blob":"1.…"}
```

Antwoorden van Tep:

| Status | Inhoud | Betekenis |
|---|---|---|
| 200 | `{"v":1,"blob":"1.…"}` | gelukt; de blob is verzegeld met `res` en hetzelfde `seq` |
| 404 | `{"v":1,"error":"unknown-room"}` | Tep kent deze koppeling niet (opnieuw de QR-code scannen) |
| 409 | `{"v":1,"error":"replay","last":12}` | `seq` was niet hoger dan het laatst geaccepteerde nummer |
| 400 | `{"v":1,"error":"bad"}` | onleesbaar, of de blob gaat niet open |

`seq` loopt per koppeling op. De telefoon bewaart het volgende nummer vóór het versturen. Tep controleert het
nummer pas nadat de blob openging, zodat een vreemde de teller niet kan uitlezen of verschuiven. Krijgt de
telefoon een 409 (bijvoorbeeld na het terugzetten van een back-up), dan gaat hij verder vanaf `last + 1` en
probeert het één keer opnieuw.

### 9.4 Inhoud

Verzoek (`req`), de dag zoals de telefoon hem toont, met alle teksten al in het Nederlands:

```json
{
  "sentAt": 1765185000000,
  "acked": ["a1"],
  "day": {
    "date": "2026-12-08", "title": "Dinsdag 8 december", "dayType": "Thuisdag",
    "wake": "2026-12-08T07:00", "bed": "2026-12-08T23:00", "lead": 5, "grace": 20, "checkedIn": true,
    "moments": [{
      "id": "move-1", "kind": "movement", "icon": "person-simple-run", "title": "Schouders los",
      "sub": "2 minuten · 10 keer", "why": "Na een uur zitten…", "time": "2026-12-08T10:30",
      "end": "2026-12-08T10:32", "status": "open", "steps": ["Ga rechtop staan…"],
      "choices": [{"id": "walk5", "title": "5 minuten lopen", "sub": "Telt als beweging", "icon": "person-simple-walk"}]
    }],
    "progress": [{"kind": "water", "label": "Water", "done": 600, "target": 2000, "unit": "ml"}],
    "week": 64
  }
}
```

- `kind`: `coffee`, `water`, `tea`, `movement` of `walk`. `icon`: een Phosphor-naam. `status`: `open`, `done`,
  `skipped` of `missed`. Tijden zijn lokale datum-tijden zonder zone.
- `lead`: zoveel minuten vóór een moment telt het als "nu"; `grace`: zoveel minuten erna schuift een gemist
  moment op. Tep toont een moment in die periode als banner linksboven (tot het is afgevinkt); vóór 1.13.0
  sprong het scherm ernaartoe.
- `choices` staan alleen bij de eerstvolgende open momenten.
- `film` (vanaf Power Booster 1.5.0, optioneel): bij een open beweegmoment waarvan de oefening een filmpje heeft,
  waar dat staat: `https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/<oefening>.webp`,
  een bewegende WebP zonder achtergrond (480 × 540). Tep (vanaf 1.16.0) haalt alleen adressen onder
  `…/powerbooster/releases/download/` op, één keer, op wifi, en bewaart ze; een nieuwe set filmpjes krijgt een
  nieuw adres.

Antwoord (`res`), wat er op de tablet is aangetikt en wat de telefoon nog niet heeft bevestigd:

```json
{"actions":[{"id":"a2","type":"done","momentId":"coffee-1","date":"2026-12-08","at":1765185300000}],"tep":"1.6.0"}
```

| `type` | Extra veld | Op de telefoon |
|---|---|---|
| `done` | | afvinken (als het moment nog open is) |
| `undo` | | afvinken terugdraaien (als het moment gedaan is) |
| `later` | `minutes` (1–240) | het moment zoveel minuten opschuiven |
| `choose` | `choiceId` | het alternatief doen en afvinken; onbekende keuze = gewoon afvinken |
| `wake` | `time` (`"HH:mm"`), `momentId` = `"wake"` | de dag begon om die tijd (sinds Tep 1.8.0); wat gedaan of zelf verplaatst is blijft staan, de rest schuift mee. Een tijd in de toekomst negeert de telefoon. Tep schuift de open momenten meteen zelf mee tot de telefoon de nieuwe dag stuurt |

Een actie voor een andere `date` of een onbekend moment negeert de telefoon (maar bevestigt hem wel). De
telefoon onthoudt de laatste 100 toegepaste `id`'s en stuurt ze steeds mee in `acked`; Tep gooit die uit
zijn wachtrij. Zo wordt elke tik precies één keer toegepast, ook als een antwoord onderweg zoekraakt.
Tep toont een tik meteen zelf (optimistisch) tot de volgende dag van de telefoon binnenkomt.

### 9.5 Wanneer de telefoon synct

Na elke wijziging in het plan (binnen een seconde), elke minuut zolang Power Booster open is, vlak voor elke
herinnering, en verder elk kwartier op de achtergrond. Zolang er een moment "nu" is (vanaf Power Booster 1.4.0):
elke 10 seconden met het scherm aan, elke minuut met het scherm uit (een slapende telefoon kan langer wachten)
en elke 3 minuten buiten wifi. Die snelle rondes proberen alleen het adres dat het laatst werkte; zoeken in het
netwerk doen de andere. Een tik op de tablet staat dus binnen een paar seconden op de telefoon zolang het scherm
aan is. Een herinnering voor wat daarna gedaan, overgeslagen of verschoven is, verdwijnt zonder geluid; een
herinnering voor meerdere momenten houdt de rest. Voor Tep verandert er niets: het antwoordt alleen vaker.

### 9.6 Testwaarden

```
M        = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8          (bytes 0..31)
room     = MqJFgyuhV13R
iv       = 000102030405060708090a0b
req, seq 7, P = {"sentAt":1765185000000,"acked":["a1"]}
blob     = 1.AAECAwQFBgcICQoLlbYgcaW1EmN2UrAVVvsQrQ4Y2a_clfz9t5DIr1UyJD98kwuFfFN8IJhSr3rDC91aZYxxwR2aOA
res, seq 7, blob = 1.AAECAwQFBgcICQoLlbYyd7-oPHknSrt5G-xI8RkSy_7eh-Dz4YjboRJsJGFI3w-Wcixsz0cqDMlo72h1Qxpw2JFicZQ22ukhboUmqSX1WSvNEu-aWOeW5HalGqVRYjwNJr8EAJOLeWKdBBtiUQ
         → {"actions":[{"id":"a2","type":"done","momentId":"coffee-1","date":"2026-12-08"}]}
```
