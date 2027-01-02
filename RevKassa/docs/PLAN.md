# RevKassa — projekti plaan

Väike iseteeninduslik baarikassa ühele organisatsioonile: liige võtab õlle, märgib selle ise
üles ja summa läheb tema arvele. Adminid hoiavad laoseisu ja hinnad korras ning kinnitavad, kui
liige on oma võla tasunud. Liikmemaks, mille laekur lisab, läheb samale saldole ja adminid saavad
võlglastele e-postiga maksenõude saata. Lisaks korraldavad adminid üritusi: osalejad,
osalustasu liikmetaseme järgi ja ürituse eelarve, valikulise AI abilisega eelarve ja
retseptide jaoks.

Rakendus on **eesti keeles** (UI ja e-kirjad). Kood, API väljad ja andmebaasi tabelid on
inglise keeles; dokumentatsioon on eesti keeles.

Andmemudel: [DB-MODEL.md](DB-MODEL.md). Taskid: [backend](BACKEND-TASKS.md), [frontend](FRONTEND-TASKS.md).
Konventsioonid: [backend/CLAUDE.md](../backend/CLAUDE.md), [backendi struktuur](backend/projekti-struktuur.md),
[frontendi struktuur](frontend/projekti-struktuur.md), [Vue komponent](frontend/vue-komponendi-struktuur.md).
Mockupid: "RevKassa Mockups" disainilõuend — vt [mockupid/loudend.md](mockupid/loudend.md) (link, lugemise juhend, ekraanide register).

## Ulatus (v1)

Sees:
- Admin saab luua **rolle** (nt "Laekur Tartu"): mis admini lehti roll vaatab või muudab ja mis linnas (või kõigis). Liikmel
  võib olla mitu rolli. Admini lehed avanevad parooliga sessioonis `ADMIN`-ile ja rolliga liikmele
  tema lehtede ja linnade ulatuses (vt "Õigused").
- Kaks sisselogimise viisi; sisseehitatud rollid `MEMBER` ja `ADMIN` (admin on ka liige, tohib kõike):
  - **PIN** (nime ega e-posti ei valita) — **ainult admini registreeritud seadmes** (baaritahvel).
  - **E-post + parool** — igal pool mujal (isiklik telefon, arvuti), ka tahvlis. Annab samad
    liikme õigused (k.a ostmine); admini lehed avanevad ainult parooliga sessioonis.
- Konto loob alati admin; liige saab e-postiga **ühekordse lingi parooli määramiseks**.
  "Unustasid parooli?" saadab uue lingi.
- Iseteeninduslik ost: vali joogid, kinnita, summa läheb liikme saldole.
- Isiklik ostuvaade: iga liige märgib lemmikjoogid tärniga ja järjestab need; lemmikud on
  ees, kõik muu all.
- Liikme saldo: positiivne = ettemaks, negatiivne = võlg. **Võlalimiiti ei ole:** adminid
  jälgivad suuri võlgu ülevaatelehelt.
- Maksmine kaardi või pangaülekandega — võla tasumiseks või **ette maksmiseks**. Rakendus
  makseid **ei töötle**: liige teatab maksest, admin kinnitab selle pangaväljavõtte /
  kaarditerminali järgi.
- Laoseis toote kaupa pearaamatuna: tarned, müügid, inventuuri parandused, mahakandmised.
- Admin: tooted ja hinnad, tarned, inventuur, ootel maksed, liikmed, saldod.
- Külalistel kontot pole: liige ostab külalisele oma arvele ja vastutab tasumise eest. Üks
  hinnakiri kõigile.
- **Liikmemaks** (B61): laekur vaatab nimekirja üle ja lisab tasud ühe nupuga nõuetena; rakendus ise midagi ei võta.
  Summad (liikmemaks ja 30-klubi) määratakse linna kaupa. Varem automaatselt võetud tasud on näha ja tühistatavad.
- **Arve e-kirjad:** admin saab admini paneelist saata negatiivse saldoga liikmetele
  maksenõude e-postiga. Iga saadetud kiri salvestatakse.
- **Liikmetasemed:** igal liikmel on tase (alguses 5, nt Täisliige, Noorliige, Vilistlane,
  Toetajaliige, Auliige). Adminid nimetavad ümber, lisavad, järjestavad ja võtavad kasutusest
  maha; arv ei ole fikseeritud.
- **Ürituste haldus** (admin): loo üritus, määra osalustasu taseme kaupa, ava registreerimine;
  liikmed **registreeruvad ise** rakenduses või lisab admin nad (tasu läheb saldole); osalejat
  saab eemaldada ainult admin; ürituse eelarve kategooriate kaupa (joogid, snäkid, toit,
  meelelahutus, ruum, kaunistus, muu) planeeritud ja tegelike summadega võrreldes tasudest
  laekuvaga.
- **AI abiline (valikuline):** ürituse eelarves saab admin küsida keelemudelilt abi:
  eelarve mustand, ostukogused, retseptid osalejate arvu järgi. Ettepanekud lisatakse eelarvesse
  ainult siis, kui admin need vastu võtab. Väljas, kui API võtit pole seadistatud.

Väljas (praegu): veebimaksed, vaadi/mahu arvestus, mitu asukohta, käibemaksuarved /
raamatupidamise eksport, muud e-kirjad peale arvete ja parooli linkide (kviitungid, automaatsed meeldetuletused), liikmete
iseregistreerimine (organisatsiooni liikmeks), liikme enda ürituselt loobumine, piletimüük /
ürituse maksed, AI mujal kui ürituse abilises.

## Reeglid

Sisselogimine
- **Usaldatud seade:** admin avab baaritahvlis parooliga sisselogitult "Registreeri see seade
  baaritahvliks" ja annab nime. Server loob juhusliku tokeni (32 baiti), salvestab selle
  SHA-256 räsi tabelisse `trusted_device` ja paneb seadmesse küpsise `REVKASSA_DEVICE`
  (`HttpOnly`, `SameSite=Strict`, tootmises `Secure`, kehtib 400 päeva ja pikeneb igal
  kasutamisel). Admin näeb seadmete nimekirja (nimi, registreeritud, viimati kasutatud) ja saab
  seadme **tühistada**; tühistatud või tundmatu küpsis = tavaline seade.
