# RevKassa — frontendi taskid

Vue 3 + Vite kaustas `frontend/`. Vaated järgivad "RevKassa Mockups" lõuendit ([ekraanide register](mockupid/loudend.md)); API kuju tuleb
failist [PLAN.md](PLAN.md), backendi töö failist [BACKEND-TASKS.md](BACKEND-TASKS.md) (`B..` allpool).
Suurus: S ≈ tunnid, M ≈ päev, L ≈ paar päeva.

Detailne task (taskifail kaustas `docs/tasks/frontend/`) tehakse skilliga `skill-loo-frontend-task`,
juhendamine skilliga `skill-rain-ai-frontend`.

Põhireeglid (vt [frontendi struktuur](frontend/projekti-struktuur.md) ja
[Vue komponent](frontend/vue-komponendi-struktuur.md)):
- Options API ühtse järjekorraga; API kutsed ainult `src/api-services/` kaudu (axios),
  `.then()/.catch()/.finally()` muster, esmased andmed `beforeMount`-is.
- Vaated on `src/views/` all, admini omad eesliitega `Admin`; korduvad osad
  `components/common|forms|modals|tables/`; menüüd `navigation/` all.
- Jagatud olek props/emits ja `sessionStorage` abil (`utils/session.js`, `utils/basket.js`).
  Pinia't, composable'eid ega UI raamistikku pole.
- Liikme vaated on **mobile-first** (põhi-CSS ~390px), tahvli paigutus alates `min-width: 1024px`
  11" baaritahvlile (1920×1200 → ~1280×800 CSS px, landscape; vt "Member app — tablet"
  mockup). Admini vaated on desktop-first ja peavad telefonis toimima.
- Raha tuleb täisarvuliste sentidena; vorminda ainult `formatEuro()` abil (`27,40 €`).
- **Kogu UI tekst on eesti keeles**, kirjutatud otse komponentidesse (`<html lang="et">`, i18n
  teeki pole). Kuupäevad ühe `formatDate()` abil (`16.10.2026`, `16. okt`). Mockupid näitavad sõnastust.
- Veateade tuleb kujul `{ message, errorCode }`. `message` on inglise keeles (arendajale); kasutajale
  näidatakse eestikeelset teksti `errorCode` järgi failist `src/utils/errorMessages.js` (tundmatu kood →
  üldine "Midagi läks valesti. Proovi uuesti.").
- Valmis, kui: `npm run build` (ja `utils/` muutmisel `npm test`) läbib ning vaade on läbi
  proovitud 390px laiusel, liikme vaated ka 1280×800 juures, admini vaated laua laiusel,
  töötava backendi vastu.

## Verstapost 1 — Alus

- [x] **F01 · Puhas alus ja välimus** (S)
  Eemalda Vite'i demo (`HelloWorld.vue`, demo-pildid). Loo kaustad `views/`,
  `components/common|forms|modals|tables/`, `navigation/`, `api-services/`, `utils/`, `router/`.
  Globaalne CSS (`src/assets/main.css`) Revelia identiteedi järgi: ainult tume teema, roheline-must-valge
  (taust `#0B0D0C`, pinnad `#141917`/`#1C2320`, nupud `#0F7A3E`, roheline tekst `#4CC27A`, võlg `#FF8A7A`,
  kuld `#C9A24A` ainult pisidetailides), Barlow + Barlow Condensed rakendusega kaasas (`@fontsource`, mitte
  Google Fonts), puutealad vähemalt 44px, fookuse stiilid. Vapp ja sirkel kaustas `src/assets/brand/`; vappi
  näidatakse alati originaalvärvides (`components/common/BrandCrest.vue`). Lisa Vitest (`npm test`)
  `utils/` funktsioonide jaoks.
  Valmis, kui: tühi rakendus ehitub ja näitab põhistiile 390px juures.

- [x] **F02 · axios ja abifunktsioonid** (S)
  Lisa `axios` ja `vue-router`. `main.js`: axios'e response interceptor — 401 → sessioon
  aegunud, suuna `NavigationService` kaudu avalehele `/` (CSRF päis `X-XSRF-TOKEN` tuleb
  axios'elt automaatselt `XSRF-TOKEN` küpsisest). `utils/format.js`: `formatEuro(cents)`
  (`et-EE`, `€`, negatiivsel miinusmärk) ja `formatDate()`.
  Valmis, kui: ühiktestid katavad vormindamise.
  Tehtud: `formatEuro(2740)` → `27,40 €` (tühik € ees on murdumatu, miinus on `−`);
  `formatDate(value, style)` Tallinna ajas: `'date'` → `16.10.2026`, `'short'` → `16. okt`,
  `'dateTime'` → `16.10.2026 19:30`; ainult kuupäev (`2026-10-16`) ei nihku kunagi naaberpäevale.
  401 korral tühjendab interceptor praegu `sessionStorage`'i ise; F03 asendab selle `logout()`-iga.
  Router'is on seni ainult `/` (ajutine `LoginView.vue`, mille F04/F06 ehitavad).

- [x] **F03 · Router, sessioon ja navigatsioon** (M) — vajab B04
  Route'id: `/` sisselogimine (PIN või parool, F04/F06), `/set-password`, `/forgot-password`,
  `/buy`, `/buy/customise`, `/order`, `/done`, `/account`, `/admin/...`,
  `meta: { member: true }` / `meta: { admin: true }`.
  `utils/session.js` hoiab `GET /api/me` vastust (k.a `loginMethod`) `sessionStorage`'is.
  Guard'id: liikme route'id vajavad sessiooni, `/admin/**` parooliga sessiooni ja rolli `ADMIN`
  (PIN-sessioonis → teade "Admini lehtedele logi sisse parooliga"). `navigation/MemberNavigation.vue`
  (päis nime + saldoga, alumine tabiriba Osta · Konto · Logi välja);
  `navigation/AdminNavigation.vue` (laual ülemenüü, telefonis alumised tabid, "Logi välja").
  `App.vue` valib navigatsiooni route'i `meta` järgi.
  **Üks väljalogimise funktsioon** `utils/session.js`-is (`logout()`), mida kasutavad kõik
  väljapääsud — "Logi välja", "Valmis, logi mind välja" (`/done`), tegevusetuse taimer (F05) ja
  401 interceptor (F02): kutsub `POST /api/auth/logout` ja **`.finally()`-s** (ka siis, kui päring
  ebaõnnestub, nt võrguviga) tühjendab `sessionStorage`'i täielikult (`sessionStorage.clear()`:
  liikme info **ja** ostukorv), peatab tegevusetuse taimeri ning suunab avalehele `/`
  (`router.replace`, et "tagasi" nupp ei viiks eelmise liikme vaatesse). Küpsiseid frontend ise ei
  puuduta: `JSESSIONID` ja `XSRF-TOKEN` kustutab server, `REVKASSA_DEVICE` jääb alles.
  `localStorage`'isse ei panda midagi liikme või ostuga seotut; PIN-i ega parooli ei salvestata kuhugi.
  Valmis, kui: guard'id suunavad õigesti ja mõlemad navigatsioonid töötavad mõlemal laiusel; pärast
  väljalogimist (ka ebaõnnestunud logout-päringu korral) on `sessionStorage` tühi, päises pole eelmise
  liikme nime ega saldot ja "tagasi" nupp ei näita eelmise liikme lehti.
  Tehtud: route'id ka `/events` ja kõigile admini vaadetele (loudend.md registri järgi); veel ehitamata vaated
  näitavad `components/common/PagePlaceholder.vue` kaudu, mis task need lisab. Guard loeb ainult `sessionStorage`'it:
  sessiooniga `/` → `/buy` (parooliga admin → `/admin`); liige `/admin/**` → `/buy`; PIN-iga admin → `/buy` +
  teade "Admini lehtedele logi sisse parooliga." (`setNotice`/`takeNotice`). Päis loeb sessiooni uuesti igal
  route'i vahetusel ja sündmusel `revkassa-session-changed` (`saveSession` saadab selle), nii et saldo uueneb kohe.
  Telefoni admini tabid nagu AdminMobile mockupil (Ülevaade · Maksed · Ladu · Liikmed · Tasud · Üritused), laual
  kõik 11. Väljalogimise järel jääb `sessionStorage`'isse ainult vue-routeri enda `vue-router:scroll` (kerimisasendid,
  liikme andmeid pole). F05 lisab `logout()`-i taimeri peatamise.
  Lisatud (30.11): liikme menüüs tab "Admin" (→ `/admin`) ainult parooliga sisse loginud adminile; admini päises
  link "Osta" (→ `/buy`). Sisseloginu `/` → alati `/buy` (ka admin, F06 järgi).