- **PIN-iga sisselogimine** (`POST /api/auth/pin`) töötab ainult kehtiva seadmeküpsisega;
  muidu 403 ja PIN-i üldse ei kontrollita. UI küsib avalehel `GET /api/auth/device` ja näitab
  usaldatud seadmes PIN-i klahvistikku, mujal e-posti ja parooli vormi.
- PIN tuvastab liikme üksi, seega on PIN-id **unikaalsed**, täpselt **6 numbrit**. Admin määrab /
  lähtestab PIN-i (näidatakse üks kord) ja liige saab selle ise muuta konto lehel (praegune PIN +
  uus kaks korda; uus peab olema unikaalne ja eelmisest erinev). PIN salvestatakse
  HMAC-SHA256-na serveri salajase võtmega, et sisselogimisel saaks liikme selle järgi üles leida
  ilma PIN-i ennast salvestamata. PIN-e e-postiga ei saadeta.
- PIN-i jõurünnaku kaitse **seadme kaupa**: pärast 5 valet PIN-i lukustub klahvistik **1
  minutiks**. Pärast lukustust lukustab **iga järgmine** vale PIN uuesti, iga kord pikemalt:
  **5 min → 10 min → 30 min → 1 h → 1 päev**, edasi jääb 1 päev. Õnnestunud sisselogimine
  nullib loenduri ja taseme. Lukustuse ajal klahvistik ei võta sisestust vastu ja näitab
  järelejäänud aega. Õnnestunud sisselogimised ja lukustused logitakse.
- PIN-sessioon lõpeb "Logi välja" / "Valmis, logi mind välja" peale või pärast **1 minutit
  tegevusetust**. Seda jõustab server (sessiooni aegumine) ja peegeldab UI, mis naaseb PIN-i
  klahvistikule. PIN-sessioon ei anna kunagi admini õigusi.
- **Parooliga sisselogimine** (`POST /api/auth/login`, e-post + bcrypt parool) töötab igas
  seadmes. Sessioon aegub pärast **30 minutit tegevusetust**. Liikmel on tavalised liikme
  õigused, `ADMIN`-il lisaks admini lehed. Vale e-post, vale parool ja määramata parool annavad
  sama vastuse. Jõurünnaku kaitse sama kasvava lukustusega **IP kaupa** (eraldi loendur).
- **Parooli link:** liikme loomisel saadab rakendus talle e-kirja lingiga
  `<app-url>/set-password?token=…` (kutse, kehtib **7 päeva**). "Unustasid parooli?" (e-post)
  saadab lähtestamise lingi (kehtib **1 tund**); vastus on alati sama, olenemata sellest, kas
  e-post on olemas. Admin saab liikmele uue kutse saata. Token on juhuslik (32 baiti), andmebaasis
  ainult selle SHA-256 räsi (`password_token`), link on **ühekordne**: kasutamisel märgitakse
  kasutatuks ja liikme teised kehtivad lingid tühistatakse. Parool: vähemalt **10 märki** (kuni 72 baiti — bcrypt piir), vähemalt üks **suurtäht**, **väiketäht** ja
  **erimärk**; mitte rohkem kui kaks sama märki järjest (`paroooool`) ega kolme järjestikust tähte või numbrit
  (`abc`, `123`, `cba`). Reeglid kehtivad uue parooli määramisel, mitte sisselogimisel.
  Parooli määramine ei logi sisse — liige logib pärast sisse tavaliselt.
- Liige saab konto lehel parooli muuta (praegune + uus kaks korda).
- Mitteaktiivne liige ei saa kummagi viisiga sisse logida ega parooli linki kasutada.

Raha
- Kõik summad on täisarvulised **eurosendid** (Javas `long`, SQL-is `bigint`). Mitte kunagi `double`.
- Saldo = laekumised − nõuded − baariostud, linna kaupa (B57); laekumised katavad vanima rea enne.
- Saldo muutub ainult `account_entry` rea kaudu, mis kirjutatakse samas transaktsioonis
  vahemällu salvestatud `member_balance.balance_cents` uuendusega.
- Saldo on **linna kaupa**: igas linnas eraldi, makstakse selle linna IBAN-ile ja linnade saldod ei tasaarveldu. Ost ja
  selle tagasivõtmine lähevad ostu linna, makse selle linna saldole, kelle IBAN-ile maksti, liikmemaks kodulinna (lisamise
  hetkel) ja ürituse tasu ürituse linna saldole.
- Ühiku hind kopeeritakse igale ostureale, et hilisemad hinnamuutused ajalugu ümber ei kirjutaks.
  Samamoodi kopeeritakse toote ostuhind (admin määrab toote vormis, liige seda ei näe), et müügiaruande
  marginaal ei muutuks tagantjärele; enne ostuhinna määramist tehtud müügid kasutavad toote praegust ostuhinda.

Ostud
- Liige võib oma ostu tagasi võtta 10 minuti jooksul; admin võib tagasi võtta mis tahes ostu.
- Tagasivõtmine ei kustuta ridu: ost märgitakse `REVERSED` ja kirjutatakse kompenseerivad
  `account_entry` ja `stock_movement` read.

Maksed
- Liige võib enne ostmist ette maksta; positiivne saldo on ettemaks ja ostud vähendavad seda.
- Makseplatvormi ega pangalingi lepinguid pole: liige maksab tavalise pangaülekandega. Rakendus
  näitab saaja nime, IBAN-i (admin seadistab) ja soovitatud selgitust kopeerimisnuppudega.
- Liige teatab summa ja valikulise viite → `PENDING` (`BANK_TRANSFER`). Saldot muudavad ainult
  `CONFIRMED` maksed: admin kinnitab pärast laekumise nägemist pangas. Admin saab makse ka kohe
  kinnitatuna sisestada.

Ladu
- `product.stock_qty` on vahemälu tema `stock_movement.quantity_delta` summast.
- Müüki ei blokeerita, kui laoseis jõuab 0-ni — külmkapp on tõde. Negatiivset laoseisu
  näidatakse adminile kui "vajab inventuuri".
- Inventuur: admin sisestab loetud koguse; rakendus kirjutab vahe kohta `STOCKTAKE` liikumise.