- [x] **F04 · Avaleht ja PIN-i klahvistik** (M) — vajab B04, B05, B35
  `LoginView.vue` (`/`) küsib `GET /api/auth/device`: usaldatud seadmes näitab PIN-i
  klahvistikku (komponent `PinPad.vue`) ja väikest linki "Logi sisse parooliga", muidu ainult
  parooli vormi (F06). PIN-i klahvistik: kuus täppi, 3×4 klahvistik (C, 0, ⌫), automaatne saatmine 6. numbri järel,
  vale PIN-i teade ("Veel N katset enne lukustust"), lukustuse teade loenduriga (429 + `Retry-After`;
  klahvistik keelatud, näitab ka järgmise lukustuse pikkust), töötavad ka klaviatuuri numbrid.
  Õnnestumine → `/buy`.
  Valmis, kui: backendi vastu testitud, k.a lukustus.
  Tehtud: `components/forms/PinPad.vue` (täpid, klahvid, klaviatuur: numbrid, Backspace, Escape/Delete tühjendab;
  sõnumid tulevad vanemalt `<slot>`-iga täppide ja klahvide vahele; 6. numbri järel `event-pin-entered` ja täpid
  tühjenevad kohe). `utils/errorMessages.js` (kõik `Error` koodid eesti keeles, `getErrorMessageFor(error)` ka
  võrguvea jaoks) ja `utils/lockout.js` (katsete, loenduri ja järgmise lukustuse tekstid) koos testidega.
  Lukustuse kestuse ja järgmise taseme otsustab server; leht näitab ainult loendurit (`Retry-After`). Pärast lehe
  uuesti laadimist on klahvistik lahti, aga server vastab ka õigele PIN-ile 429 ja loendur ilmub uuesti.
  Seadme tühistamisel (116) lülitub vaade parooli vormile. Parooli vorm ise on F06 (praegu kohatäide).

- [x] **F05 · Tegevusetuse väljalogimine** (S) — pärast F03
  `utils/idleLogout.js` (`start(ms, onExpire)`, `stop()`), käivitatakse `App.vue`-st: lähtestub
  puudutuse/klahvi/kerimise peale; aegumisel kutsub F03 `logout()`-i (tühjendab `sessionStorage`'i —
  sessioon + ostukorv — ja naaseb avalehele `/`); aeg sõltub `loginMethod`-ist: PIN **1 min**,
  parool **30 min**. Serveri 401 teeb sama.
  Valmis, kui: ühiktest võltstaimeritega; käsitsi kontroll, et ostukorv tühjeneb.
  Tehtud: `idleLogout.start(ms, onExpire, onActivity)` — kolmas parameeter on valikuline. `App.vue` käivitab taimeri
  sessiooni olemasolul (aeg `idleMinutesFor(session)`, `utils/session.js`) ja kasutab `onActivity`-t **keep-alive**'iks:
  tegevuse ajal `GET /api/me` kõige rohkem iga 1/3 aegumisaja järel (PIN: 20 s), sest server näeb ainult päringuid,
  mitte puudutusi — muidu aeguks 1-min PIN-sessioon serveris, kui liige alles valib tooteid. See värskendab ka päise
  saldot. Une/taustal oleku järel kontrollitakse aega `visibilitychange` peale. `logout()` peatab taimeri.
  Läbi proovitud: 90 s tegevust → sessioon elus; seejärel 1 min jõudeolekut → PIN-klahvistik, `sessionStorage` tühi.

- [x] **F06 · Parooliga sisselogimine** (S) — vajab B04, B05
  `LoginView.vue` parooli vorm (komponent `PasswordLoginForm.vue`): e-post, parool, veateade,
  lukustuse teade (429), link "Unustasid parooli?". Õnnestumine → `/buy` (admin samuti; admini
  menüüsse pääseb päisest). Telefonis ja arvutis on see ainus sisselogimise viis.
  Tehtud: `PasswordLoginForm.vue` teeb päringu ise ja annab sessiooni `event-logged-in`-iga `LoginView`-le (sama
  `completeLogin` kui PIN-il). Lukustuse kast on ühine komponent `components/common/LockoutNotice.vue` (ka PIN-il).
  Vale parooli korral tühjeneb parooliväli; usaldatud tahvlis on ka link tagasi PIN-i juurde.

- [x] **F30 · Parooli määramine ja unustatud parool** (S) — vajab B36
  Paroolireeglid (sama mis backendis `PasswordRules`): vähemalt 10 märki (kuni 72 baiti), suur- ja väiketäht, erimärk; sama märk ega järjestikune täht/number (`aaa`, `abc`, `123`, `321`) ei tohi olla kolm korda järjest. Kontrolli neid juba
  sisestamisel (`utils/passwordRules.js`, kasutab ka F32) ja näita nimekirjana, mis on täidetud.
  `SetPasswordView.vue` (`/set-password?token=`): uus parool kaks korda (paroolireeglid, kattuvad),
  õnnestumisel "Parool määratud" + nupp "Logi sisse"; aegunud/kasutatud link → "Link on aegunud
  või juba kasutatud. Küsi uus link." lingiga `/forgot-password`. `ForgotPasswordView.vue`:
  e-post → alati "Kui see e-post on meil olemas, saatsime sellele lingi."
  Veakoodid eesti keelde: 121 (link aegunud või kasutatud), 122 (429: liiga palju päringuid, proovi
  hiljem), 103 `fieldErrors.password` (rikutud paroolireegel). Admini "Saada kutse uuesti": 123 (e-kirja
  ei õnnestunud saata, proovi uuesti).
  Valmis, kui: töötab 390px juures ja logiva saatjaga (link võetakse backendi logist).
  Tehtud: `utils/passwordRules.js` (+ testid, samad reeglid mis backendis; 72 baidi reegel ilmub ainult rikkumisel),
  `components/forms/PasswordRulesList.vue` (elav nimekiri, F32 kasutab), `components/common/AuthPage.vue` (vapp + veerg).
  Token jääb aadressiribale meelega: telefonibrauser laeb vahelehe rakenduste vahetamisel uuesti ja link peab siis
  ikka töötama. Puuduv token → kohe "Link ei kehti"; aegunud/kasutatud selgub salvestamisel (121), sest serveril
  pole (ega peagi olema) tokeni kontrolli endpointi. Kutse kirja nime ("Tere, Rasmus!") leht ei näita samal põhjusel.

- [x] **F31 · Admin: seadmed** (S) — vajab B38
  Admini menüüpunkt "Seadmed": nimekiri (nimi, registreeritud, viimati kasutatud, Tühistatud),
  "Tühista" kinnitusega; nupp "Registreeri see seade baaritahvliks" (nimi) — näidatakse, kui see
  seade pole veel usaldatud, selgitusega, et pärast seda saab siin PIN-iga sisse logida.
  Usaldatud olek tuleb `GET /api/auth/device`-ist. Veakoodid eesti keelde: 119 (seade on juba
  tühistatud), 120 (see seade on juba registreeritud).
  Tehtud: `AdminDevicesView`; tühistamine kahe sammuga ("Tühistada?" → Tühista). Server ei ütle, milline rida on see
  seade, seega näidatakse "See seade on usaldatud (nimi)" `GET /api/auth/device` vastusest.

## Verstapost 2 — Admin: tooted ja ladu

- [x] **F07 · Tooted** (M) — vajab B07
  Nimekiri hinna, laoseisu, staatusesildi (OK / Vähe / Loe üle / Peidetud) ja näita/peida
  lülitiga; loomise/muutmise vorm (nimi, stiil, maht, hind eurodes, ostuhind eurodes (valikuline, `costCents`,
  ainult admin), madala laoseisu piir, järjekord). Laual tabel, telefonis nimekiri → detail. Muutmisel saada tagasi laaditud `version`;
  409 (`105`) → "Keegi muutis seda toodet vahepeal, laadi uuesti". Laoseisu siin ei muudeta (tarne/inventuur).
  Tehtud: `AdminProductsView` (laual `ProductsTable` + `ProductForm` paneelis, "Uus toode" ja "Muuda"), telefonis
  sama komponendi nimekiri → uus route `/admin/products/:id` (`AdminProductView`: laoseis, tarne (F08), loendus ja
  mahakandmine (F09), muutmine, peida/näita). Olek: Korras / Vähe / Loe üle / Peidetud (`utils/products.js`).
  Euro väljad `parseEuroInput` / `centsToEuroInput` (`utils/format.js`). 409 → teade + "Laadi uuesti", mis avab vormi
  värske tootega. Laoseisu muutused ei tõsta toote `version`-it (JPQL update), seega avatud vorm jääb kehtima.

- [x] **F08 · Tarne sisestamine** (S) — vajab B08
  Laual üks rida toote kohta koguse ja valikulise ühiku hinnaga. Telefonis toote detail
  −/+ ja +6 / +20 / +24 kiirnuppudega. Näitab tulemuseks tulevat laoseisu.
  Tehtud: `AdminDeliveryView` (veerg "Pärast", kokku tk, valikuline märkus; hind ilma koguseta on viga; peidetud
  tooted nimekirja lõpus). Telefoni −/+ ja kiirnupud on `AdminProductView`-s.

- [x] **F09 · Inventuur ja mahakandmine** (S) — vajab B09
  Loetud koguse väljad elava vahega; tühjad read jäetakse vahele; mahakandmine märkusega.
  Lõplik vahe tuleb vastusest (`difference`): server arvutab selle salvestamise hetke laoseisust, nii et
  vahepeal müüdud pudelid lähevad arvesse. Veakood 125 → "Toode on loendis kaks korda".
  Tehtud: `AdminStocktakeView` (elav vahe, "N / M toodet loetud", pärast salvestamist serveri tulemus: muutunud
  read `eelmine → loetud (vahe)`). Mahakandmine ühise `WriteOffForm`-iga (laual toote valik, telefonis üks toode).

## Verstapost 3 — Ostmine (liige, mobile-first)

- [x] **F10 · Ostuvaade** (M) — vajab B07, B13
  Kõigepealt "Sinu lemmikud" ruudustik (liikme järjekorras), siis "Kõik muu"; ruudule
  vajutus lisab, koguse märk, "Viimased" vihje. Ostukorv `utils/basket.js` abil
  `sessionStorage`'is (tühjeneb väljalogimisel). Kleepuv alumine riba
  "Vaata tellimust · n tk · x €".
  Tahvel (≥1024px): 4-veeruline ruudustik ja paremal alati nähtav tellimuspaneel
  (read −/+, summa, saldo pärast, Kinnita nupp) — F11 tellimuse samm jääb seal vahele.
  Valmis, kui: töötab ühe käega 390px juures (2 veergu) ja 1280×800 juures (4 veergu + paneel).
  Tehtud: `utils/basket.js` (+ testid; korv `{ lines, requestId }`, viimane ost done-vaate jaoks), `ProductTile`,
  `OrderPanel` (tahvli paneel ja telefoni tellimuse leht, sama kinnitusloogika), `BottomBar` (telefonis tabiriba
  kohal fikseeritud). "Viimased" = laos 1–6 (mockupi järgi). Ostuvaade värskendab saldo `GET /api/me` kaudu.
  Peidetud toode (laadimisel või 126 järel) võetakse korvist välja (`keepOnly`).

- [x] **F11 · Tellimus, kinnitus, valmis, tagasivõtmine** (M) — vajab B11, B12
  Tellimuse vaade −/+ ridadega, summa, saldo pärast, külaliste vihje; alumisel ribal
  "Lisa x € minu saldole". Valmis-vaade: summa, uus saldo, Osta veel, Valmis (logib välja),
  Võta tagasi (peidetud 10 min pärast). Topeltvajutus ei saada kaks korda (nupp keelatud päringu ajal).
  `POST /api/purchases`: ostukorvile tehakse üks `requestId` (`crypto.randomUUID()`), mis saadetakse
  **sama** ka korduskatsel (võrguviga, aegunud vastus) — server ei võta raha kaks korda (200 = juba
  salvestatud); pärast õnnestunud ostu uus id. `expectedTotalCents` = summa, mida liige nägi.
  409 `127` (hinnad muutusid) → laadi tooted uuesti, näita teadet "Hinnad on muutunud" ja kinnitusakent
  uue summaga ("Kas ostad ikka? x €"); nõustumisel saada uuesti uue summaga (sama `requestId`).
  403 `126` → "Mõni toode pole enam müügil", laadi tooted uuesti. "Võta tagasi" peitmise aeg =
  vastuse `undoableUntil` (serveri aeg, mitte tahvli kell).
  Tehtud: nupu tekst mockupi järgi "Võta x € minu saldolt" ja "Tühista see ost". `undoMillisLeft` arvutab
  järelejäänud aja serveri `undoableUntil − createdAt` ja vastuse saabumisest möödunud kohaliku aja järgi (tahvli kell
  ei puutu serveri aegadega kokku). Võrguvea korral teade "Ühendus katkes…" ja korduskatse sama `requestId`-ga
  (läbi proovitud: kadunud vastus → üks ost, üks makse). Done-vaade loeb viimase ostu `sessionStorage`'ist; ilma
  selleta → `/buy`. Tühistamise järel "Ost tühistatud" ja saldo uueneb päises.

- [x] **F12 · Lemmikute kohandamine** (S) — vajab B13
  Tärn sisse/välja, liiguta üles/alla, "Valmis" salvestab `PUT /api/me/favourites` kaudu.
  Tehtud: `CustomiseView`; peidetud tooted jäävad lemmikute nimekirja alles (ei kuvata, ei kao salvestamisel).

## Verstapost 4 — Konto ja maksed

- [x] **F33 · Admin: ühingu andmed** (S) — vajab B39
  Vorm: saaja nimi ja IBAN (kuvatakse nelja kaupa grupeeritult). Vigane IBAN → 400 teade välja juures,
  409 → "Keegi muutis andmeid, laadi uuesti". Liikme makseekraan näitab neid andmeid (F14).
  Tehtud: `AdminOrganisationView`, route `/admin/organisation` (mockupis pole; menüüs "Maksed" all, link Maksete
  lehelt, sest 12. menüüpunkt laual ei mahu). IBAN grupeeritakse `formatIban` abil (ka välja lahkumisel), kontrollib
  server; väljaviga välja all. Seadistamata andmete hoiatus. IBAN-i muutmise järel teade, et adminid said kirja.

- [x] **F13 · Minu konto** (M) — vajab B14, B15
  Saldokaart ("Sinu võlg" / "Sinu ettemaks"), ootel maksed, ajalugu nupuga "Laadi veel".
  Tahvel: vasakul saldo ja maksevorm, paremal ootel maksed ja ajalugu.
  Tehtud: `AccountView` (saldo värskelt `GET /api/me`-st, ootel maksed, ajalugu 20 kaupa + "Laadi veel", sissetulek
  "+"-märgiga). Maksevorm lisandub F14-ga vasakusse veergu; seal on praegu PIN-i ja parooli muutmise nupud.

- [x] **F32 · Parooli muutmine** (S) — vajab B37
  Konto lehel nupp "Muuda parooli" → praegune parool, uus kaks korda (paroolireeglid). Õnnestumisel
  "Parool muudetud".
  Veakoodid eesti keelde: 124 (praegune parool on vale, `remainingAttempts`), 429 + 117 (liiga palju
  valesid katseid, `Retry-After`), 103 `fieldErrors.newPassword`. Liige ilma paroolita (ainult PIN)
  saab 124 — tal tuleb parool määrata "Unustasid parooli?" lingiga.
  Tehtud: `components/forms/ChangePasswordForm.vue` (paroolireeglite nimekiri, lukustus `LockoutNotice`-iga, 124 korral
  vihje ja link "Unustasid parooli?").

- [x] **F29 · PIN-i muutmine** (S) — vajab B34
  Konto lehel nupp "Muuda PIN-koodi" → vorm: praegune PIN, uus PIN, uus PIN uuesti (numbriklaviatuur,
  peidetud sisestus). Frontendis kontroll: 6 numbrit, uued kattuvad. Õnnestumisel teade
  "PIN-kood muudetud", vead backendi `message` järgi.
  Tehtud: `components/forms/ChangePinForm.vue`. Vead `errorCode` järgi eesti keeles (projekti reegel, mitte
  ingliskeelne `message`): 143/144 koos `remainingAttempts`-iga, 145, 429 → lukustus. PIN-väljad tühjendatakse iga vea järel.

- [x] **F14 · Maksa või maksa ette** (S) — vajab B15
  Pangaülekande andmed (`GET /api/payments/details`): saaja, IBAN ja selgitus kopeerimisnuppudega.
  Pärast ülekannet "Maksin": summa eurodes, valikuline viide → kinnitusteade, ilmub "Ootab kinnitust"
  alla. Tagasilükatud makse näitab admini põhjust. IBAN tuleb tühikuteta: näita neljaste gruppidena, kopeeri
  tühikuteta. Seadistamata andmed (404, kood 131) → "Makseandmed on veel seadistamata, küsi adminilt".
  Tehtud: `components/common/PaymentPanel.vue` konto lehel (tahvlis vasakus veerus): saaja, IBAN, selgitus
  kopeerimisnuppudega (`utils/clipboard.js`, http-l varuvariant), "Maksin" → teade ja uus rida "Ootab kinnitust" all.
  Viimased 3 tagasilükatud makset admini põhjusega (`GET /api/me/payments?status=REJECTED`). Kaardimakset pole.

- [x] **F15 · Admin: maksed** (S) — vajab B16
  Ootel maksete nimekiri nuppudega Kinnita / Lükka tagasi (valikuline märkus); arvu märk admini menüüs.
  "Sisesta makse": liige, summa, selgitus → salvestub kohe kinnitatuna, saldo uueneb.
  403 kood 132 (teine admin jõudis ette) → "Makse on juba otsustatud", laadi nimekiri uuesti.
  Tehtud: `AdminPaymentsView` ("Lükka tagasi" avab valikulise põhjuse välja, "Just otsustatud" nimekiri), "Sisesta
  makse" paneel (aktiivsed liikmed valikus). Märk "Maksed" juures mõlemas admini menüüs: arv laetakse iga lehevahetuse
  ja otsuse järel (`utils/events.js`), laual nurgas, et menüü ei laieneks. Link "Ühingu andmed" (F33).