Liikmemaks (B61, LAEKURI-TABEL.md 7)
- Rakendus **ei võta ise kelleltki tasu**. Laekur valib kuupäeva (vaikimisi kuu 1. päev), vaatab linna nimekirja üle ja lisab
  tasud nõuetena (`DUES`, allikas "Lisatud pp.kk" vajutamise päevaga, tähtaeg + 21 päeva): kõik või mitte midagi.
- Nimekirjas on linna liikmed (kodulinn), kelle tase maksab liikmemaksu (`membership_level.pays_dues`), ka suletud kontoga;
  väljaarvatud ja surnud mitte. Juhtsitud ja sel kuupäeval vabastatud (viimane päev kaasa arvatud) maksavad 0 € ja neid ei
  lisata; 30-klubi maksab oma summa ("30 klubi liikmemaks"), teised tavalise. Rea saab enne lisamist välja jätta.
- Summad on linna kaupa (`organisation`), algul 15 € ja 30 €; muutus kehtib edaspidi lisatavatele, ajalugu on logis.
- Server arvutab summad lisamisel uuesti: kui nimekiri on vahepeal muutunud, ei lisata midagi (173).
- Kui kuupäeva kuul on linnas või selle linna liikmetel liikmemaksu nõudeid juba olemas (ka vana kuutasu, käsitsi või imporditud
  "Liikmemaks"), on teistkordseks lisamiseks vaja kinnitust (174). Topeltklõps ei võta seega tasu kaks korda.
- Kuni B61-ni võttis rakendus kuutasu ise (`membership_charge`). Need read jäävad lehe alla; admin saab üksiku tasu märkusega
  **tühistada**, see on lõplik. Liige näeb neid saldo ajaloos kujul "Liikmemaks · oktoober 2026".

Arve e-kirjad
- Igal liikmel on `email` (kohustuslik, sama mis sisselogimisel).
- Admini "Arved" vaade näitab negatiivse saldoga liikmeid koos e-posti ja viimase arve
  kuupäevaga. Admin märgib liikmed (vaikimisi kõik, kellel on e-post ja kellele pole viimase
  7 päeva jooksul arvet saadetud), vaatab ühe kirja eelvaadet ja saadab.
- Arve on maksenõue, mitte käibemaksuarve, ja **saldot ei muuda**. Sellel on number
  (`2026-0001`, linna ja aasta kaupa), saatmise hetke võlasumma, lahtised nõuded tähtajaga ja tasumata
  baar kuude kaupa (jäägid kokku = võlg), maksetähtaeg (14 päeva) ja makseinfo: organisatsiooni nimi, IBAN ja
  selgitus "Arve 2026-0001" (mitte viitenumber).