- [x] **F16 · Admin: liikmed** (M) — vajab B17
  Nimekiri saldo ja staatusega (+ "Parool määramata" märk); e-post (kohustuslik) ja tasust
  vabastuse väli; liikme lisamine ("Kutse saadetud aadressile …") ja PIN-i lähtestamine näitavad
  uut PIN-i dialoogis **üks kord**; "Saada kutse uuesti"; saldo parandus (summa + kohustuslik
  põhjus); rolli/aktiivsuse muutmine; "Ostud": liikme
  ostude nimekiri, "Tühista ost" (kinnitusega) võtab ostu tagasi (vajab ka B12).
  Koodid: 133 → "See e-post on juba teisel liikmel"; 134 → "Vähemalt üks aktiivne admin peab jääma";
  105 → "Keegi muutis liiget vahepeal, laadi uuesti". Pärast PIN-i lähtestamist laadi liige uuesti (`version` muutub).
  Saldo paranduse 0-summa viga tuleb väljal `amountCentsNotZero`. Ostu read tulevad struktuurina
  (`quantity`, `name`): näita "2 × Saku Originaal".
  Tehtud: `AdminMembersView` (laual tabel: "Parool määramata" + "Saada link uuesti", liikmemaksu lüliti, "Uus PIN",
  "Ava"; telefonis nimekiri) ja detailvaade `/admin/members/:id` (`AdminMemberView`: andmed `MemberForm`-iga, saldo
  parandus, ostud "Laadi veel" ja "Tühista ost" kinnitusega, uus PIN, kutse). Laua mockupi paneelide asemel üks
  detailvaade mõlemal laiusel (nagu tooted). PIN `components/modals/NewPinModal.vue`-s üks kord. Liikmetasemete paneel
  on F22. Vead `utils/members.js` (`memberErrorFor`) kaudu.

## Verstapost 5 — Admini ülevaade

- [x] **F17 · Ülevaade** (S) — vajab B18
  Neli näitajat (avatud võlad, kinnitamiseks, vähe laos, loe üle), mis viivad oma vaadetesse;
  nimekirjad "Kontrolli laoseisu" ja "Suurimad võlad"; kaart "Enim ostetud sel kuul" (top 5, viib
  müügiaruandesse). `status` LOW → "Vähe", NEGATIVE → "Vajab inventuuri"; `active = false` võlgnikul →
  märk "endine liige". Summad tulevad positiivsete sentidena (`owedCents`).
  Tehtud: `AdminDashboardView`; read viivad toote, liikme ja ürituse detaili. Lisaks mockupi järgi kaart "Tulevad
  üritused" (`upcomingEvents`, mustandil märk "Mustand"). Ainsuse/mitmuse jaoks `plural()` (`utils/format.js`).

- [x] **F18 · Müügiaruanne** (S) — vajab B19
  Kuupäevade vahemik "Alates" / "Kuni" ja kiirvalikud: Täna, Eile, See kuu, Eelmine kuu, Aasta algusest,
  Kõik (vaikimisi "See kuu"); kiirvalik täidab kuupäevad, mida saab seejärel muuta. Tabel toote kaupa
  (müüdud tk, tulu), enim müüdud ees, all kokku. Ülevaate kaart "Enim ostetud sel kuul" viib siia.
  Veerud: Toode · Kuude kaupa (tk) (`months`, nt "okt 34 · nov 28") · Kokku (tk) · Tulu · Ostuhind · Marginaal (€ ja
  % = `marginCents / revenueCents`). Puuduv `costCents` → "—" ja vihje "Ostuhind määramata" (viib toote vormi);
  `unitsWithoutCost > 0` kokkuvõttes → "n tk ilma ostuhinnata, marginaalist välja jäetud". Müümata tooted
  (0 tk) all hallilt. "Kõik" saadab päringu ilma kuupäevadeta. Kood 142 → "Alguskuupäev on pärast lõppkuupäeva".
  Tehtud: `AdminReportsView` + `utils/dateRanges.js` (kiirvalikud Tallinna aja järgi, testidega; aktiivne kiirvalik
  tuletatakse kuupäevadest). "Kõik" korral näitab jalus serveri tegelikku vahemikku (esimene müük – täna). Kuunimed
  `formatMonth` fikseeritud tabelist: Chromium kirjutab üksiku kuu lühivormina "oktoober". Marginaali % kokkureas
  arvutatakse ainult ostuhinnaga toodete tulust. Kuupäevaväljade kuju sõltub brauseri keelest.

## Verstapost 6 — Tasud ja arved

- [x] **F20 · Admin: liikmemaksud** (S) — vajab B22, B24
  Praegune tasu taseme kaupa ja ajalugu; "Muuda tasusid" (summa eurodes taseme kohta, alates
  kuust, vaikimisi järgmine kuu). Eurod sisestatakse komaga (nt 23,40) ja saadetakse sentides.
  `upcoming` → "Alates <kuu>: <summa>". Koodid: 139 → "Möödunud kuu tasusid ei saa muuta";
  140 → "Selle kuu tasu on sellelt tasemelt juba võetud, vali järgmine kuu".
  Kuu valik → tasude nimekiri (liige, summa, Võetud/Tühistatud) kokkuvõtetega; Tühista
  kohustusliku märkusega. Menüüpunkt "Tasud".
  Märkuse välja juures vihje "Liige näeb põhjust oma saldo ajaloos". Tühistamine on lõplik (kinnitusdialoog).
  Kood 141 → "Tasu on juba tühistatud", laadi nimekiri uuesti.
  Tehtud: `AdminFeesView` (`/admin/fees`, laual menüüs "Liikmemaks", telefonis "Tasud"): taseme tasu + "Alates <kuu>",
  ajalugu kuude kaupa (`utils/fees.js`, tulevane märgiga "tulekul"), vorm kuu valikuga (jooksev kuu kuni +3, vaikimisi
  järgmine; eeltäidetud tuleva või praeguse summaga), võetud tasud viimase 3 kuu kaupa. Tühistamine: põhjus + vihje,
  siis `components/modals/ConfirmModal.vue`. Kuud `utils/dateRanges.js` (`currentMonth`, `addMonths`, Tallinna aeg).

- [x] **F21 · Admin: arvete saatmine** (M) — vajab B26
  Võlglased: nimi, võlg, e-post, viimane arve. Linnukesed, eelvalitud = 7 päeva jooksul
  arvet pole saadetud. "Eelvaade" näitab ühe liikme kirja. "Saada n arvet" (kinnitusdialoog, nupp keelatud
  saatmise ajal) → tulemus liikme kaupa (Saadetud / Ebaõnnestus + põhjus, Saada uuesti).
  Arvete ajalugu liikme detailis. Menüüpunkt "Arved".
  Valmis, kui: töötab laua ja telefoni laiusel; testitud logiva saatjaga.
  Tehtud: `AdminInvoicesView` (linnukesed, "Vali kõik"/"Tühjenda", eelvaade tekstiversioonina, kinnitusaken, tulemus
  liikme real, kokkuvõte; 131 → link ühingu andmetele). `components/tables/InvoiceList.vue` ("Saada uuesti" FAILED arvel)
  arvete lehel ja liikme detailis (`GET /api/admin/invoices?memberId=`). Lehtede vahel lingid Liikmemaks ↔ Arved.
  Muudetud (30.11): "Eelvaade" näitab vaikimisi bränditud HTML-kirja (`htmlBody`, vapp sisse põimitud) liivakastis
  `iframe`-is (`sandbox="allow-same-origin"`, skripte ei käivitata); "Tekst" näitab tekstiversiooni.

## Verstapost 7 — Üritused

- [x] **F22 · Liikmetasemed** (S) — vajab B27
  Liikmete vaates paneel "Liikmetasemed" (ümbernimetamine, järjestamine, lisamine,
  mahavõtmine; liikmete arv taseme kohta); taseme valik liikme lisamisel/muutmisel ja veerg "Tase".
  "Kustuta" ainult siis, kui `deletable`. Taseme valikus ainult aktiivsed tasemed + liikme praegune.
  Koodid: 135 → "Selle nimega tase on juba olemas"; 136 → "Tase on kasutusel, võta see kasutusest maha";
  137 → "Vähemalt üks tase peab jääma aktiivseks"; 138 → "See tase on kasutusest maha võetud".
  Tehtud: `components/forms/LevelsPanel.vue` liikmete lehel (nupp "Liikmetasemed"): nimi muutub Enteri või välja
  lahkumisega, ↑/↓ kirjutab järjekorra 1, 2, 3 … uuesti, Kasutusel/Peidetud, "Kustuta" ainult `deletable` korral.
  Veakoodide 135–138 ja 153–155 tekstid on `utils/errorMessages.js`-is taski sõnastuses.

- [x] **F23 · Ürituste nimekiri ja redaktor** (M) — vajab B28
  Menüüpunkt "Üritused": kaardid (nimi, kuupäev, staatus Mustand/Avaldatud/Suletud/Tühistatud, osalejad,
  tasudest laekuv, eelarve tulemus), vorm "Uus üritus" (nimi, kuupäev ja kellaaeg, koht, kirjeldus; luuakse
  mustandina). Detaili päises Avalda / Võta tagasi mustandiks / Sulge / Tühista (kinnitusdialoog; sulgemine ütleb, et
  järelejäänud tasud võetakse, tühistamine, et võetud tasud tagastatakse).
  Tehtud: `AdminEventsView` (kaardid, "Uus üritus" → detail), `AdminEventView` (päis, olekunupud kinnitusaknaga,
  registreerimise lüliti, "Muuda andmeid"), `components/forms/EventForm.vue`. Kuupäev+kellaaeg on klubi aeg:
  `tallinnLocalToIso` / `isoToTallinnLocal` (`utils/dateRanges.js`, talvel +02:00, suvel +03:00, testidega).
  "Võta tagasi mustandiks" on osalejatega keelatud. Detailis segmendid Osalejad · Tasud · Eelarve mõlemal laiusel.

- [x] **F24 · Tasud ja osalejad** (M) — vajab B29
  Tasude tabel: read tasemed, veerud hinnaperioodid ("Algusest", "Alates 01.12", lisa/eemalda periood; € väljad,
  salvesta; hoiatus, et juba liitunud jäävad oma tasuga). Lüliti "Registreerimine avatud" (ainult avaldatud
  üritusel). Osalejate nimekiri (nimi, tase, tasu, "ise" / "lisas admin", võetud / võtmata, Muuda tasu,
  Eemalda) ja "Lisa osalejaid": otsitav liikmete nimekiri linnukestega, mis näitab iga liikme tasu enne
  lisamist. Nupp "Võta tasud (N osalejat, X €)". Kokkuvõtted: arv, tasudest laekuv, võtmata.
  Tehtud: `components/forms/EventFeesTable.vue` (perioodi lisamine/eemaldamine, tühi = tasuta, 409 → laadi uuesti),
  `components/tables/EventParticipants.vue` (otsing, tasu tänase hinnaperioodi järgi `utils/eventFees.js`, Muuda tasu
  koos märkusega võetud tasul, Eemalda ja Võta tasud kinnitusaknaga).

- [x] **F25 · Ürituse eelarve** (M) — vajab B30
  Read kategooriate kaupa (Joogid, Snäkid, Toit, Meelelahutus, Ruum, Kaunistus, Muu)
  planeeritud/tegeliku summa väljadega; lisa rida; kokkuvõte: kulud planeeritud/tegelik,
  tasudest laekuv, tulemus (punane, kui negatiivne). "AI" märk vastu võetud ettepanekutel.
  Tehtud: `components/forms/EventBudget.vue`: summad salvestuvad välja lahkumisel, tühi tegelik = ostmata; lisaks
  tegelik tulemus ja "N real tegelik summa sisestamata". Tühistatud üritusel ainult vaatamiseks.

- [x] **F27 · Liige: üritused** (M) — vajab B33
  Liikme tab "Üritused" (telefoni tabiriba Osta · Üritused · Konto · Logi välja; tahvlil päises):
  avaldatud eelseisvad üritused kuupäeva, koha, kirjelduse ja oma tasuga (ning "alates 01.12 25 €", kui hind
  tõuseb); "Registreeru" (kui registreerimine on avatud) → kinnitusleht "Tasu X lisatakse sinu saldole, kui
  admin tasud võtab" → "Oled kirjas". Registreeritud üritustel "Oled kirjas" ja "Loobumiseks võta ühendust
  adminiga" (tühistamise nuppu pole). PIN-sessioonis (baaritahvel) "Registreeru" asemel vihje "Registreerumiseks
  logi oma seadmes sisse e-posti ja parooliga" (backend vastaks 155). Vead: 153 → "Registreerimine on suletud",
  154 → "Oled juba kirjas", 155 → sama vihje.
  Tehtud: `EventsView`: tasu ("Sinu tasu täna" / registreerunul "Sinu tasu"), hinnatõus `nextFee` järgi, kinnitus
  kaardil, PIN-sessioonis vihje nupu asemel. 153/154 järel laaditakse nimekiri uuesti.

- [x] **F28 · Üritused telefonis (admin)** (S) — koos F23–F25
  Admini ürituste vaated töötavad 390px juures: nimekiri → detail segmentidega Osalejad ·
  Tasud · Eelarve, registreerimise lüliti, osalejate lisamine/eemaldamine, eelarveread
  tegelike summadega, abilise kiirnupud. Admini mobiilne tabiriba: Ülevaade · Maksed · Ladu ·
  Liikmed · Tasud · Üritused.
  Tehtud: samad vaated 390px juures (segmendid, kaardid, tabelid kerivad oma kasti sees). Abilise kiirnupud tulevad
  F26-ga (verstapost 8).

## Verstapost 8 — AI abiline (valikuline)

- [x] **F26 · Abilise paneel** (M) — vajab B32
  Näidatakse ainult siis, kui `GET /api/admin/assistant/status` ütleb, et sees. Külgpaneel
  eelarve juures: kiirnupud (Eelarve mustand · Kui palju osta · Retsept N inimesele), vaba
  küsimus, vastuse tekst, soovitatud read igaüks nupuga "Lisa eelarvesse". Märkus, et saadetakse
  ainult ürituse andmed (k.a kirjeldus — ära kirjuta sinna nimesid) ja ettepanekuid tuleb kontrollida. Näita
  "Täna jäänud N küsimust" (`remainingToday`). Vead: 156 → "Abiline pole seadistatud", 157 → "Abiline ei vastanud",
  158 → "Tänased küsimused on otsas, proovi homme". Vastus ja ettepanekud näidatakse **ainult lihttekstina**
  (`{{ }}`, mitte kunagi `v-html`), sest need on mudeli väljund. Laadimise ja vea olekud; nupp
  keelatud küsimise ajal.
  Tehtud: `components/common/AssistantPanel.vue` eelarve kõrval (laual paremal, telefonis all), ainult kui staatus
  `enabled`. Kiirnupud saadavad trükitud teksti valikulise soovina kaasa. "Lisa eelarvesse" → rida `source: AI`
  (eelarves märk "AI"). `v-html`-i pole kogu frontendis. Arenduses Gemini võtit pole: sisselülitatud olek ja vastused
  testiti brauseris API vastuseid asendades (k.a 157, 158 ja HTML-i sisaldav vastus, mis näidati tekstina).

## Verstapost 9 — Väljalase

- [x] **F19 · Tootmise build** (S) — koos B20
  Build'i väljund ühendatud Gradle jar-iga; õige base path; kontrolli, et sügavlingid laevad
  jar-is uuesti (`/account`, `/admin/members`).
  Tehtud (koos B20-ga): Vite `base` jääb `/` (rakendus juurtees). Läbi proovitud `java -jar`-iga: sisselogimine,
  `/account`, `/admin/members`, `/admin/events/1` taaslaadimine, tundmatu route, failid ja vahemälu päised; kõik lehed
  390px juures ilma külgkerimiseta. `.table-card` sai `position: relative` (ekraanilugeja peidetud sildid ei laienda lehte).

## Verstapost 10 — Täiendused (30.11.2026)

- [x] **F41 · Ostukorvi tühjendamine** (S)
  Nupp "Tühjenda" tahvli tellimuspaneelil ja telefoni tellimuse lehel.

- [x] **F42 · Müügiaruande toodete filter** (S) — pärast F18
  Mitme valikuga rippmenüü toote nime järgi; tabel ja kokkurida arvutatakse valitud toodete järgi.

- [x] **F43 · Viimased ostud ülevaatel** (S) — vajab B41
  Ülevaates väike tabel: aeg, liige, mida osteti, summa (tühistatud märgiga, sularaha märgiga).

- [x] **F44 · Toote pilt** (M) — vajab B42
  Toote vormis pildi üleslaadimine ja eemaldamine (eelvaatega); ostuvaate ruudul pilt paremal küljel.

- [x] **F45 · Sularaha ja kassa** (M) — vajab B43
  Tellimuses valik "Võta saldolt" / "Maksan sularahas". Admini leht "Kassa" (Maksete all): jääk, read,
  väljavõtt/sissemakse/parandus märkusega.

- [x] **F46 · Kohustuslikud tasemed üritusel** (S) — vajab B44
  Ürituse vormis tasemete linnukesed "Osalemine kohustuslik"; detailis märge ja nupp "Lisa puuduvad kohustuslikud".