- Kirjad on **eesti keeles**, eesti vormingutega (`27,40 €`, `30.10.2026`, "Liikmemaks ·
  oktoober 2026"). Liige teatab maksest ikka rakenduses ja admin kinnitab selle tavapäraselt.
- Lihttekstiga e-kiri SMTP kaudu. Iga kiri saadetakse ja salvestatakse eraldi, nii et üks halb
  aadress ei peata teisi; ebaõnnestunud kirjad näitavad viga ja neid saab uuesti saata.
- Saaja nimi ja IBAN on andmebaasis (`organisation`), admin muudab neid rakenduses; muud seaded
  tulevad konfiguratsioonist: `revkassa.invoice.due-days`; kõigile kirjadele (arved, parooli lingid) `revkassa.mail.from`, `.reply-to`,
  `revkassa.app-url` (linkide jaoks) ning standardsed `spring.mail.*` SMTP seaded (saladused
  keskkonnamuutujatest). Ilma `spring.mail.host`-ita (arendus) kirjutatakse kirjad logisse.

Keel
- Kogu UI tekst on eesti keeles, kirjutatud otse Vue komponentidesse (i18n teeki pole; üks
  keel). Raha `27,40 €`, kuupäevad `16.10.2026`, kõikjal `et-EE` vorming.
- API veateated (`ApiError.message`) on **inglise keeles** — arendajale, Swaggerile ja logidele. UI
  näitab kasutajale eestikeelset teksti `errorCode` järgi (üks vastendusfail frontendis). Enumid,
  väljanimed, logid ja kood on inglise keeles.

Liikmetasemed
- `membership_level` read: nimi, järjekord, aktiivne. Viis taset luuakse koos skeemiga
  (`2_create.sql`); adminid haldavad neid liikmete vaates. Kasutusel olevat taset saab kasutusest
  maha võtta (uutele valikutele peidetud), aga mitte kustutada. Igal liikmel on täpselt üks
  tase; uus liige saab esimese.
- Tasemed määravad, kes maksab liikmemaksu ja repardi osa, ning ürituste osalustasud.

Üritused
- Üritusel on nimi, algusaeg, koht, kirjeldus ja staatus: `DRAFT` (mustand, liikmed ei näe) → `PUBLISHED`
  (liikmed näevad) → `CLOSED` (pärast toimumist; muudatusi enam ei saa) või `CANCELLED`. Avaldatud ürituse saab
  mustandiks tagasi võtta ainult siis, kui keegi ei osale.
- Osalustasu: summa taseme ja **hinnaperioodi** kohta (0 € lubatud), nt algusest 15 €, alates 01.12 25 €,
  peopäeval 40 €. Osaleja tasu on tema taseme summa perioodis, kuhu jääb tema liitumise päev; see kopeeritakse
  liitumisel osaleja reale koos tasemega ja **jääb samaks**, ka kui tasutabelit hiljem muudetakse.
- **Tasud võtab admin:** liitumine ei muuda saldot. Admin vajutab "Võta tasud" (kõigilt veel võtmata aktiivsetelt
  osalejatelt: igaühele nõue ürituse linnas, ka 0 €; võib vajutada uuesti hiljem lisatute jaoks). "Sulge" võtab järelejäänud tasud ja
  lukustab ürituse. Admin saab osaleja tasu muuta: enne võtmist muutub ainult summa, pärast võtmist ka
  nõude summa (liige näeb ajaloos märkust).
- Osaleja eemaldamine ja ürituse tühistamine kustutavad juba võetud tasu nõude; rida jääb ajaloo jaoks alles.
- Registreerimine: avaldatud üritusel on **registreerimine avatud** lüliti. Kuni üritus on `PUBLISHED` ja
  registreerimine avatud, saavad liikmed rakenduses "Üritused" all ühe kinnitusega registreeruda ("Tasu 15,00 €
  lisatakse sinu saldole, kui admin tasud võtab"). Avaldatud üritust näevad kõik liikmed ka siis, kui
  registreerimine on suletud. Registreerumine töötab nagu lisamine: tase ja tasu kopeeritakse. Saldo limiiti pole.
- Liikmed **ei saa** registreerumist tühistada: rakendus ütleb, et tuleb adminiga ühendust
  võtta. Osalejaid eemaldab ainult admin. Admin saab liikmeid lisada ka mustandile ja pärast registreerimise
  sulgemist.
- Osalejate nimekiri näitab, kes registreerus ise ja kelle lisas admin, ning kellelt tasu on võetud. Liikmed
  näevad ajaloos "Ürituse tasu · <üritus>". Liikme külalised kaetakse eelarvest, mitte osalejatena.

Ürituse eelarve
- Eelarveread: kategooria, kirjeldus, planeeritud summa, tegelik summa (täidetakse pärast
  ostmist), valikuline märkus ja kas rida tuli AI abiliselt.
- Eelarvevaade näitab planeeritud ja tegelikke summasid kategooriate kaupa, tasudest
  laekuvat (osalejate tasude summa) ja tulemust (tulu − kulud). See on planeerimisleht:
  eelarveread ei puuduta kunagi saldosid ega laoseisu.

AI abiline (valikuline)
- Kutsub backendist Google Gemini API-t (Google Gen AI Java SDK), mudel konfiguratsioonist
  (`revkassa.ai.model`, vaikimisi `gemini-3.5-flash-lite`). Sees ainult siis, kui
  `GOOGLE_API_KEY` on seatud; muidu peidab UI abilise. Tootmises kasutatakse arveldusega Google Cloudi projekti
  võtit (tasuline teenus: päringuid ei kasutata Google'i toodete parendamiseks).
- Ainult adminile, korraga ühe ürituse kohta. Kiirtegevused: "Eelarve mustand", "Kui palju
  osta", "Retsept N inimesele", lisaks vaba küsimus. Vastused on eesti keeles.
- Päring sisaldab ainult ürituse andmeid: nimi, kuupäev, kirjeldus, osalejate arv taseme kaupa, praegused
  eelarveread (ilma märkusteta) ja admini küsimus. **Mitte kunagi liikmete nimesid, e-posti ega saldosid.**
  Kirjeldus on vaba tekst: admin ei kirjuta sinna nimesid (abilise paneel ütleb, et kirjeldus saadetakse).
- Vastus tuleb tekstina koos soovitatud eelarveridadega (struktureeritud JSON). Igal
  ettepanekul on "Lisa eelarvesse"; midagi ei lisata automaatselt. Vastu võetud read
  märgitakse AI-ks.
- Piirangud: 20 päringut admini kohta päevas, väljundi maht piiratud, aegumised ja vead
  näidatakse kujul "Abiline ei vastanud" ilma lehte katki tegemata. Päringuid ja vastuseid ei
  salvestata; logisse läheb ainult kes küsis, millal ja tokenite arv.

## Arhitektuur

- Backend: Spring Boot 4 (Java 21), kaustas `backend/`, pakett `ee.revkassa`. Web MVC REST API
  `/api` all, Spring Data JPA, MapStruct, Bean Validation, springdoc (Swagger UI), Spring
  Security (sessiooniküpsis + CSRF).
- Kihid: `controller/<ressurss>/` (+ `dto/`), `controller/admin/<ressurss>/`, `service/`,
  `persistence/<entiteet>/` (entiteet, repository, mapper), `infrastructure/` (vead,
  turvalisus, konfiguratsioon, e-post, AI). Vt [backendi struktuur](backend/projekti-struktuur.md).
- Vead: `infrastructure/` erindid (`PrimaryKeyNotFoundException`, `DataNotFoundException`,
  `ForbiddenException`), vastuse keha `ApiError { message, errorCode }` (+ valikulised väljad nagu `remainingAttempts`), sõnumid ja koodid
  ühes `Error` enum'is.
- Andmebaas: PostgreSQL 16 WSL-is (`localhost:5432`, andmebaas/kasutaja/parool `revkassa`).
  Skeem on failides `docs/database/1_reset_database.sql`, `2_create.sql`, `3_import.sql`, mida käivitatakse
  käsitsi (IntelliJ Database konsool või `psql`); Hibernate ainult valideerib.
  Tootmises tehakse skeemimuudatus käsitsi muudatusskriptiga (`docs/database/muudatused/`).
- E-post: `spring-boot-starter-mail` (parooli lingid ja arved). Ajastatud töid pole (B61 eemaldas kuise tasutöö).
- AI: Google Gen AI Java SDK (`com.google.genai:google-genai`) `EventAssistant` liidese taga;
  ilma võtmeta väljalülitatud implementatsioon, testides võlts.
- Frontend: Vue 3 + Vite kaustas `frontend/`, Options API, Vue Router, axios (`api-services/`).
  Jagatud olek props/emits ja `sessionStorage` abil, Pinia't pole. Arenduses suunab Vite `/api`
  pordile `:8080`. Väljalaskeks kopeeritakse ehitatud rakendus Springi staatilistesse
  ressurssidesse, nii et kõik läheb välja ühe jar-failina. Vt [frontendi struktuur](frontend/projekti-struktuur.md).
- **Liikme vaated on mobile-first:** kujundatud ~390px telefonile ja suurendatud
  `min-width` meediapäringutega. Telefon: üks veerg, alumine tabiriba (Osta · Üritused ·
  Konto · Logi välja), tellimuse summa kleepuval alumisel ribal, puutealad ≥ 44px.
- **Ühine baaritahvel** (admini registreeritud usaldatud seade, ainus koht PIN-i klahvistikuga): 11" 1920×1200 landscape, mida brauser näitab umbes
  **1280×800 CSS px**-ina (1,5× skaleerimine). Alates `min-width: 1024px` lähevad liikme vaated
  tahvli paigutusse: päis nime, saldo ja Osta · Üritused · Konto · Logi välja nuppudega;
  ostuvaade 4-veerulise joogiruudustiku ja paremal alati nähtava tellimuspaneeliga (eraldi
  tellimuse sammu pole); konto kahes veerus; suurem klahvistik ja puutealad (≥ 52px).
- Admini vaated on desktop-first, aga peavad olema telefonis kasutatavad.

## API visand

| Meetod ja tee | Kes | Eesmärk |
|---|---|---|
| `GET /api/auth/device` | kõik | `{trusted, name}` — kas see seade on usaldatud (PIN või parooli vorm) |
| `POST /api/auth/pin` | usaldatud seade | `{pin}` → liikme sessioon (piiratud katsete arv) |
| `POST /api/auth/login` | kõik | `{email, password}` → liikme sessioon, `ADMIN`-il ka admini õigused |
| `POST /api/auth/password-reset` | kõik | `{email}` → saadab lähtestamise lingi; alati 204 |
| `POST /api/auth/set-password` | kõik | `{token, password}` → määrab parooli, link kehtetuks |
| `POST /api/auth/logout` | kõik | lõpeta sessioon |
| `GET /api/me` | liige | profiil; `balances` (saldod linna kaupa: `cityId`, `cityName`, `balanceCents`), `balanceCents` (tahvli linna saldo, mujal kodulinna); `homeCityId`, `deviceCityId` (tahvli linn, telefonis null) |
| `GET /api/cities` | liige | aktiivsed linnad (linna vahetaja telefonis; tahvlis kehtib alati tahvli linn) |
| `PUT /api/me/pin` | liige | `{currentPin, newPin}` — muuda oma PIN-i |
| `PUT /api/me/password` | liige | `{currentPassword, newPassword}` — muuda oma parooli |
| `GET /api/products?cityId=` | liige | linna aktiivsed tooted hinna ja laoseisuga (liikme `cityId`: puudub → kodulinn; tahvlis alati tahvli linn) |
| `POST /api/purchases?cityId=` | liige | `{lines:[{productId, quantity}]}` → ost selles linnas (ainult selle linna tooted, muidu 404) |
| `POST /api/purchases/{id}/undo` | liige (oma, ≤10 min) / admin | võta ost tagasi |
| `GET /api/me/entries?cityId=&page=` | liige | saldo ajalugu, iga rida linnaga (`cityId` puudub → kõik linnad) |
| `GET /api/me/claims` | liige | linna kaupa `{cityId, cityName, balanceCents, creditCents, claims, barMonths, receipts}`: lahtised nõuded tähtajaga, tasumata baar kuude kaupa, 20 uusimat laekumist; laekuri kommentaari, allikat ja tehinguliiki pole (B64) |
| `GET /api/me/favourites?cityId=` | liige | lemmiktoodete id-d selles linnas järjekorras |
| `PUT /api/me/favourites?cityId=` | liige | `{productIds:[...]}` — asendab selle linna järjestatud nimekirja |
| `GET /api/payments/details?cityId=` | liige | `{recipient, iban, description, cityId, cityName}` pangaülekande jaoks (puudub → tahvlis tahvli linn, mujal kodulinn; ka tahvlis võib valida teise linna) |
| `POST /api/payments?cityId=` | liige | `{amountCents, reference?}` — teata maksest samale linnale, mille makse andmeid näidati |
| `GET /api/me/payments?status=PENDING` | liige | oma maksed staatuse järgi (`PENDING` / `CONFIRMED` / `REJECTED`) |
| `GET /api/events` | liige | kõigi linnade avaldatud üritused alates tänasest koos linnaga (`cityId`, `cityName`), varasemad avaldatud, kus liige osaleb, ja tema 10 viimast suletud üritust; oma tasu, `nextFee`, registreerimise olek, `signedUp`, `charged` |
| `POST /api/events/{id}/signup` | liige (ainult parooliga sessioon) | registreeru; tasu tema taseme ja tänase hinnaperioodi järgi, saldole läheb see tasude võtmisel (tühistamise endpointi pole) |
| `GET/POST /api/admin/products?cityId=`, `PUT /{id}` | admin | linna toodete ja hindade haldus |
| `POST /api/admin/stock/deliveries?cityId=` | admin | tarne sisestamine (toode, kogus, ühiku hind) |
| `POST /api/admin/stock/stocktake?cityId=` | admin | loetud kogused → parandused |
| `POST /api/admin/stock/write-offs?cityId=` | admin | katki / aegunud |
| `GET/PUT /api/admin/organisation?cityId=` | admin | `{name, iban, version}` — linna saaja nimi ja IBAN maksete ja arvete jaoks |
| `GET /api/admin/payments?cityId=&status=PENDING` | admin | linna kinnitamist ootavad maksed |
| `POST /api/admin/payments/{id}/confirm`, `/reject` | admin | otsusta makse üle; kinnitamisel valikuline `{receiptDate}` = päev, mil raha laekus (vaikimisi täna) |
| `POST /api/admin/payments?cityId=` | admin | `{memberId, amountCents, reference, receiptDate?}` → makse sellele linnale kohe `CONFIRMED` |
| `GET/POST/PUT /api/admin/members?cityId=` | admin | liikmed ja rollid; `balanceCents` valitud linnas; laekuri andmed objektis `treasurer` (puudub = ei muutu; lugemiseks `MEMBERS` õigus); e-post võib puududa: siis ei teki PIN-i ega kutset (B56) |
| `GET /api/admin/members/{id}/purchases?cityId=` | admin | liikme ostud, uuemad ees (tagasivõtmine: `POST /api/purchases/{id}/undo`) |
| `POST /api/admin/members/{id}/pin` | admin | määra või lähtesta liikme PIN |
| `POST /api/admin/members/{id}/invite` | admin | saada uus parooli määramise link (vanad tühistatakse) |
| `GET /api/admin/devices?cityId=` | admin | linna usaldatud seadmed |
| `POST /api/admin/devices?cityId=` | admin (parool) | `{name}` → registreeri **see** seade selle linna tahvliks, paneb küpsise `REVKASSA_DEVICE` |
| `POST /api/admin/devices/{id}/revoke` | admin | tühista seade |
| `POST /api/admin/members/{id}/adjustments?cityId=` | admin | valitud linna saldo käsitsi parandus märkusega |
| `GET /api/admin/dues?cityId=&date=2027-01-01` | admin | liikmemaksude nimekiri: summa, tekst, 0 € puhul põhjus, kas kuul on juba lisatud (B61) |
| `POST /api/admin/dues?cityId=` | admin | `{date, rows:[{memberId, amountCents}], repeatConfirmed}` → nõuded; nimekiri muutunud 409 (173), kuu juba lisatud 409 (174) |
| `GET`/`PUT /api/admin/dues/settings?cityId=` | admin | `{duesCents, clubDuesCents, version}` — linna kaks summat |
| `GET /api/admin/fees/charges?cityId=&month=2026-10` | admin | vanad automaatsed kuutasud selles linnas, `months` = kõik kuud; ilma kuuta viimane |
| `POST /api/admin/fees/charges/{id}/waive` | admin | `{note}` → kompenseeriv rida |
| `GET /api/admin/reparts/preview?cityId=&amountCents=&description=&date=` | admin | reparti nimekiri elukoha järgi (B62): `batchId`, tähtaeg, read `{memberId, sharePercent, amountCents, description}`, `withoutResidenceCount`; midagi ei salvestata |
| `POST /api/admin/reparts?cityId=` | admin | `{batchId, date, rows:[{memberId, amountCents, description}]}` → nõuded nii, nagu laekur nimekirja jättis, kõik või mitte midagi; sama `batchId` teist korda 409 (182) |
| `DELETE /api/admin/reparts/{batchId}?cityId=` | admin | võtab kogu reparti tagasi → `{deletedCount, totalCents}` |
| `GET /api/admin/claims?view=&cityId=&memberId=&month=&status=&source=&search=&sort=&descending=&page=` | admin | nõuded, 50 lehel; `view`: `ALL` \| `OPEN` (jääk > 0, väljaarvatuteta) \| `SETTLED`; jääk, staatus ja tasumise kuupäev koos baariga, baari oste nimekirjas pole; ilma `cityId`-ta kõik linnad (B58) |
| `POST /api/admin/claims?cityId=` | admin | `{claims:[{memberId, amountCents, description, claimDate, dueDate?, source?, transactionType?, note?}]}` — kuni 200, kõik või mitte midagi |
| `PUT /api/admin/claims/{id}`, `DELETE …?version=` | admin | kogu nõue koos `cityId` ja `version`-iga (vananenud → 409); teise linna viimine vajab õigust mõlemas |
| `GET /api/admin/receipts?…&unknownPayerOnly=` | admin | laekumised samade filtritega (ilma `view`-ta); kasutamata osa ja staatus koos baariga |
| `POST /api/admin/receipts?cityId=`, `PUT/DELETE /api/admin/receipts/{id}` | admin | nagu nõuded; `memberId` võib puududa (maksja teadmata), `source` on aktiivne allikas nimekirjast, `note` laekuri kommentaar |
| `GET/POST /api/admin/receipt-sources`, `PUT …/{id}` | admin | laekumise allikad `{name, reportGroup, active}`, ühised kõigile linnadele; kasutatud allika nime ei saa muuta |
| `GET /api/admin/debts?cityId=` | admin | võlgade ülevaade (B59): päise arvud, `ibans`, `members` (tegevkonvent alati, teised saldo või lahtise nõudega); väljaarvatud ja surnud ainult arvudes `formerDebtorCount`, `formerDebtCents`; `owedCents` + = võlg; ilma `cityId`-ta liikme linnad kokku |
| `GET /api/admin/debts/{memberId}?cityId=` | admin | `{member, claims, barMonths}` — lahtised nõuded ja tasumata baar kuude kaupa; mujalt linnast liige → 404 |
| `PUT /api/admin/debts/{memberId}/comment?cityId=` | admin | `{agreement, comment, version}` — laekuri kokkulepe ja kommentaar, ühised kõigile linnadele (vananenud → 409) |
| `GET /api/admin/monthly-income?month=&source=&cityId=&withoutBar=` | admin | igakuised tulud (B60): `months`, `totals`, `claimNames`, `recentMonths` (20), `sources`, `claims`, eraldi `barCashCents`; `source`: `SWED_TARTU` \| `SWED_TALLINN` \| `OTHER`; kuuta = uusim kuu; `withoutBar=true` = tabeli arvutus; ilma `cityId`-ta kõik linnad |
| `GET /api/admin/import` | `ADMIN` | kas laekuri tabel on imporditud, millal, kes, mitu rida (B65) |
| `POST /api/admin/import/preview` | `ADMIN` | multipart `file` (.xlsx, 5 MB) → `fileHash`, `members` (linn, selle põhjus, konto), `problems`, `duplicates`, `differences`; midagi ei salvestata |
| `POST /api/admin/import` | `ADMIN` | multipart `file` + `request` `{fileHash, members:[{registerName, cityId, memberId?}]}` (ainult muudetud liikmed) → kõik ühes transaktsioonis, üks kord |
| `GET /api/admin/import/checks` | `ADMIN` | 50 viimast võrdlust tabeliga: aeg, kes, erinevuste arvud (B66) |
| `POST /api/admin/import/checks` | `ADMIN` | multipart `file` → `onlyInSheet`, `onlyInApp`, `changed`, `reorderedMembers`, `balances`, `months`, `barMonths`, `summary`; salvestab ainult arvud |
| `POST /api/admin/import/take-over` | `ADMIN` | multipart `file` + `request` `{fileHash, rows:[{kind, row?, id?, version?, cityId?}]}`: ainult `row` = lisa, ainult `id` = kustuta, mõlemad = muuda; vastus on uus võrdlus; rida vahepeal muutunud 409 (181) |
| `POST /api/admin/import/end-parallel-use` | `ADMIN` | lõpetab võrdlemise, tagasi võtta ei saa |
| `GET /api/admin/import/bar-months?month=2026-12` | `ADMIN` | baari kuusummad liikme kaupa, linnad kokku |
| `GET /api/admin/invoices/candidates?cityId=` | admin | linna negatiivse saldoga liikmed, e-post, viimane arve |
| `GET /api/admin/invoices/preview?cityId=&memberId=` | admin | kirja pealkiri ja sisu nagu see saadetaks |
| `POST /api/admin/invoices?cityId=` | admin | `{memberIds:[...]}` → saadab, tulemus liikme kaupa |
| `GET /api/admin/invoices?cityId=&memberId=&page=` | admin | linna arved (kõik või ühe liikme), uuemad ees, 20 lehel |
| `POST /api/admin/invoices/{id}/resend` | admin | ebaõnnestunud kirja uus katse |
| `GET/POST/PUT /api/admin/levels` | admin | liikmetasemed, muudab `MEMBERS` muutmisõigus (B65) (nimi, järjekord, aktiivne, `treasurer: {paysDues, repartPercent}`) |
| `DELETE /api/admin/levels/{id}` | admin | kustuta kasutamata tase (kasutusel olev → ainult kasutusest maha) |
| `GET/POST/PUT /api/admin/cities` | admin | linnad (nimi, aktiivne; ei kustutata, vähemalt üks aktiivne); liikme vormis `homeCityId` (B51) |
| `GET/POST /api/admin/roles` | admin | rollid: `{name, cityId?, permissions:[{page, level: VIEW\|EDIT}]}` (`cityId` puudub = kõik linnad), vastuses ka `memberCount` ja `version` (B54) |
| `PUT/DELETE /api/admin/roles/{id}` | admin | asendab kogu rolli (`version` kaasa) / kustutab, ka kasutuses rolli: liikmed kaotavad selle |
| `PUT /api/admin/members/{id}/roles?cityId=` | admin | `{roleIds:[...]}` — liikme kõik rollid; liikme vastustes `roles: [{roleId, name}]` |
| `GET/POST /api/admin/events?cityId=` | admin | linna ürituste nimekiri / loomine selles linnas (üritus jääb sinna) |
| `GET/PUT /api/admin/events/{id}` | admin | ürituse detail tasude, osalejate ja eelarve kokkuvõttega / muutmine (k.a `signupOpen`) |
| `POST /api/admin/events/{id}/publish`, `/unpublish` | admin | avalda liikmetele / tagasi mustandiks (kui keegi ei osale) |
| `POST /api/admin/events/{id}/charge` | admin | "Võta tasud": kõigilt veel võtmata aktiivsetelt osalejatelt |
| `POST /api/admin/events/{id}/close`, `/cancel` | admin | sulge (võtab järelejäänud tasud), või tühista ja tagasta võetud tasud |
| `PUT /api/admin/events/{id}/fees` | admin | `{periods:[{validFrom, fees:[{levelId, amountCents}]}], version}` — asendab kogu tasutabeli (hinnaperioodid; puuduv tase = 0) |
| `POST /api/admin/events/{id}/participants` | admin | `{memberIds:[...]}` → lisab osalejad tasuga (saldot veel ei muuda); vastus `{event, skipped:[{memberId, reason}]}` |
| `PUT /api/admin/events/{id}/participants/{memberId}/fee` | admin | `{feeCents, note}` — muuda osaleja tasu (pärast võtmist kirjutab vahe) |
| `DELETE /api/admin/events/{id}/participants/{memberId}` | admin | eemalda, tagastab tasu, kui see oli võetud |
| `GET/POST/PUT/DELETE /api/admin/events/{id}/budget-lines` | admin | eelarveread; iga vastus on terve eelarve (kategooriad, `plannedResultCents`, `actualResultCents`, `missingActualCount`); tühistatud üritusel ainult lugemine |
| `GET /api/admin/assistant/status` | admin | `{enabled}` |
| `POST /api/admin/events/{id}/assistant` | admin | `{kind: BUDGET\|QUANTITIES\|RECIPE\|QUESTION, question}` → `{answer, suggestedLines, structured, remainingToday}`; 20 päringut admini kohta päevas |
| `GET /api/admin/dashboard?cityId=` | admin | linna ülevaate näitajad (võlad, kinnitamata maksed, ladu, enim müüdud, tulevad üritused ja viimased ostud) |
| `GET /api/admin/reports/sales?cityId=&from=&to=` | admin | müüdud tükid, tulu, ostuhind ja marginaal toote (ja kuu) kaupa kuupäevade vahemikus (Tallinna aeg, mõlemad kaasa arvatud; mõlemad valikulised) |
| `GET /api/admin/logs?from=&to=&cityId=&actorId=&category=&search=&page=` | admin | tegevuste logi, uuemad ees, 50 lehel: aeg, tegija, sisselogimise viis, kategooria, tegevus, sihtmärk, üksikasjad (eesti keeles) |
| `GET /api/valve?cityId=` | liige selle linna valve tasemel või admin (ka PIN) | linna tooted oodatud laoseisuga, linna kassa jääk ja 10 viimast valve kannet |
| `POST /api/valve/reports?cityId=` | sama | `{note?, stockLines?:[{productId, countedQty}], cashCountedCents?}` — loendused rakenduvad kohe (inventuur, kassa loendus) |
| `GET /api/valve/reports?cityId=&page=`, `GET /api/valve/reports/{id}?cityId=` | sama | varasemad valved, 30 lehel, ja üks kanne: `{report, lines:[{productId, name, expectedQty, countedQty, difference}]}` nii, nagu see tol päeval oli (B67) |
| `POST /api/valve/session?cityId=`, `DELETE` | sama / iga liige | PIN-sessioon 30 min valve lehel / tagasi 1 min |
| `GET/PUT /api/admin/valve/levels?cityId=` | admin | `{levelIds:[...]}` — tasemed, kelle liikmed selles linnas valvavad |
| `GET /api/admin/valve/reports?cityId=&page=` | admin | linna valve kanded, uuemad ees, 30 lehel; `GET …/reports/{id}` üks kanne toodete kaupa |
| `GET /api/admin/image-library?search=&page=` | admin | pildikogu nime järgi, 48 lehel; otsing täpitähtedest ja suurtähtedest sõltumata |
| `POST /api/admin/image-library` | admin | multipart `file` (+ valikuline `name`) → pilt kogusse (servad maha, 480 px, eelvaade 160 px) |
| `PUT/DELETE /api/admin/image-library/{id}` | admin | `{name}` / kustuta (tooted jäävad oma koopiaga) |
| `GET /api/admin/image-library/{id}/image`, `/thumbnail` | admin | pilt / eelvaade |
| `PUT /api/admin/products/{id}/image/from-library/{libraryImageId}` | admin | kopeeri kogust pilt tootele |

### Õigused (B55)
Tabelis tähendab "admin" `ADMIN`-it või rolli, millel on lehe õigus päringu linnas: `GET` vajab `VIEW`-d, kõik muu `EDIT`-it.
Puuduv õigus → 403 koodiga 167; ilma ühegi õiguseta (ka PIN-iga) → 403 koodiga 118. `cityId` puudub → esimene aktiivne linn.

| Leht | Otspunktid (`/api/admin/...`) |
|---|---|
| `DASHBOARD` | `dashboard` |
| `PAYMENTS` | `payments`, `GET organisation` |
| `CASH` / `INVOICES` / `FEES` / `REPORTS` / `VALVE` / `DEVICES` | `cash` / `invoices` / `fees`, `dues` / `reports` / `valve` / `devices` |
| `CLAIMS` | `claims` (ilma `cityId`-ta ainult kõigi linnade rollile) |
| `RECEIPTS` | `receipts` (sama), `receipt-sources`, ühine kõigile linnadele |
| `DEBTS` | `debts` (ilma `cityId`-ta ainult kõigi linnade rollile) |
| `MONTHLY_INCOME` | `monthly-income` (ilma `cityId`-ta ainult kõigi linnade rollile) |
| `PRODUCTS` | `products` (`GET` ka `DELIVERY` ja `STOCKTAKE`) |
| `DELIVERY` / `STOCKTAKE` | `stock/deliveries` / `stock/stocktake`, `stock/write-offs` |
| `IMAGE_LIBRARY` | `image-library`, ühine kõigile linnadele (`GET` ka `PRODUCTS`) |
| `EVENTS` | `events` koos osalejate, eelarve ja abilisega |
| `MEMBERS` | `members` ja `levels`, ühised kõigile linnadele (nimekirja `GET` ka `PAYMENTS`, `EVENTS`, `LOGS`, `CLAIMS`, `RECEIPTS`: liikme valik) |
| `LOGS` | `logs` (ilma `cityId`-ta ainult kõigi linnade rollile) |
| iga leht | `GET cities`; `GET levels` lehtedele `MEMBERS`, `FEES`, `EVENTS`, `VALVE` |
| ainult `ADMIN` | `roles`, `members/{id}/roles`, linnade muutmine, `import`, `PUT organisation` (IBAN), `ADMIN`-i või rolliga liikme andmete, PIN-i ja kutse muutmine, `ADMIN` rolli andmine |

Uus admini otspunkt vajab `@RequiresPermission` või `@AdminOnly` märgist ja linnaga kirje id tee sees rida `AdminRecordCities`-is.
Frontend peidab sama tabeli järgi menüü lehed ja muutmise nupud (`utils/adminRights.js`); otsustab alati server.

## Vaated

Liige: Sisselogimine (usaldatud seadmes PIN-i klahvistik, mujal e-post + parool, "Unustasid
parooli?") · Parooli määramine (lingilt) · Ostmine (lemmikud ees, siis ülejäänud) · Ostuvaate kohandamine ·
Tellimus · Ost tehtud (tagasivõtmisega) · Üritused (eelseisvad, registreerumine) · Minu konto
(saldo, ajalugu, maksest teatamine, PIN-i ja parooli muutmine). Telefoni tabiriba: Osta · Üritused · Konto · Logi välja.
Admin: (sama parooliga sisselogimine) · Ülevaade (madal/negatiivne laoseis, ootel
maksed, suurimad võlglased) · Tooted ja ladu · Tarne sisestamine · Inventuur · Kinnitamist
ootavad maksed · Liikmed (k.a e-post, kutse uuesti saatmine) · Seadmed (registreeri see
tahvel, tühista) · Linnad (lisa, nimi, aktiivne; linnavalik on menüü ülaosas) · Rollid (nimi, linn, õigused lehtede kaupa; liikmele annab liikme vaade) · Liikmemaks (nimekiri, lisamine nõueteks,
summad, vanad kuutasud ja nende tühistamine) · Arved (vali liikmed, eelvaade, saada) · Liikmetasemed (liikmete
vaates) · Üritused (nimekiri, detail osalejate, tasude ja eelarvega, AI abilise paneel).

## Verstapostid

1. **Alus** — andmebaasi skriptid (kogu skeem), vead, turvalisus + sisselogimine (PIN
   usaldatud seadmes, parool mujal), seadmete registreerimine, e-kirjade saatmine ja parooli
   lingid, esimene admin, Vue router ja paigutus, API kliendi seaded.
2. **Tooted ja ladu** — admini toodete CRUD, tarned, laopearaamat, inventuur, mahakandmised.
3. **Ostmine** — ostuvaade isiklike lemmikutega, ostuteenus (saldo + ladu ühes transaktsioonis), tagasivõtmine.
4. **Konto ja maksed** — liikme ajalugu, maksest teatamine, admini kinnitamine/tagasilükkamine, parandused.
5. **Admini ülevaade** — ülevaateleht, liikmete haldus, lihtsad aruanded (müük toote/kuu kaupa).
6. **Tasud ja arved** — liikmemaks ja kuine tasutöö (B61-st lisab laekur), tühistamised, arvete saatmine ja vaade.
7. **Üritused** — liikmetasemed, üritused tasemepõhiste tasudega, osalejad, eelarve.
8. **AI abiline** (valikuline) — ürituse eelarve/retseptide abiline lüliti taga.
9. **Väljalase** — frontend jar-faili, teenusena käivitamine, andmebaasi varukoopiad, SMTP ja AI võtmed.

## Lahtised küsimused

Laekuri tabel (B56–B66, F60–F69; reeglid ja otsused: [LAEKURI-TABEL.md](LAEKURI-TABEL.md)):
1. **Paralleelse kasutuse lõpp:** tabel ja rakendus on esialgu korraga kasutusel (B66), lõppkuupäev otsustatakse siis, kui
   numbrid klapivad. Ei takista ühtegi taski.