- [x] **F47 · 35€ klubi** (S) — vajab B45
  Liikme vormis linnuke "35€ klubi" (summa praeguse klubitasu järgi), liikmete tabelis märk; liikmemaksu lehel
  klubitasu ja selle muutmine alates kuust.

## Verstapost 11 — Logid ja valve (01.12.2026)

- [x] **F48 · Kassa oma vahelehele** (S) — tehtud F55 külgribaga
  "Kassa" admini menüüs eraldi, mitte Maksete all.

- [x] **F49 · Logid** (M) — vajab B46
  Admini leht "Logid": tabel aeg, kes (ees- ja perenimi), mida tegi, millega, üksikasjad; filtrid (periood, liige,
  kategooria, otsing); "Näita vanemaid".

- [x] **F50 · Valve** (M) — vajab B47
  Lubatud liikmetele menüüs "Valve": viimase valve märkused; õllede loendus (nagu Inventuur); kassa loendus;
  märkuste väli "Märkused viimasest valvest"; Salvesta. PIN-iga 30 min ooteaeg sellel lehel, nupp "Lõpeta valve".
  Admin: valve tasemete valik ja kannete nimekiri.

## Verstapost 12 — Riiul (01.12.2026)

Kujundus: "E · Päris pudelid riiulil", https://claude.ai/artifact/7scK2hcbh3QjgMRjDPykXn#artboard-Pudelid

- [x] **F51 · Riiul ostuvaates** (L) — vajab B48, B49
  `ProductTile` asemel toode riiulil: nupp on kogu veerg (toode, riiul, nimi, hind), `aria-label` nagu seni.
  Toode on väljalõigatud pilt või, kui pilti pole (või see ei lae), joonistatud pudel/purk etiketi värviga ja
  nimega etiketil (värvita: neutraalne hall etikett). Kõrgus konteineri järgi: 500 ml pudel kõrgem kui 330 ml purk.
  Riiuliriba iga rea all; riiuli all nimi, roheline hind, "Viimased · stiil · maht". Korvis: roheline kuma
  toote kontuuril, kogus "õlal", rohekas valgus riiulil. Tahvlis 5 rida kohta, telefonis 3 (väiksemad tooted).
  Lemmikud ees nagu seni; vajutus lisab ühe (sama käitumine ja testid).

- [x] **F52 · Toote kuju ja värv vormis** (S) — vajab B48
  Toote vormis "Kuju" (Pudel / Purk) ja "Etiketi värv" (värvivalija + tühjenda) koos väikese eelvaatega, kuidas
  toode riiulil välja näeb, kui pilti pole. Pildi üleslaadimise juures vihje: "Parim on läbipaistva taustaga
  PNG või WebP, ainult toode."

- [x] **F53 · Pildikogu leht** (M) — vajab B50
  Admini leht "Pildikogu" (menüüs "Rohkem"): otsing, pildiruudustik nimedega, "Näita veel". Mitme faili
  üleslaadimine korraga (lohista või vali), saadetakse ükshaaval eduribaga "12 / 92"; ebaõnnestunud failid nimekirjas
  koos põhjusega. Nime muutmine kohapeal, kustutamine kinnitusega.

- [x] **F54 · Vali pilt kogust** (S) — vajab B50, F52
  Toote vormis pildi juures nupp "Vali kogust": aken otsinguga (eeltäidetud toote nime pikima sõnaga: "A. Le Coq Premium" → "Premium"), eelvaadete ruudustik
  riiuli taustal, valik → pilt tootele (B50 koopia) ja eelvaade uueneb. Ka uue toote lisamisel: pilt valitakse
  kohe pärast salvestamist samas vaates.

## Verstapost 13 — Linnad, rollid ja õigused (23.12.2026)

Reeglid vt BACKEND-TASKS.md Verstapost 13. Admini menüü on vasakul külgribal, rühmad Ülevaade, Finants, Õllekassa,
Üritused, Liikmed ja Süsteem.

- [x] **F55 · Külgriba menüü** (M)
  Admini ülariba asemel vasak külgriba avatavate rühmadega (avatud rühmad jäetakse meelde, aktiivse lehe rühm avaneb
  ise); "Maksed" juures kinnitamata maksete arv (ka suletud "Finants" peal). Telefonis ja tahvlis ☰ nupp, mis avab sama
  menüü sahtlina; alumine tabiriba ja telefoni otseteed (Ülevaade, Maksed) kadusid.

- [x] **F56 · Linnad ja linnavalik** (M) — vajab B51, B52
  Süsteem → "Linnad" (ainult admin): nimekiri, lisa, nimi, aktiivne. Külgriba üleval linnavalik (ainult linnad, kus
  on õigus; üks linn = ainult silt); valitud linn jäetakse meelde ja saadetakse admini päringutega `cityId`-na, linna
  vahetus laeb lehe andmed uuesti. Seadmed: usaldamisel linna valik. Liikme vormis kodulinn. Ühingu andmed linna kaupa.
  Valik kehtib ühe brauseri vahelehe kohta (`utils/adminCity.js`): teises vahelehes linna vahetamine ei suuna siin
  salvestatut valesse linna; uus sisselogimine alustab viimati valitud linnast. Toote ja ürituse lehelt viib linna vahetus
  nimekirja. Logides on eraldi linna filter (vaikimisi "Kõik"). Telefonis on valitud linn ülaribal. Liikme vaates on
  ostud ja arved valitud linna omad.

- [x] **F57 · Saldo ja linn liikme pool** (M) — vajab B52a, B53
  Päises seadme linna saldo; Konto lehel saldod linna kaupa, igaühe juures selle linna IBAN ja makse viide.
  Admini liikmete nimekiri ja liikme vaade näitavad valitud linna saldot.
  Telefonis (mitte tahvlis) ostuvaates linna vahetaja (`GET /api/cities`), valik jäetakse meelde; tahvlis alati tahvli
  linn. Ürituste nimekirjas iga ürituse linn.
  Valik on `utils/memberCity.js`-is (vahelehe kaupa, järgmisel sisselogimisel sama liikme viimane valik). Telefonis näitab
  päis valitud linna saldot. Linna vahetus tühjendab tellimuse, et uus ost saaks uue `requestId`. Kui valitud linn
  muudetakse mitteaktiivseks, läheb ostuvaade tagasi kodulinna. Linna nimed on saldo juures näha ainult siis, kui
  liikmel on mitu linna. Valve on telefonis alati kodulinnas, ka siis, kui ostmiseks on valitud teine linn.

- [x] **F58 · Rollide leht** (M) — vajab B54
  Süsteem → "Rollid" (ainult admin): rollide nimekiri (nimi, linn, liikmete arv); lisa/muuda: nimi, linn (või "Kõik
  linnad") ja tabel lehtede kaupa rühmitatult nagu menüüs, igal real "–" / "Vaatab" / "Muudab"; kustutamine
  kinnitusega (mitu liiget rolli kaotab). Liikme vaates rollide valik (mitu).
  Uue rolli linn on vaikimisi menüüs valitud linn: "Kõik linnad" on laiem õigus ja see tuleb ise valida. Lehtede nimekiri
  ja rühmad on `utils/adminPages.js`-is.

- [x] **F59 · Menüü ja lehed õiguste järgi** (M) — vajab B55, F56
  Admini lehtede kaitse loeb `session.permissions`, mitte ainult `ADMIN` rolli: menüüs ainult lubatud lehed (tühjad
  rühmad peidetud), keelatud lehele minek → esimene lubatud leht. Ainult `VIEW`-õigusega lehel on muutmise nupud
  peidetud. Liikme menüü "Admin" nupp näidatakse kõigile, kel on mõni õigus. Logid ja liikme ostud: ilma `cityId`-ta
  (kõik linnad, k.a linnata read nagu sisselogimised) ainult siis, kui lehe `allCities` on tõene.
  Tehtud: õigused loeb `utils/adminRights.js` (`canView`, `canEdit`, `canOpenRoute`) menüüs valitud linna järgi; marsruudil on
  `meta.page` või `meta.adminOnly`. Uus admini leht vajab ühte neist. Linna vahetus lehel, mida seal vaadata ei tohi, viib
  esimesele lubatud lehele. `components/common/AdminLink.vue` näitab keelatud lehe lingi asemel teksti. Ainult adminile
  jäävad linnad, rollid, ühingu andmete muutmine, ostu tühistamine ning admini või rolliga liikme andmed.

## Verstapost 14 — Laekuri tabel (28.12.2026)

Laekur teeb sama tööd mis tabelis "Laekuri andmebaas 3.0". Veerud, reeglid ja tekstid on failis
[LAEKURI-TABEL.md](LAEKURI-TABEL.md). Lehed on menüü rühmas "Finants" ja järgivad menüüs valitud linna; kõigi linnade
rolliga saab valida ka "Kõik linnad" (ainult siis on numbrid samad mis tabelis). Uued lehed lähevad `utils/adminPages.js`-i ja
rollide vormi. Tabelid on sorteeritavad veeru päisest ja filtreeritavad, telefonis ühe veeruga read.

- [x] **F60 · Liikme andmed laekuri jaoks** (M) — vajab B56
  Liikme vormis rühm "Laekur": nimi registris, üksus, konvent, elukoht, välja arvatud (kuupäev võib puududa), vabastuste lõpp
  (või tähtajatu), 30-klubi, juhtsitud, kokkulepe. "35€ klubi" nimetatakse kõikjal 30-klubiks. E-postita liige: "E-post puudub: ei saa
  sisse logida ega kirju". Liikmetaseme juures "maksab liikmemaksu" ja "reparti osa (100% / 50% / ei osale)".
  Otsused (eelvaade 30.12.2026):
  - "Välja arvatud" või "Surnud" märkimine paneb vormis oleku mitteaktiivseks ja ütleb seda; enne salvestamist saab tagasi muuta
    (nt kes käib endiselt külas). Server seda ei nõua.
  - Liikmete leht peidab vaikimisi välja arvatud ja surnud; lüliti "Näita ka välja arvatud ja surnud" koos arvuga. Otsing kuvatava
    nime ja registri nime järgi.
  - Rühm "Laekur" on samas vormis sama salvestusnupuga (uue liikme juures kokku pandud), koos laekuri kommentaariga, sest
    `treasurer` asendatakse tervikuna. Vabastus: pole / kuni kuupäevani (viimane päev kaasa arvatud) / tähtajatu (9999-12-31).
    Ainult vaatamisõigusega näeb andmeid tekstina.
  - E-postita liige: kutse nuppu pole ja loomise teade ei räägi kutsest; admin saab anda PIN-i, millega saab tahvlis sisse, ja
    vihje ütleb seda. Adminil peab e-post olema (168).
  - Tasemete paneelis (`MEMBERS` muutmisõigus, B65) "Maksab liikmemaksu" ja "Reparti osa". Logi uutes ridades "35€ klubi" → "30-klubi".
  - Andmebaasi skripti pole vaja.
  Tehtud 30.12.2026: `MemberTreasurerFields` (vormi rühm), `utils/memberTreasurer.js` (vorm ↔ päring, kontroll, otsing),
  `LevelsPanel` read "Maksab liikmemaksu" ja "Reparti osa". Serveris muutus ainult logi tekst.

- [x] **F61 · Nõuded** (L) — vajab B58
  Vaated Kõik · Tasumata · Täidetud tabeli veergudega. "Lisa nõue": liige otsinguga, summa (0 ja miinus lubatud), mis, kuupäev
  (tähtaeg tuleb ise + 21 päeva, muudetav), allikas, kommentaar; mitu liiget korraga sama nõudega. Muutmine ja kinnitusega
  kustutamine reas. Staatused värviga, üle tähtaja jääk punane.
  Otsused (eelvaade 30.12.2026):
  - Leht näitab ja lisab menüüs valitud linna nõudeid, nagu Liikmemaks ja Maksed. Muutmisel saab nõude teise linna viia, kui seal on
    ka muutmisõigus; siis kaob see sellest nimekirjast ja teade ütleb seda.
  - Mitu liiget: otsinguga ühekaupa või terve tase korraga, üleliigsed saab eemaldada. Tase lisab valitud kodulinna liikmed, välja
    arvatud ja surnud jäävad välja, mitteaktiivsed mitte (nagu liikmemaksul); teisi saab lisada otsinguga. Igaüks saab kogu summa,
    seda ei jagata. Nupul on arv ja kokku: "Lisa 12 nõuet · 180,00 €"; kõik või mitte midagi, kuni 200.
  - Server: `GET members` ütleb ka ilma `MEMBERS` õiguseta, kas liige on välja arvatud või surnud (üks tõeväärtus, ilma muude
    laekuri andmeteta), sest `treasurer` on sellele lugejale null. Muud serveri muudatust ega skripti pole.
  - Tähtaeg järgib kuupäeva (+21 päeva), kuni seda käsitsi muudetakse. Vorm jääb pärast lisamist avatuks, kuupäev ja "mis" alles.
  - Filtrid: liige, kuu, staatus, allikas, tekst; sorteerimine veeru päisest; 50 rida korraga ja "Laadi veel". Märkus: baari ostud on
    jäägis arvestatud, aga nimekirjas pole.
  - Leht on menüüs Finantsi all ja rollide vormis (`CLAIMS`). Liikmemaksu lisamise teatest tuleb link uutele nõuetele.
  Tehtud 30.12.2026: `AdminClaimsView`, `ClaimsList` (laual tabel, telefonis kaardid), `ClaimForm`, `MemberPicker` (sobib ka F62-le),
  `utils/claims.js`, `utils/memberPicker.js`; `StatusPill` sai kuldse tooni. Server: `AdminMemberDto.former`.

- [x] **F62 · Laekumised** (M) — vajab B58
  Tabeli veerud koos kumulatiivse laekumise, ettemaksu ja staatusega. "Lisa laekumine": liige, summa (miinus = tagasimakse), mis,
  kuupäev, allikas nimekirjast, tehinguliik. Vorm jääb pärast salvestamist avatuks ning kuupäev ja allikas alles, et
  pangaväljavõtet saaks rida-realt sisestada. Allikate haldus (nimi, rühm aruandes).
  Otsused (eelvaade 30.12.2026):
  - Topelt sisestamine: Maksete lehel kinnitatud makse on juba laekumine. Kui samal liikmel (või teadmata maksjal) on selles linnas
    sama summaga laekumine kuni 7 päeva enne või pärast, näitab vorm seda ja küsib "Lisa ikkagi?"; lisada saab. Kontroll on vormis
    olemasoleva päringuga. Kinnitatud makse kuupäev on kinnitamise päev, seega hilja kinnitatut see ei leia, ja Maksete leht ise
    ei hoiata; laekumise päev tuleb B64-s.
  - Avatud vormi kõrval on jooksev kokkuvõte "Sisestatud 12 laekumist · 340,00 €"; vormi sulgemine nullib selle.
  - Leht järgib menüüs valitud linna; filtrid, sorteerimine, muutmine reas, kustutamine ja teise linna viimine nagu Nõuded (F61).
  - Vorm: üks laekumine korraga; pärast salvestamist jäävad kuupäev ja allikas ning fookus läheb liikme otsingusse. Maksja puudumine
    tuleb ise märkida ("Maksja teadmata"); siis ei muutu kellegi saldo, kuni liige lisatakse muutmisel.
  - Allikas valitakse aktiivsete seast (muutmisel ka senine), tehinguliik on vaba tekst.
  - Paneel "Allikad" (muutmisõigus): lisamine, rühm (Swed Tartu / Swed Tallinn / Muu), välja lülitamine; kasutatut ei saa
    ümber nimetada (172). Ühine kõigile linnadele.
  - Leht on menüüs Nõuete kõrval ja rollide vormis (`RECEIPTS`). Serveri muudatust ega skripti pole vaja.
  Tehtud 30.12.2026: `AdminReceiptsView`, `ReceiptForm`, `ReceiptSourcesPanel`, `ReceiptsList`, `utils/receipts.js`. Nõuete ja
  laekumiste ühine tabel ja telefonikaardid on nüüd `RecordsTable`-is.

- [x] **F63 · Võlad** (M) — vajab B59
  Viis arvu ja IBAN-id üleval; nimekiri vasakul, valitud liikme lahtised nõuded paremal (telefonis liikme all). Võlg punane, ettemaks
  roheline. Baar on detailis kuude kaupa. Laekuri kommentaar ja kokkulepe muudetakse
  kohapeal. Liikme juurest "Lisa laekumine" ja "Kõik nõuded".
  Otsused (01.01.2027):
  - Leht näitab menüüs valitud linna, nagu Nõuded ja Laekumised; kõigi linnade koondit lehel pole.
  - Liikme detail on nimekirja kõrval alates laiusest 1200 px, kitsamal liikme rea all. Valitud liige on aadressis (`?member=`), et
    "tagasi" avaks sama liikme. Teise linna liikme aadress avab lehe ilma valikuta.
  - Saldo märk on nimekirjas nagu tabelis (+ = võlg), detailis sõnaga "Võlg" või "Ettemaks".
  - "Lisa laekumine" avab Laekumiste lehe vormi, liige ees ja nimekiri tema järgi filtreeritud (`?add=`); seal kehtib ka topelt
    sisestamise kontroll. "Kõik nõuded" avab Nõuded liikme filtriga (`?member=`). Mõlemad ainult vastava õigusega.
  - Väljaarvatud ja surnud võlglaste arv ja summa on ühe reana arvude all.
  Tehtud 01.01.2027: `AdminDebtsView`, `DebtsList`, `DebtDetail`, `DebtCommentForm`, `AdminDebtService`, `utils/debts.js`. Leht on
  menüüs Laekumiste järel ja rollide vormis (`DEBTS`). Serveri muudatust ega skripti pole.

- [x] **F64 · Igakuised tulud** (M) — vajab B60
  Kuu ja allika valik, neli arvu, nõuded nime järgi, tulpgraafik 10 suurimaga (CSS, ilma teegita), viimased 20 kuud, allikate
  võrdlus, detailne nimekiri. Lüliti "Ilma baarita". Valik jääb aadressiribale.
  Eraldi arv "Baar sularahas", mis ei kuulu nelja arvu sisse.
  Otsused (01.01.2027):
  - Leht näitab menüüs valitud linna, nagu teised laekuri lehed; kõigi linnade koondit lehel pole.
  - Aadressis on `month`, `source` ja `withoutBar=1`; valimata kuu = uusim. Allika või baari valiku muutmisel jääb näidatav kuu samaks.
  - Graafikul on ainult positiivsed summad (0 € ja parandused on tabelis), summa iga tulba juures.
  - Detailses nimekirjas on allika enda nimi, selle puudumisel rühm "Muu". Telefonis keritakse seda tabelit külgsuunas.
  Tehtud 01.01.2027: `AdminMonthlyIncomeView`, `ClaimNamesChart`, `IncomeTotalsTable`, `FigureTiles` (ka Võlgade lehel),
  `AdminMonthlyIncomeService`, `utils/monthlyIncome.js`. Leht on menüüs Võlgade järel ja rollide vormis (`MONTHLY_INCOME`).
  Serveri muudatust ega skripti pole.

- [x] **F65 · Liikmemaks** (M) — vajab B61
  Senise lehe asemel: kuupäev (vaikimisi kuu 1. päev), mall nimede, summade ja selgitustega, rea saab enne lisamist välja jätta,
  kokkuvõte "28 × 15 €, 27 × 30 €". 0 € liikmed on eraldi all "Ei lisata" koos põhjusega. Pärast lisamist teade
  "Lisatud 55 uut nõuet" ja link nendele. Nupp "Lisa liikmemaksud" küsib kinnitust ja hoiatab, kui sel kuul on juba lisatud. Tasude
  summad muudetakse samal lehel.
  Otsused (30.12.2026): ehitatakse koos B61-ga. Vanad võetud tasud jäävad lehe alla, tühistamisega. Liikmete lehelt ja liikme
  vormist kaob vana liikmemaksust vabastamine (`feeExempt`); vabastuse lõpp ja "juhtsitud" tulevad vormi F60-s.
  Tehtud 30.12.2026: `AdminFeesView`, `OldFeesPanel` (vanad tasud, ainult siis, kui neid on), `utils/dues.js`. "35€ klubi" on nüüd
  kõikjal "30-klubi". Teates on arv, summa ja allikas; link nõuetele lisandub F61-ga. Linnas, kus kuu on juba lisatud, on lehel
  hoiatus ja kinnitus on punane.

- [x] **F66 · Repart** (M) — vajab B62
  Linn, summa, seletus ja kuupäev → nimekiri. Rea saab eemaldada, summat ja teksti muuta, liikme juurde lisada (nt
  "(+kaaslane)"). "Lisa nõuded" kinnitusega; pärast "Võta tagasi", kuni leht on lahti.
  API: PLAN.md (`/api/admin/reparts`). `withoutResidenceCount > 0` → ütle, mitmel selle linna liikmel on elukoht märkimata.
  Tehtud 01.01.2027: `views/AdminRepartsView.vue` (Finants → "Repart", õigus `CLAIMS`), `components/tables/RepartRows.vue`,
  `utils/repart.js`. Kaaslane on eraldi rida täissummaga. Kui pärast nimekirja koostamist ülal summat, selgitust või kuupäeva
  muudetakse, ei saa lisada enne, kui nimekiri on uuesti koostatud. Pärast "Võta tagasi" tuleb nimekiri koos muudatustega tagasi.
  Kui lisamise vastus läks kaduma, ei lisa teine katse topelt (182) ja repardi saab ikka tagasi võtta. Nõuete leht loeb
  aadressist ka otsingu (`?search=`).

- [x] **F67 · Üritused, konto ja maksed** (M) — vajab B63, B64
  Ürituse tekstid: tasud lähevad nõueteks. Liikme kontol üks saldo linna kohta ja selle all lahtised nõuded tähtajaga, baar kuude
  kaupa ning laekumised. Maksest teatamine jääb samaks. Arve eelvaates nõuded ja baar (tulevad kirja sisuga serverist).
  API: `GET /api/me/claims` (B64). Maksete lehel kinnitamisel ja sisestamisel valikuline laekumise kuupäev (`receiptDate`, vaikimisi täna).
  Tehtud 02.01.2027. `MemberClaims.vue` ja `utils/memberClaims.js`: iga linna saldo all "Mille eest" – lahtised nõuded (üle tähtaja
  punasega), baar kuude kaupa ja "Miinusega nõuded", mis kokku annavad võla; üle 7 rea korral näidatakse 6 ja "Näita kõiki".
  Laekumised (20 viimast) on kokku pandud. Nõuded on serveri järjekorras: makse katab enne need, mis lisati varem, mitte vanema
  kuupäevaga. Maksete lehel "Laekus panka" igal real ja vormil; tulevikukuupäeva ei lubata; muutmata kuupäev jääb kinnitamisel
  serveri otsustada. Sularaha suunab vorm Laekumiste lehele, sest makse läheb alati kirja pangaülekandena. Arve eelvaade muutmist ei vajanud.

- [x] **F68 · Tabeli import** (M) — vajab B65
  Süsteem → "Laekuri import" (ainult `ADMIN`): fail → eelvaade (mitu liiget, nõuet, laekumist; oletatud linnad ja kontode seosed
  muudetavad; tundmatud nimed; võrdlus tabeliga erinevuste nimekirjaga) → "Impordi" kinnitusega. Ütleb selgelt, et keegi ei saa kirja.
  API: PLAN.md (`/api/admin/import`). Saada tagasi ainult muudetud liikmed; `importable = false` → impordi nupp kinni.
  Tehtud 01.01.2027: `views/AdminSheetImportView.vue`, `components/tables/SheetMembersTable.vue` ja `SheetDifferencesTable.vue`,
  `components/common/SheetProblems.vue`, `utils/sheetImport.js`. Fail hoitakse mälus, et imporditaks just see, mida kontrolliti.
  Parandatud faili valides jäävad tehtud valikud alles. Kordusi otsib eelvaade ainult leitud kontodelt; enda valitud konto
  kohta on hoiatus. Sama registrinimega kontot ei saa vahetada (server annaks 169). `meta.allCities`: linna vahetamine menüüs
  ei lae lehte uuesti. F69 tuleb samale lehele, kui import on tehtud.

- [x] **F69 · Võrdlus tabeliga** (M) — vajab B66
  Samal lehel pärast importi: laadi uus fail → "Kõik klapib" või erinevused kolmes rühmas (ainult tabelis, ainult rakenduses,
  muudetud) ja liikmed, kelle saldo erineb. Read saab märkida ja tabelist üle võtta; ainult rakenduses olevad read saab
  tabelisse kleepimiseks kopeerida, samuti baari kuusummad. Varasemate võrdluste nimekiri. "Lõpeta paralleelne kasutus" kinnitusega.
  API: PLAN.md (`/api/admin/import/checks` jt). `memberKnown = false` → rida ei saa märkida; `canTakeOver = false` → nupp kinni.
  `cityId` ainult uuel real, kui linna muudeti.
  Tehtud 01.01.2027: `SheetComparison.vue` (lehel `AdminSheetImportView`, menüüs nüüd "Laekuri tabel"), `SheetCheckRows.vue`,
  `SheetBarMonths.vue`, `CopyButton.vue`, `utils/sheetCheck.js`. Otsused: vaikimisi pole midagi märgitud; "ainult rakenduses" rea
  märkimine tähendab kustutamist ja märkimata read lähevad kopeerimisele, nii ei saa sama rida korraga kustutada ja kopeerida.
  Kopeeritud read on tabeli veergude järjekorras (nimi … kommentaar), kuupäev pp.kk.aaaa ja summa komaga. Baari kuusummad ainult
  lõppenud kuude kohta, kuupäev kuu viimane päev. Sama faili uuesti võrdlemisel jäävad märgitud read alles, kui need pole muutunud.

## Verstapost 15 — Valve logi (02.01.2027)

- [x] **F70 · Varasemad valved** (M) — vajab B67
  Valve lehel vaade "Varasemad valved" ja admini valve lehel sama nimekiri: uuemad ees, kanne avaneb toodete tabeliks (süsteemis,
  loetud, vahe), kassa ja märkustega.
  Tehtud 02.01.2027: `components/tables/ValveLog.vue` (mõlemal lehel), `utils/valve.js`. Vaate vahetamine ei kustuta pooleli loendust ega
  lõpeta valvet. "Loetud tooted kokku" liidab ainult loetud tooted, et kolm arvu käiksid kokku.
