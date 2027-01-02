# RevKassa — backendi taskid

Tee ülevalt alla; iga task on üks ülevaadatav muudatus koos testidega. Reeglid ja API kuju
tulevad failist [PLAN.md](PLAN.md), tabelid failist [DB-MODEL.md](DB-MODEL.md), konventsioonid
failidest [backend/CLAUDE.md](../backend/CLAUDE.md) ja [backendi struktuur](backend/projekti-struktuur.md).
Suurus: S ≈ tunnid, M ≈ päev, L ≈ paar päeva. Tasknumbrid on id-d, mitte järjekord.
Märgi linnuke, kui "Valmis, kui" kehtib ja `./gradlew test` (kaustas `backend/`) läbib.

Detailne task (taskifail kaustas `docs/tasks/backend/`) tehakse skilliga `skill-loo-backend-task`,
implementatsiooniplaan skilliga `skill-loo-backed-taski-implementatsiooni-plaan`.

Ärireegli rikkumine (nt "tagasivõtmise aeg on möödas", "juba kinnitatud") visatakse
`ForbiddenException`-ina koos `Error` enum'i väärtusega; puuduv kirje on
`PrimaryKeyNotFoundException`; vananenud `version` on 409.

## Verstapost 1 — Alus

- [x] **B01 · Andmebaasi skriptid ja sõltuvused** (M)
  `docs/database/1_reset_database.sql`, `2_create.sql` (kõik tabelid — algselt 16, nüüd 18 koos `trusted_device` ja `password_token`, piirangud, FK-d, indeksid täpselt
  nagu DB-MODEL.md-s, k.a 5 liikmetaset) ja `3_import.sql` (näidisliikmed, -tooted, -tarned).
  `build.gradle`-sse MapStruct (+ `lombok-mapstruct-binding`) ja springdoc-openapi (Swagger UI).
  Valmis, kui: skriptid jooksevad tühjale andmebaasile vigadeta, rakendus käivitub
  `ddl-auto=validate`-ga, Swagger UI avaneb ja test kontrollib, et kõik tabelid on olemas.

- [x] **B02 · Infrastruktuur ja vead** (S) — pärast B01
  `infrastructure/`: `ApiError { message, errorCode }` + valikulised väljad, mis tulevad JSON-isse ainult
  väärtuse olemasolul (`@JsonInclude(NON_NULL)`): väljavead (400), `remainingAttempts`, `nextLockoutSeconds` (B05), `Error` enum (ingliskeelsed sõnumid +
  koodid; UI tekst tuleb frontendist koodi järgi), `PrimaryKeyNotFoundException`, `DataNotFoundException`, `ForbiddenException`,
  `RestExceptionHandler` (`@RestControllerAdvice`, valideerimisvead 400 koos väljadega,
  optimistlik lukk 409). `Clock` bean (testid kontrollivad aega), JSON seaded (ajatemplid
  ISO-8601, raha täisarvuliste sentidena).
  Valmis, kui: `@WebMvcTest` tõestab iga erindi staatuse ja `ApiError` keha.

- [x] **B03 · Liikme entiteet ja PIN-i räsi** (M) — pärast B01
  `Member` entiteet + repository (`persistence/member/`; `email` kohustuslik). `PinService`
  (`infrastructure/security/`): HMAC-SHA256 võtmega `revkassa.pin-secret` (keskkonnamuutuja,
  ilma selleta rakendus ei käivitu), `generateUniquePin()` (6 numbrit, kokkupõrkel uus katse),
  `findByPin()`. PIN-e ei logita kunagi.
  Valmis, kui: testid katavad räsi, unikaalsuse uue katse ja otsingu.

- [x] **B04 · Turvalisus ja sisselogimine** (L) — pärast B02, B03, B35
  Spring Security sessiooniküpsise + CSRF-iga (küpsise token SPA jaoks, `XSRF-TOKEN`).
  `POST /api/auth/pin` → liikme sessioon, aegumine **1 min** — **ainult usaldatud seadmest**
  (kehtiv `REVKASSA_DEVICE` küpsis, B35); ilma selleta 403 `DEVICE_NOT_TRUSTED` ja PIN-i ei
  kontrollita. Õnnestumisel uuenda `trusted_device.last_used_at`.
  `POST /api/auth/login` (e-post tõstutundetult — `MemberRepository` otsing `lower(email)` järgi — + bcrypt parool) → sessioon, aegumine **30 min**;
  `ADMIN` rolliga saab ka admini õiguse (`ROLE_ADMIN`). Tundmatu e-post, vale parool ja
  määramata parool (`password_hash` null) → sama 403. Asendab varasema `POST /api/auth/admin`-i.
  `POST /api/auth/logout`. `/api/admin/**` nõuab parooliga sessiooni ja `ADMIN` rolli — admini
  PIN-sessioon on ikkagi ainult liikme sessioon. `GET /api/me` (nimi, roll, saldo, `loginMethod`
  `PIN`/`PASSWORD`).
  Valmis, kui: MockMvc testid katavad mõlemad sisselogimised, PIN-i ilma seadmeküpsiseta /
  tühistatud seadmega, valed andmed, määramata parooli, sessiooni aegumised, PIN-sessiooni keelu
  `/api/admin/**` all, tavaliikme parooliga sessiooni keelu `/api/admin/**` all ja
  mitteaktiivse liikme keelu.

- [x] **B05 · Jõurünnaku lukustus** (S) — pärast B04
  PIN: **seadme kaupa** (`trusted_device.id`). Parool: **kliendi IP kaupa**, eraldi loendur.
  Mõlemal: pärast 5 valet katset lukusta 1 minutiks; pärast seda lukustab iga järgmine
  vale katse uuesti, tasemed 5 min → 10 min → 30 min → 1 h → 1 päev (edasi 1 päev). Õnnestumisel
  nulli loendur ja tase. Lukustuse ajal ei kontrollita PIN-i/parooli üldse. Mälus hoidmine sobib
  (üks instants). Logi ebaõnnestumised ja lukustused ilma PIN-i/paroolita. Vale katse enne
  lukustust → 403 `remainingAttempts`-iga. Lukustatud päring → 429, `ApiError`
  oma `errorCode`-iga ja `nextLockoutSeconds`-iga (järgmise lukustuse pikkus) ning `Retry-After` päis
  (sekundid), mille järgi UI näitab loendurit.
  Valmis, kui: fikseeritud `Clock`-iga testid läbivad esimese lukustuse 5. vea järel, iga
  taseme pikkuse, 1 päeva lae, lukustuse ajal tehtud katse (ei pikenda ega kontrolli) ja
  nullimise õnnestumisel; teise seadme / teise IP katsed ei ole mõjutatud.

- [x] **B06 · Esimese admini loomine** (S) — pärast B03
  Käivitumisel, kui ühtegi adminit pole, loo üks seadetest `revkassa.bootstrap.admin-email`,
  `-password`, `-name` (keskkonnamuutujad) ja logi selle genereeritud PIN üks kord.
  SQL skriptides paroole pole. Esimene admin logib sisse parooliga ja registreerib tahvli (B38).
  Tehtud (`service/AdminBootstrapService`): keskkonnamuutujad `REVKASSA_BOOTSTRAP_ADMIN_EMAIL`,
  `_PASSWORD`, `_NAME` (nimi vaikimisi "Admin"). "Adminit pole" = pole ühtegi **aktiivset** ADMIN-i.
  Seadeteta hoiatus logis; vigased seaded (pole e-post, parool rikub paroolireegleid, e-post kuulub juba liikmele)
  peatavad käivitumise. Tase = esimene aktiivne. Parooli ei logita; PIN logitakse ainult see üks kord.
  Valmis, kui: test näitab, et see jookseb üks kord ja jäetakse vahele, kui admin on olemas.

- [x] **B35 · Usaldatud seadmed: mehhanism** (M) — pärast B03; B04 kasutab
  `TrustedDevice` entiteet + repository (`persistence/trusteddevice/`). `DeviceService`
  (`infrastructure/security/`): `createToken()` = 32 juhuslikku baiti (`SecureRandom`, base64url),
  andmebaasi ainult SHA-256 hex (`hash()`); `findTrusted(token)` tagastab tühistamata seadme või tühja;
  `createDeviceCookie(token)` → `REVKASSA_DEVICE`: `HttpOnly`, `SameSite=Strict`, `Path=/`, `Max-Age`
  400 päeva, `Secure` seadest `revkassa.secure-cookies` (tootmises `true`). `GET /api/auth/device` →
  `{trusted, name}` (sisselogimata, `AuthController` / `AuthService`). Tokenit ei logita ega tagastata kehas.
  Valmis, kui: testid katavad räsi, tokeni kuju, `trusted` õige/vale/tühistatud/puuduva küpsisega ja
  küpsise atribuudid.

- [x] **B25 · E-kirjade saatmine** (S) — pärast B02
  Lisa `spring-boot-starter-mail`. `Mailer` liides (`infrastructure/mail/`): SMTP
  implementatsioon, kui `spring.mail.host` on seatud, muidu logiv (arendus).
  `@ConfigurationProperties` `revkassa.mail.*` (from, reply-to), `revkassa.app-url` (linkide
  alus, arenduses `http://localhost:5173`) ja `revkassa.invoice.*` (org-name, iban,
  due-days = 14), valideeritakse käivitumisel, kui SMTP on sees. (B39 viib org-name ja iban andmebaasi.)
  Tehtud: `Mailer.send(MailMessage(to, subject, body))`; SMTP viga → `MailSendFailedException` (lühike
  põhjus ilma sisu ja aadressita, arve saab selle salvestada). Seaded `RevkassaProperties` (`infrastructure/config/`).
  SMTP ajalõpud 10 s. SMTP + `localhost` app-url → hoiatus logis. Keskkonnamuutujad: `SPRING_MAIL_HOST/_PORT/
  _USERNAME/_PASSWORD`, `REVKASSA_APP_URL`, `REVKASSA_MAIL_FROM`, `REVKASSA_MAIL_REPLY_TO`,
  `REVKASSA_INVOICE_DUE_DAYS` (org-name ja iban viis B39 andmebaasi).
  Valmis, kui: testid näitavad, et ilma hostita kasutatakse logivat saatjat ja seaded seotakse.

- [x] **B40 · Bränditud HTML e-kirjad** (S) — pärast B25, B26, B36, B39
  Kõik e-kirjad (parooli kutse ja lähtestamine, arve, IBAN-i muutmise teade) saadetakse HTML + tekst (multipart)
  kujul ühingu identiteediga. Mallid koodis, mitte rakenduses muudetavad (lingid ja makseandmed on turvatundlikud):
  Thymeleaf'i tuum (mitte web starter) ja kaust `src/main/resources/mail/` — iga kirja kohta `<nimi>.html` ja
  `<nimi>.txt` ning ühine `layout.html` (rohe-must lipuriba, vapp originaalvärvides kirja sees manusena `cid:crest`,
  ~240px PNG, nimi "Revelia", jalusesse ühingu nimi andmebaasist (B39)). Hele taust (kirjarakenduste tume režiim
  rikub tumedaid kirju), tabelipaigutus ja inline-stiilid, roheline nupp + link välja kirjutatuna. Tekstiversioon
  jääb sõna-sõnalt samaks nagu enne (testid ja lingi kuju). Kirjade sõnastus ainult mallides, teenused annavad
  muutujad. Arenduses (`LoggingMailer`) salvestatakse HTML faili, mida saab brauseris avada (tee logis).
  Valmis, kui: testid katavad mallide renderdamise (nimi HTML-is escape'itud, link olemas), multipart-kirja koos
  vapiga, olemasolevad e-kirja testid läbivad muutmata tekstiga, ja kirjad on läbi vaadatud brauseris.
  Tehtud: `infrastructure/mail/MailTemplates.render(to, subject, template, variables)` → `MailMessage(to, subject,
  body, htmlBody)` (tekst on alati olemas; 3-argumendiline konstruktor jääb lihttekstiks). Igale mallile lisanduvad
  `organisationName` (andmebaasist, võib puududa) ja `appUrl`. Mallid: `password-invite`, `password-reset`, `invoice`,
  `iban-changed` + `layout.html`, `parts.html` (nupp, lingi varuvariant), `crest.png` (240px vapist). `SmtpMailer`
  saadab HTML-iga kirja multipart'ina (`cid:crest` manusena), `LoggingMailer` salvestab HTML-i kausta
  `${java.io.tmpdir}/revkassa-mail/` (vapp faili sees data-URI-na, tee logis). Arve eelvaade (`GET …/preview`) näitab
  endiselt tekstiversiooni. CRLF-iga mallid (Windowsi checkout) normaliseeritakse `\n`-iks.

- [x] **B36 · Parooli lingid** (M) — pärast B04, B25
  `PasswordToken` entiteet (`persistence/passwordtoken/`). `PasswordLinkService.send(member,
  purpose, createdBy)`: tühistab liikme kehtivad lingid (`used_at = now`), loob tokeni
  (32 baiti, andmebaasi SHA-256), kehtivus `INVITE` 7 päeva / `RESET` 1 tund, saadab
  **eestikeelse** lihttekstiga kirja lingiga `<app-url>/set-password?token=…`.
  `POST /api/auth/password-reset` `{email}`: aktiivsel liikmel saadab `RESET` lingi; vastus
  **alati 204** (ei paljasta, kas e-post on olemas); IP kaupa max 5 päringut tunnis (429).
  `POST /api/auth/set-password` `{token, password}`: parool vastab paroolireeglitele (400); tundmatu, aegunud,
  kasutatud link või mitteaktiivne liige → `ForbiddenException` (üks kood); salvestab bcrypt
  räsi, märgib lingi kasutatuks. Ei logi sisse. Tokenit ega parooli ei logita.
  `POST /api/admin/members/{id}/invite` → uus `INVITE` (B17 kutsub sama teenust liikme loomisel).
  Tehtud: vigane link → 403 `121 PASSWORD_LINK_INVALID`; IP limiit → 429 `122` + `Retry-After`; lisaks
  max 5 kirja tunnis sama aadressi kohta (vastus ikka 204, kirja ei saadeta). Paroolireeglid (PLAN.md):
  `infrastructure/validation/PasswordRules` + `@StrongPassword`, väljaviga nimetab esimese rikutud reegli. Kirja saatmise viga: kutse → 503 `123` ja midagi ei salvestata;
  lähtestamine → ikka 204 (logis ERROR). Token ja räsi `TokenService`-ist (sama mis seadmeküpsisel).
  Kutse teenus: `MemberService.sendInvite` (B17 kasutab `PasswordLinkService.send`-i liikme loomisel).
  Valmis, kui: võlts-`Mailer`-iga testid katavad kirja sisu ja lingi, aegumise (`Clock`),
  ühekordsuse, vana lingi tühistamise uue saatmisel, tundmatu e-posti (204, kirja pole), lühikese
  parooli ja selle, et pärast määramist töötab `POST /api/auth/login`.

- [x] **B37 · Liige muudab oma parooli** (S) — pärast B04
  `PUT /api/me/password` `{currentPassword, newPassword}`: praegune peab klappima (vale →
  `ForbiddenException`), uus vastab paroolireeglitele (400). Muud sessioonid jäävad kehtima (üks instants,
  lihtsus). Parooli ei logita.
  Tehtud: vastus 204; vale praegune → 403 `124 WRONG_CURRENT_PASSWORD` koos `remainingAttempts`-iga.
  Lisaks: valed praegused paroolid on piiratud **liikme kaupa** sama kasvava lukustusega nagu
  sisselogimine (5. viga → 429 `117`), et avatud sessiooniga ei saaks parooli ära arvata; see ei
  blokeeri sisselogimist. Uus parool `@StrongPassword`. Töötab ka PIN-sessioonis (praegune
  parool on niikuinii vaja). Lukustuse võti: `LockoutTypeEnum` (PIN_LOGIN, PASSWORD_LOGIN, PASSWORD_CHANGE).
  Valmis, kui: õnnestumine (vana parool ei tööta, uus töötab), vale praegune, lühike uus on testitud.

- [x] **B38 · Admin: seadmete haldus** (S) — pärast B04, B35
  (Eraldatud B35-st: vajab B04 admini sessiooni, et teada `created_by` / `revoked_by` ja kaitsta `/api/admin/**`.)
  `POST /api/admin/devices` `{name}` (parooliga admini sessioon) loob seadme (`DeviceService.createToken()`,
  andmebaasi räsi) ja paneb **sellele** brauserile küpsise `createDeviceCookie()` kaudu.
  `GET /api/admin/devices` (nimi, registreeritud, kes, viimati kasutatud, tühistatud),
  `POST /api/admin/devices/{id}/revoke` (juba tühistatud → `ForbiddenException`).
  Tehtud: 403 `119 DEVICE_ALREADY_REVOKED`; brauser, mis on juba usaldatud seade, ei saa end uuesti
  registreerida (403 `120 DEVICE_ALREADY_TRUSTED`) — muidu jääks vana rida kehtima ilma omanikuta.
  Tundmatu id → 404 `101`, vigane id (`/abc/`) → 400 `104`. Vastus (`DeviceDto`): id, name, createdAt,
  createdByName, lastUsedAt, revokedAt, revokedByName — tokenit ega räsi ei tagastata.
  Valmis, kui: testid katavad registreerimise (küpsis + räsi baasis, mitte token), nimekirja,
  tühistamise, topelt-tühistamise ja selle, et tavaliige ega PIN-sessioon ei saa seadet registreerida.

## Verstapost 2 — Tooted ja ladu

- [x] **B07 · Tooted** (M) — pärast B04
  `Product` entiteet. `GET /api/products` (ainult aktiivsed, `sort_order` järgi, hinna ja laoseisuga).
  Admin: `GET/POST/PUT /api/admin/products` (nimi, stiil, maht, hind, madala laoseisu piir,
  järjekord, aktiivne). Hind > 0; uuendamisel optimistlik lukk (vananenud versioon → 409).
  Tehtud: liige saab `ProductDto` (id, nimi, stiil, maht, hind, laoseis); admin `AdminProductDto` (+ piir,
  järjekord, aktiivne, ajad, `version`). `POST` → 201, laoseis algab 0-st; `PUT /api/admin/products/{id}`
  vajab laaditud `version`-it (vanem → 409 `105`). Laoseisu vormiga muuta ei saa (ainult laopearaamat, B08).
  Tooteid ei kustutata — peitmine `active = false`. Kinnitust/kustutamist pole.
  Valmis, kui: CRUD, valideerimine ning liikme vs admini ligipääs on testitud.

- [x] **B08 · Laopearaamat ja tarned** (M) — pärast B07
  `StockMovement` entiteet; `StockService.move(product, type, delta, …)` kirjutab liikumise ja
  uuendab `product.stock_qty` ühes transaktsioonis — ainus viis laoseisu muuta.
  `POST /api/admin/stock/deliveries` (read: toode, kogus > 0, valikuline ühiku hind).
  Tehtud: `StockService.move(product, type, delta, unitCostCents, note, createdBy)` tagastab uue laoseisu;
  `stock_qty` muudetakse **ühe SQL lausega** (`stock_qty + delta`), mis ei kaota paralleelseid muudatusi ega
  tõsta toote `version`-it; `Product` on `@DynamicUpdate`, nii et toote vorm ei kirjuta kunagi vana laoseisu üle.
  Tarne `{lines:[{productId, quantity, unitCostCents?}], note?}` → 201 + uus laoseis toote kohta; kõik read või
  mitte midagi (tundmatu toode → 404). Max 100 rida. `StockMovement.purchaseId` on praegu lihtne id — B11 teeb
  sellest seose `Purchase`-iga.
  Valmis, kui: invariandi test `stock_qty = sum(quantity_delta)` läbib pärast tarneid.

- [x] **B09 · Inventuur ja mahakandmised** (S) — pärast B08
  `POST /api/admin/stock/stocktake` (loetud kogus toote kohta → `STOCKTAKE` liikumine vahe
  kohta, võrdsuse korral mitte midagi). `POST /api/admin/stock/write-offs` (kogus + märkus).
  Tehtud: inventuur `{lines:[{productId, countedQty ≥ 0}], note?}` → 201 + toote kohta `previousStockQty`,
  `countedQty`, `difference`. Vahe arvutatakse **salvestamise hetke** laoseisust lukustatud ridadelt (vahepealne
  müük ei moonuta), lukud id järjekorras. Sama toode kaks korda → 403 `125`. Mahakandmine
  `{lines:[{productId, quantity > 0}], note}` — märkus kohustuslik, laoseis võib minna alla nulli.
  B11 peab müügil laoseisu muutma toodete id järjekorras (ummikseisu vältimiseks).
  Valmis, kui: vahed ja tühi juhtum on testitud.

## Verstapost 3 — Ostmine

- [x] **B10 · Rahapearaamat** (S/M) — pärast B03
  `AccountEntry` entiteet (seosed ostu/makse/tasu/osalejaga lihtsate id-dena, kuni need entiteedid
  tekivad). `AccountService.post(AccountPosting)` kirjutab rea ja muudab `member.balance_cents`-i **ühe
  SQL lausega** samas transaktsioonis (ei kaota paralleelseid muudatusi, `version` ei muutu; `Member` on
  `@DynamicUpdate`) ja tagastab uue saldo — ainus viis saldot muuta. `AccountPosting` kontrollib tüübi
  järgi märki ja seost; `ADJUSTMENT` / `MEMBERSHIP_FEE_WAIVER` vajavad märkust. Iga hilisem task lisab
  oma loomismeetodi (B10-s `adjustment`).
  Valmis, kui: invariant `balance_cents = sum(amount_cents)` kehtib iga liikme kohta pärast kandeid;
  kaks samaaegset kannet samale liikmele ei kaota midagi; vale märk, puuduv märkus ja summa 0 lükatakse tagasi.
  Tehtud: reeglid tüübi enum'is (`AccountEntryTypeEnum`: märk, nõutav seos, märkus), `AccountPosting`
  (`service/`) kontrollib neid juba loomisel. Logis ainult id-d ja tüüp (summad/saldod on liikme finantsandmed).

- [x] **B11 · Ostud** (M/L) — pärast B08, B10
  `POST /api/purchases` `{requestId, expectedTotalCents, lines:[{productId, quantity}]}` (1–50 rida, kogus
  1–99, sama toode liidetakse). Üks transaktsioon kirjutab `purchase` (+ `request_id`, unikaalne),
  `purchase_line` (hind kopeeritakse serverist), ühe `PURCHASE` rea summaga −total ja ühe `SALE` liikumise rea
  kohta. Lukud: liikme rida, siis tooted id järjekorras. Summa erineb `expectedTotalCents`-ist → 409 `127`
  (hinnad muutusid); peidetud toode → 403 `126`; tundmatu → 404; neil juhtudel ei kirjutata midagi. Sama
  `requestId` uuesti → juba salvestatud ost (200), uut ei tehta; teise liikme `requestId` → 403 `104`.
  Vastus: ost, read, uus saldo, `undoableUntil` (+10 min serveri ajas). `purchase_id` `account_entry`-s ja
  `stock_movement`-is on seos. Laoseisu muutused `StockMove` kirje kaudu (nagu `AccountPosting`). Saldo
  limiiti pole; laoseis võib minna negatiivseks. `Clock` tiksub mikrosekundites (nagu Postgres).
  Valmis, kui: testid kontrollivad iga kirjutatud rida, mõlemat invarianti, hinnamuutust, korduvat
  `requestId`-d ning et samaaegsed ostud (sama toode, sama liige, ost + inventuur) ei kaota uuendusi ega
  jää ummikusse.

- [x] **B12 · Tagasivõtmine** (S) — pärast B11
  `POST /api/purchases/{id}/undo`: liige oma ostu 10 minuti jooksul, admin (paroolisessioon) igal ajal;
  teise liikme ost → 404 nagu olematu ost.
  Märgib `REVERSED`, kirjutab `PURCHASE_REVERSAL` ja `SALE_REVERSAL` read. Teist korda →
  `ForbiddenException`. Lukud samas järjekorras nagu ostul (liige, siis tooted id järgi); lisa
  `AccountPosting.purchaseReversal` ja `StockMove.saleReversal`; 10 min piir `PurchaseService.UNDO_WINDOW`.
  Valmis, kui: 10 minuti piir (fikseeritud `Clock`), omanikukontroll ja topelt-tagasivõtmine on testitud.

- [x] **B13 · Lemmikud** (S) — pärast B07
  `MemberFavourite` entiteet. `GET /api/me/favourites` → järjestatud toote id-d (ka peidetud tooted —
  ostuvaade näitab ainult tootenimekirjas olevaid); `PUT /api/me/favourites` `{productIds}` asendab
  nimekirja ja tagastab selle (positsioonid 0..n−1, ilma korduseta, kuni 100, tundmatu id → 400).
  Valmis, kui: asendamine, ümberjärjestamine ja tühi nimekiri on testitud.

## Verstapost 4 — Konto ja maksed

- [x] **B39 · Ühingu andmed** (S) — pärast B04; B15 ja B26 kasutavad
  Saaja nimi ja IBAN on andmebaasis (admin muudab), mitte konfiguratsioonis. Tabel `organisation`
  (üks rida `id = 1`, `name`, `iban`, `updated_by`, `updated_at`, `version`); `2_create.sql` lisab tühja
  rea, `3_import.sql` arenduse väärtused. `GET /api/admin/organisation`, `PUT /api/admin/organisation`
  `{name ≤ 100, iban, version}`: IBAN normaliseeritakse (tühikud välja, suurtähed) ja kontrollitakse
  (ISO 13616 mod 97, ≤ 34 märki) → 400; vananenud `version` → 409. Muutus logitakse admini id-ga.
  IBAN-i muutumisel saadetakse kõigile aktiivsetele adminitele eestikeelne e-kiri (kes muutis, millal, vana
  ja uus IBAN); kirja saatmise viga ei tühista muudatust, see logitakse.
  `revkassa.invoice.org-name` / `.iban` kaovad seadetest (`RevkassaProperties`, `MailConfig`);
  `due-days` jääb.
  Valmis, kui: kehtiv/vigane IBAN, normaliseerimine, optimistlik lukk, ainult admini ligipääs ja
  teavituskiri (ainult IBAN-i muutumisel, kõigile aktiivsetele adminitele) on testitud.

- [x] **B14 · Saldo ajalugu** (S) — pärast B11
  `GET /api/me/entries?page=` uuemad ees, loetava kirjeldusega (nt "2 × Saku
  Originaal", "Makse · pangaülekanne"). 20 rida lehel, vastus `{entries, page, hasMore}`; kirjeldused
  `AccountEntryService.describe` — makse viisi (B15), liikmemaksu kuu (B23) ja ürituse nime (B29) lisavad
  need taskid.
  Valmis, kui: lehekülgede kaupa laadimine ja kirjeldused on testitud.

- [x] **B15 · Maksest teatamine** (S) — pärast B10, B39
  Liige maksab tavalise pangaülekandega (makseplatvormi ega pangalingi lepingut pole).
  `GET /api/payments/details` → `{recipient, iban, description}`: saaja ja IBAN `organisation` tabelist
  (B39; seadistamata → 404, kood 131), selgitus "RevKassa - Kaspar Kask" (lihtsad märgid, mida pangad
  ülekande selgituses ei muuda), et admin tunneks ülekande väljavõttel ära. `POST /api/payments` `{amountCents > 0, reference?}` (ülempiirita,
  viide ≤ 140 märki) → `PENDING` `BANK_TRANSFER`, saldo ei muutu; topeltsaatmine on lubatud (admin lükkab
  korduse tagasi). `GET /api/me/payments?status=` `PENDING` (vaikimisi) | `CONFIRMED` | `REJECTED`, uuemad
  ees, kuni 50 — tagasilükatul on admini `decisionNote`. Skeem: `CARD` kaob (`payment.method` jääb
  tulevase terminali jaoks, lubatud ainult `BANK_TRANSFER`; algandmete `CARD` read → `BANK_TRANSFER`).
  B14 jätk: kinnitatud makse ajaloos "Makse · pangaülekanne".
  Valmis, kui: saldo ja pearaamat jäävad puutumata kuni kinnitamiseni, liige näeb ainult oma makseid.

- [x] **B16 · Maksete kinnitamine / tagasilükkamine** (S) — pärast B15
  `GET /api/admin/payments?status=PENDING` (kuni 100; ootel vanemad ees, otsustatud viimati otsustatud ees,
  liikme nimega); `POST /api/admin/payments/{id}/confirm` kirjutab ühe `PAYMENT` rea; `/reject` valikulise
  märkusega (≤ 500). Teist korda otsustamine → `ForbiddenException` (132); otsus lukustab maksja rea.
  `POST /api/admin/payments` `{memberId, amountCents > 0, reference?}`: admin sisestab
  makse, mis salvestatakse kohe `CONFIRMED` (`decided_by` = admin) koos ühe `PAYMENT` reaga.
  Valmis, kui: testid tõestavad täpselt üht rida kinnitatud makse kohta, ka admini sisestatud makse puhul.

- [x] **B17 · Liikmete haldus** (M) — pärast B04, B10
  `GET/POST/PUT /api/admin/members` (nimi, e-post (kohustuslik, unikaalne tõstutundetult —
  võetud → `ForbiddenException`), roll, aktiivne, tasust vabastus; parooli admin ei määra).
  Loomine saadab liikmele kutselingi (B36) ja nimekiri näitab `passwordSet` (kas parool on
  määratud). Loomine ja `POST /api/admin/members/{id}/pin` tagastavad uue PIN-i vastuses **üks kord**.
  `POST /api/admin/members/{id}/adjustments` (nullist erinev summa, kohustuslik märkus).
  `GET /api/admin/members/{id}/purchases?page=` (pärast B12): liikme ostud uuemad ees — aeg,
  read ("2 × Saku Originaal"), summa, staatus; admin võtab ostu tagasi olemasoleva
  `POST /api/purchases/{id}/undo` kaudu.
  Tehtud: nimekiri nime järgi (kõik liikmed, `AdminMemberDto`: memberId, displayName, email, role, active,
  feeExempt, balanceCents, passwordSet, createdAt, version). Loomine → 201 `{member, pin}`; uus liige on aktiivne ja
  saab esimese aktiivse taseme (taseme valik B27); kirja viga → 503 `123` ja liiget ei salvestata. E-post võetud →
  403 `133 EMAIL_TAKEN`. `PUT` saadab tagasi `version`-i (vananenud → 409 `105`); viimast aktiivset adminit ei saa
  alandada ega deaktiveerida → 403 `134 LAST_ADMIN` (adminide read lukustatakse, et kaks adminit ei alandaks teineteist
  korraga). Uus e-post sulgeb vanale aadressile saadetud lingid. Adminiõiguse kaotanud liikme admini sessioon lõpeb
  järgmisel päringul (403 `118`, `ActiveMemberFilter`). PIN-i lähtestamine → 200 `{pin}` ja muudab `version`-it.
  Parandus → 201 liikmega uue saldoga; summa ≠ 0 (väljaviga `amountCentsNotZero`), kuni ±100 000 €, märkus kuni 500
  märki, ka mitteaktiivsele liikmele. Ostud: 20 lehel, `{purchases:[{purchaseId, createdAt, status, totalCents,
  lines, reversedAt, reversedByName}], page, hasMore}` — read struktuurina (`PurchaseLineDto`), UI paneb kokku
  "2 × Saku Originaal". PIN-i ei logita.

- [x] **B34 · Liige muudab oma PIN-i** (S) — pärast B05
  `PUT /api/me/pin` `{currentPin, newPin}`: praegune PIN peab klappima (vale → `ForbiddenException`
  ja loeb B05 lukustuse loendurisse — seadme kaupa PIN-sessioonis, IP kaupa parooliga sessioonis), uus täpselt 6 numbrit (400), eelmisest erinev ja unikaalne
  (võetud → `ForbiddenException`, teade ei ütle, kellele see kuulub). Uuendab `pin_hmac` ja
  `pin_changed_at`; PIN-e ei logita.
  Valmis, kui: õnnestumine (vana PIN kehtetu, uus töötab), vale praegune PIN, vale formaat, sama
  PIN ja võetud PIN on testitud.
  Tehtud: vastus 204; töötab nii PIN- kui ka parooliga sessioonis. Vale praegune → 403 `143 WRONG_CURRENT_PIN`,
  võetud uus → 403 `144 PIN_NOT_AVAILABLE` (mõlemad `remainingAttempts`-iga), sama mis praegune → 403
  `145 NEW_PIN_SAME_AS_CURRENT` (ei loe katseks), lukus → 429 `113`. **Erinevus taskist:** katsed loetakse
  **liikme kaupa** (`LockoutTypeEnum.PIN_CHANGE`, nagu B37), mitte seadme/IP kaupa — sessioon ei tea seadme id-d
  ja IP loenduri jagamine annaks vale veakoodi ning lukustaks kogu võrgu sisselogimise. Lukustus ei blokeeri
  sisselogimist. "Võetud" loetakse samuti valeks katseks, sest muidu saaks endpointiga teiste kehtivaid PIN-e
  otsida; loendur nullitakse alles eduka muutmise järel.

## Verstapost 5 — Admini ülevaade

- [x] **B18 · Ülevaade** (S) — pärast B09, B16
  `GET /api/admin/dashboard`: avatud võlgade summa ja arv, ootel maksete arv ja summa,
  madala ja negatiivse laoseisuga tooted, suurimad võlad (top 5), kaart "Enim ostetud sel kuul"
  (top 5 toodet jooksva kuu müüdud tükkide järgi, tagasivõetud ostud välja arvatud; viib müügiaruandesse).
  Valmis, kui: näitajad klapivad testandmetega.
  Tehtud: `DashboardDto` — `openDebtCents`, `debtorCount` (positiivsed võlasummad, **k.a mitteaktiivsed
  liikmed**), `pendingPaymentCount`, `pendingPaymentCents`, `lowStockCount` (laoseis 0…hoiatustase),
  `negativeStockCount` (< 0), `stockToCheck` (`LOW`/`NEGATIVE`, negatiivsed ees; ainult müügil tooted),
  `largestDebts` (top 5, `active = false` = endine liige), `month` + `topProducts` (top 5 tükkide järgi, kuu
  Tallinna ajas). Kõik arvutab andmebaas. Testid võrdlevad näitajaid enne ja pärast oma ridu (arenduse
  andmetest sõltumata). "Tulevad üritused" lisandub ürituste taskiga (B28).

- [x] **B19 · Müügiaruanne** (S) — pärast B11
  `GET /api/admin/reports/sales?from=YYYY-MM-DD&to=YYYY-MM-DD`: müüdud tükid ja tulu toote kaupa,
  enim müüdud ees, tagasivõetud ostud välja arvatud, kokkuvõte all. `from`/`to` on kalendripäevad
  Tallinna ajas, mõlemad kaasa arvatud (ost kell 00:30 läheb uuele päevale); `from` > `to` → 400.
  Kogused osturidadelt (`purchase_line` `COMPLETED` ostudel), tulu = kogus × ostuhetke hind.
  Valmis, kui: päeva piirid (Tallinna kesköö), tagasivõetud ost, järjestus ja vale vahemik on testitud.
  Tehtud: mõlemad kuupäevad valikulised (`from` puudub → esimesest müügist, `to` puudub → täna); `from` > `to`
  → 400 `142`, vigane kuupäev → 400 `104`. Vastus `{from, to, months, products:[{productId, name, active, quantity,
  revenueCents, costCents, marginCents, unitsWithoutCost, months:[{month, quantity}]}], totalQuantity,
  totalRevenueCents, totalCostCents, totalMarginCents, unitsWithoutCost}`: müüdud tooted tükkide järgi, siis
  aktiivsed müümata tooted nulliga (peidetud müümata välja). Nimi on toote praegune nimi.
  **Ostuhind ja marginaal** (kasutaja otsus): uus `product.cost_cents` (admin määrab toote vormis, valikuline,
  liikmele ei näidata) ja `purchase_line.unit_cost_cents` (ostuhind müügi hetkel, kopeeritakse ostul). Kulu =
  rea ostuhind, selle puudumisel toote praegune ostuhind; kui ka see puudub, on toote `costCents`/`marginCents`
  null ja tükid lähevad `unitsWithoutCost`-i (kokkuvõtte kulu/marginaal ainult teadaoleva ostuhinnaga toodetest).
  Muudatusskript `2026-11-26_ostuhind.sql`; tarne ühiku hind ostuhinda ei muuda.

## Verstapost 6 — Tasud ja arved

- [x] **B22 · Liikmemaks taseme kaupa** (S) — pärast B04, B27
  `MembershipFee` entiteet (tase, kuu, summa). `GET /api/admin/fees` → praegune tasu taseme
  kaupa + ajalugu. `POST /api/admin/fees` `{validFrom: "YYYY-MM", fees:[{levelId, amountCents ≥ 0}]}`:
  kuu peab olema tulevikus või jooksev kuu, kui selle eest pole veel tasu võetud; tasemel on
  selle kuu rida juba olemas → `ForbiddenException`. `feeFor(level, month)` = hiliseim
  `valid_from` ≤ kuu, muidu 0.
  Valmis, kui: ajaloo otsing taseme kaupa, tasudeta tase, kuu reeglid ja 0 € on testitud.
  Tehtud: `GET` → kõik tasemed järjekorras: `{levelId, name, active, currentAmountCents, upcoming, history}`
  (`upcoming` = lähim plaanitud muudatus või null; `history` uuemad ees, plaanitud read k.a; kuud kujul "YYYY-MM").
  `POST` → 200 sama vaatega; ainult osa tasemeid on lubatud, kõik salvestatakse või mitte midagi.
  Möödunud kuu → 403 `139`; kuu, mille eest sellelt tasemelt on juba tasu võetud → 403 `140` (kontroll taseme kaupa,
  nii et uuele/tasuta tasemele saab jooksva kuu tasu panna). Sama kuu uuesti salvestamine **asendab** rea, kuni seda
  kuud pole sellelt tasemelt võetud (vale summa saab parandada). Summa 0–10 000 €; sama tase kaks korda → 400
  (`fieldErrors.levelIdsUnique`); tundmatu tase → 404. Salvestamine lukustab tasemete read.
  `MembershipFeeService.feeFor(levelId, month)` B23 jaoks.

- [x] **B23 · Kuine tasutöö** (M) — pärast B10, B17, B22 (tasemete tasud)
  `MembershipChargeService.chargeMonth(month)`: iga aktiivse, tasust vabastamata liikme kohta,
  kes on loodud enne kuud ja kellelt pole veel tasu võetud, võtab `feeFor(member.level, month)`
  (0 → jätab vahele), kirjutab `membership_charge` (tasemega) + ühe `MEMBERSHIP_FEE` rea
  `AccountService.post` kaudu (`created_by` null), üks transaktsioon liikme kohta.
  `@Scheduled` iga päev kell 06:00 (Europe/Tallinn) ja üks kord käivitumisel jooksva kuu jaoks.
  Unikaalne `(member_id, month)` kaitseb paralleelse jooksu eest. Ajaloo kirjeldus:
  "Liikmemaks · oktoober 2026".
  B22-st: tasu loetakse **tasustatava kuu** järgi (`feeFor(level, month)`), mitte tänase tasu järgi — järeletehtud
  vana kuu saab selle kuu tasu, tasu tõus ei muuda varasemaid kuid. Loe taseme tasu taseme rea lukuga (sama, mida
  `POST /api/admin/fees` võtab), et samal ajal salvestatav uus tasu ei jääks poolikult kehtima.
  Valmis, kui: fikseeritud `Clock`-iga testid katavad 1. kuupäeva, hilisema järeletegemise,
  kaks jooksu (topelttasu pole), eri tasemetelt eri summad, vabastatud/mitteaktiivsed/uued
  liikmed vahele jäetud, tasu 0 ei kirjuta midagi, invariandid kehtivad.
  Tehtud: `MembershipChargeService.chargeMonth(month)` (iga liige oma transaktsioonis, viga logitakse ja järgmine
  jooks proovib uuesti; logirida `Monthly fees run: month, charged, skipped, failed`) ja `chargeMember(memberId,
  month)`: liikme rida lukus → tingimused uuesti → taseme rida jagatud lukuga → `feeFor(level, month)`.
  `MembershipChargeScheduler`: käivitumisel + iga päev 06:00 (Europe/Tallinn) **ainult jooksev kuu**; seade
  `revkassa.membership-fees.job-enabled` (testides `false`, sest testid kasutavad arenduse andmebaasi).
  "Loodud enne kuud" = `created_at` < kuu algus Tallinna ajas. Liige, kes muutub kuu keskel tasustatavaks
  (taasaktiveeritud, vabastus eemaldatud, tasemele pandi jooksva kuu tasu), saab järgmisel päeval terve kuu tasu —
  admin saab selle B24-ga tühistada. `account_entry.membership_charge_id` on nüüd seos (`MembershipCharge`),
  ajalugu näitab "Liikmemaks · november 2026". Testid kuuga parameetrina (fikseeritud kella konteksti pole vaja).

- [x] **B24 · Tasude nimekiri ja tühistamine** (S) — pärast B23
  `GET /api/admin/fees/charges?month=YYYY-MM` (liige, summa, staatus, kokkuvõtted).
  `POST /api/admin/fees/charges/{id}/waive` `{note}` (kohustuslik) → `WAIVED` +
  `MEMBERSHIP_FEE_WAIVER` rida summaga +summa. Teist korda → `ForbiddenException`.
  Valmis, kui: tühistamine, topelt-tühistamine ja invariant on testitud.
  Tehtud: `GET` (`month` valikuline → jooksev kuu) → `{month, charges:[{chargeId, memberId, memberName, levelName,
  amountCents, status, createdAt, waivedAt, waivedByName, waiveNote}], chargedCount, chargedTotalCents, waivedCount,
  waivedTotalCents}` nime järgi; vigane kuu → 400 `104`. `waive` → 200 uuendatud tasuga; märkus kohustuslik (≤ 500),
  liige näeb ajaloos "Liikmemaksu tühistus · november 2026 · <märkus>"; teist korda → 403 `141`; tundmatu → 404.
  Iga kuu ja ka mitteaktiivne liige; tühistus on lõplik (kuu eest ei võeta enam tasu, tagasi ainult parandusega).
  Liikme rida lukustatakse enne. Uus unikaalne indeks `ux_account_entry_membership_charge_id_type`
  (muudatusskript `2026-11-26_tasu-ridade-unikaalsus.sql`).

(B25 · E-kirjade saatmine on verstapostis 1, sest parooli lingid vajavad seda.)

- [x] **B26 · Arved** (M) — pärast B14, B17, B25, B39
  `Invoice` entiteet. `GET /api/admin/invoices/candidates`: liikmed saldoga < 0, e-post,
  viimase arve kuupäev. `GET /api/admin/invoices/preview?memberId=`.
  `POST /api/admin/invoices` `{memberIds}`: liikme kohta oma transaktsioon: järgmine number
  `YYYY-NNNN`, summa = −saldo, maksetähtaeg, lihttekstiga **eestikeelne** sisu (võlg, read
  eelmisest arvest või viimased 60 päeva, saaja ja IBAN `organisation` tabelist, selgitus "Arve <number>"; `et-EE` raha ja
  kuupäevad, eestikeelsed kuunimed), saada, salvesta `SENT` või `FAILED` + viga;
  tagastab tulemuse liikme kaupa. Saldo ≥ 0 → vahele jäetud koos põhjusega.
  `GET /api/admin/invoices?memberId=`, `POST /api/admin/invoices/{id}/resend` (ainult
  `FAILED`, sama number). Saldod ei muutu kunagi.
  Valmis, kui: võlts-`Mailer`-iga testid katavad numeratsiooni üle aastavahetuse, ebaõnnestunud
  aadressi, mis teisi ei peata, vahelejätmise põhjused, uuesti saatmise ja kirja sisu.
  Tehtud (kokku lepitud enne ehitamist):
  - (Muudetud B64-s: read on lahtised nõuded ja baar, mitte saldo ajalugu.) Read algavad viimasest **SENT** arvest, kuid mitte varem kui 60 päeva tagasi (`FAILED` arve algust ei nihuta).
    Kirjas on **Algsaldo** (saldo perioodi alguses) + read + **Lõppsaldo** (= võlg), nii et read summeeruvad;
    ridade tekst on sama mis liikme saldo ajaloos (`AccountEntryService`).
  - Number: `YYYY-NNNN` Tallinna aja aasta järgi, `organisation` rea lukuga (kaks adminit ei saa sama numbrit);
    üks transaktsioon liikme kohta (number → saatmine → staatus), ebaõnnestunud kiri hoiab oma numbri.
  - `candidates`: kõik negatiivse saldoga liikmed, **ka mitteaktiivsed** (`active`), suurim võlg ees;
    `lastInvoiceAt`/`lastInvoiceStatus` (uusim arve) ja `defaultSelected` (pole viimase 7 päeva jooksul SENT arvet;
    ainult vaikevalik, saatmisel ei jõustata).
  - `POST` `{memberIds}` 1–200, kordused üks kord; tulemus liikme kaupa `SENT` / `FAILED` (arve + `error`) /
    `SKIPPED` + `skipReason` `NOT_IN_DEBT` | `MEMBER_NOT_FOUND` | `ERROR` (ootamatu viga, midagi ei salvestatud).
  - Saaja nimi või IBAN seadmata → 404 `131` enne ühegi kirja saatmist (nagu B15).
  - `preview` → `{number, amountCents, dueDate, to, subject, body}`; number on järgmine vaba, mitte reserveeritud;
    võlata liige → 403 `146 MEMBER_NOT_IN_DEBT`.
  - `resend`: ainult `FAILED` (muidu 403 `147 INVOICE_ALREADY_SENT`); sama number, summa, tähtaeg ja read, aga
    liikme **praegusele** e-postile (`email_to` uueneb); kui liige on vahepeal tasunud → 403 `146`. Vastus on arve
    (200) ka siis, kui saatmine uuesti ebaõnnestub.
  - `GET /api/admin/invoices?memberId=&page=`: `memberId` valikuline, 20 lehel, uuemad ees.
  - Kirja pealkiri "Arve 2026-0004 · <ühingu nimi>". Logides ainult id-d ja number, mitte aadress ega summa.

## Verstapost 7 — Üritused

- [x] **B27 · Liikmetasemed** (S) — pärast B17
  `MembershipLevel` entiteet. `GET/POST/PUT /api/admin/levels` (nimi unikaalne tõstutundetult,
  järjekord, aktiivne). Kasutusest mahavõtmine jätab liikmed alles; kustutamine ainult kasutamata
  tasemel (muidu `ForbiddenException`). `member.level_id` liikmete halduses; uus liige saab
  esimese aktiivse taseme.
  Valmis, kui: unikaalne nimi, mahavõtmine vs kustutamine ja vaiketase on testitud.
  Tehtud: `GET` (järjekorras, `MembershipLevelDto`: levelId, name, sortOrder, active, memberCount = aktiivsed liikmed,
  deletable), `POST {name}` → 201 (aktiivne, viimaseks), `PUT /{id} {name, sortOrder, active}`, `DELETE /{id}` → 204.
  Vead: nimi võetud (tõstutundetult) → 403 `135`; kasutusel (liige, k.a mitteaktiivne, kuutasu, tasurida, ürituse
  tasu või osaleja) → 403 `136`; viimast aktiivset taset ei saa maha võtta ega kustutada → 403 `137` (aktiivsed
  read lukustatakse). Liikmete halduses `levelId` (loomisel valikuline → esimene aktiivne `sortOrder` järgi,
  muutmisel kohustuslik); mitteaktiivne tase → 403 `138`, v.a liikme praegune tase. `AdminMemberDto`-s
  `levelId` + `levelName`. Tasemel pole `version`-it: samaaegsel muutmisel jääb viimane salvestus.

- [x] **B28 · Üritused** (M) — pärast B27
  B18-st: ülevaate kaart "Tulevad üritused" (nimi, aeg · koht, osalejate arv) lisa `DashboardDto`-sse siin.
  `Event` + `EventLevelFee` entiteedid. `GET/POST /api/admin/events`, `GET/PUT
  /api/admin/events/{id}` (detail tasudega taseme kaupa, osalejate arv, eelarve kokkuvõtted),
  `PUT /api/admin/events/{id}/fees`. `CLOSED`/`CANCELLED` üritused on ainult loetavad
  (`ForbiddenException`).
  Valmis, kui: CRUD, tasutabel, staatusereeglid ja optimistlik lukk on testitud.
  Tehtud (kokku lepitud enne ehitamist):
  - `EventParticipant` entiteet on olemas ainult lugemiseks (osalejate arv ja `feeIncomeCents` = aktiivsete
    osalejate `fee_cents` summa); lisamine/eemaldamine B29-s. Eelarve kokkuvõtted tulevad detaili B30-s.
  - `GET` nimekiri ilma lehtedeta: `DRAFT`/`PUBLISHED` ees (varaseim enne), siis teised (uuemad ees);
    `EventSummaryDto` {eventId, name, startsAt, location, status, signupOpen, participantCount, feeIncomeCents}.
  - `POST {name ≤100, startsAt, location ≤100, description ≤2000}` → 201 detailiga; `DRAFT`, registreerimine
    suletud, kõik tasud 0; minevikus algusaeg on lubatud. Kustutamise endpointi pole (tühista).
  - `PUT {id} {name, startsAt, location, description, signupOpen, version}`; staatust siin ei muudeta.
  - `PUT {id}/fees {periods:[{validFrom (null = algusest), fees:[{levelId, amountCents 0..1 000 000}]}], version}`
    **asendab kogu tabeli** (hinnaperioodid, puuduv tase = 0; ka 0 € read salvestatakse, et periood säiliks);
    perioodis kordus → 400 `periods[n].levelIdsUnique`, kaks perioodi samal päeval → 400 `periodStartsUnique`,
    tundmatu tase → 404; tõstab ürituse `version`-it (ürituse rida uuendatakse enne tasusid → paralleelne 409).
  - Detail `EventDto`: lisaks `editable`, `createdByName`, `version`, `feePeriods` [{validFrom, fees: [{levelId,
    levelName, levelActive, amountCents}]}] — "algusest" periood alati esimesena; tasemed: kõik aktiivsed ja
    mitteaktiivsed ainult > 0 tasuga.
  - Staatused (muudetud pärast B28 ülevaatust, skeemimuudatus `2026-11-26_uritused-avaldamine-ja-hinnaperioodid`):
    `DRAFT` → `POST {id}/publish` → `PUBLISHED`; `POST {id}/unpublish` tagasi mustandiks ainult ilma aktiivsete
    osalejateta (403 `151`), suleb registreerimise; topeltavaldamine 403 `149`, mitteavaldatud 403 `150`.
    `signupOpen = true` ainult `PUBLISHED` üritusel (403 `150`, andmebaasis `CHECK`).
  - `CLOSED`/`CANCELLED` → `PUT`, `PUT fees`, publish/unpublish 403 `148 EVENT_NOT_EDITABLE`. Automaatset sulgemist pole.
  - Ülevaade: `upcomingEvents` — kuni 3 `DRAFT`/`PUBLISHED` üritust alates praegusest, varaseim ees, staatuse ja
    osalejate arvuga.

- [x] **B29 · Osalejad ja ürituse tasud** (L) — pärast B10, B28
  `POST /api/admin/events/{id}/participants {memberIds}` (1–200, kordused üks kord; `DRAFT`/`PUBLISHED`):
  liikme kohta kopeeri tase ja tasu **liitumise päeva hinnaperioodist** (Tallinna kuupäev), saldo ei muutu;
  üks transaktsioon, ürituse rida lukustatakse esimesena. Tundmatu liige → 404 (midagi ei lisata); mitteaktiivne
  (`MEMBER_NOT_ACTIVE`) ja juba aktiivne (`ALREADY_PARTICIPANT`) → vahele jäetud; `REMOVED` rida taas `ACTIVE`-iks
  uue liitumisaja, taseme ja tasuga, `charged_at = null`. Vastus: `{event: <ürituse detail>, skipped: [{memberId, reason}]}`.
  `POST …/charge` ("Võta tasud", ainult `PUBLISHED`): kõigile aktiivsetele `charged_at = null` osalejatele
  `EVENT_FEE` (kui > 0) ja `charged_at`; korduv vajutus võtab ainult hiljem lisatutelt.
  `PUT …/participants/{memberId}/fee {feeCents, note}`: enne võtmist muutub ainult `fee_cents`; pärast võtmist
  kirjutatakse vahe (`EVENT_FEE` või `EVENT_FEE_REVERSAL`, märkusega).
  `DELETE …/participants/{memberId}` → `REMOVED` (+ `EVENT_FEE_REVERSAL`, kui tasu oli võetud); juba eemaldatud →
  403 `PARTICIPANT_NOT_ACTIVE` (152; ka tasu muutmisel), pole osaleja → 404. Suletud/tühistatud üritusel kõik
  osalejamuudatused → 403 `EVENT_NOT_EDITABLE` (148); "Võta tasud"/sulgemine mustandil → 403 `EVENT_NOT_PUBLISHED` (150).
  `note` on valikuline (≤ 500) ja läheb ainult pärast võtmist kirjutatud reale.
  `POST …/close` (ainult `PUBLISHED`): võtab järelejäänud tasud, `CLOSED`, registreerimine kinni.
  `POST …/cancel` (`DRAFT`/`PUBLISHED`): kõik aktiivsed `REMOVED`, võetud tasud tagasi, `CANCELLED`.
  Detaili lisandub `participants` [{memberId, displayName, levelName, feeCents, status, charged, selfSignup,
  addedByName, addedAt, removedAt}] (aktiivsed nime järgi, siis eemaldatud) ning `unchargedCount`/`unchargedCents`.
  `account_entry.event_participant_id` seos entiteediks; ajaloos "Ürituse tasu · <üritus>" ja
  "Ürituse tasu tagastus · <üritus>" (+ märkus).
  Valmis, kui: lisamine hinnaperioodi järgi, vahelejätmised, eemaldamine enne/pärast võtmist, uuesti lisamine,
  tasu võtmine (ka korduv), tasu muutmine enne/pärast võtmist, tasu 0, sulgemine, tühistamine, osaleja invariant ja
  saldo invariant on testitud.

- [x] **B30 · Ürituse eelarve** (S) — pärast B28
  `EventBudgetLine` entiteet, CRUD `/api/admin/events/{id}/budget-lines` all; kokkuvõtted
  kategooria kaupa (planeeritud, tegelik), tasudest laekuv ja tulemus ürituse detailis.
  Otsused (eelvaade 2026-11-27):
  - Ainult `CANCELLED` üritusel on eelarve loetav (muutmine → 403 `EVENT_NOT_EDITABLE` 148); `CLOSED` üritusel saab
    ridu edasi muuta, sest tegelikud summad tulevad tšekkidelt sageli pärast sulgemist.
  - Tasudest laekuv = kõigi aktiivsete osalejate tasude summa (võetud või mitte), sama mis `feeIncomeCents`.
  - Kaks tulemust: `plannedResultCents` = laekuv − Σ planeeritud; `actualResultCents` = laekuv − Σ täidetud tegelikud;
    lisaks `missingActualCount` (read, mille tegelik summa on tühi). Ürituste nimekirja kaart saab mõlemad tulemused.
  - Kõik CRUD vastused tagastavad terve eelarve (read kategooriate kaupa fikseeritud järjekorras, kategooriate ja
    kogusummad); sama `budget` objekt on ürituse detailis. Uus rida läheb oma kategooria lõppu; `source` (`MANUAL`
    vaikimisi, `AI` B32 jaoks) määratakse ainult loomisel. Kirjeldus 1–200, summad 0–10 000 €, märkus ≤ 500.
  Valmis, kui: puuduvate tegelike summadega kokkuvõtted ja ainult loetavad olekud on testitud.

- [x] **B33 · Liikme registreerumine** (S) — pärast B29
  `event.signup_open` (admin muudab). `GET /api/events`: eelseisvad `PUBLISHED` üritused ja üritused, kus liige
  osaleb; igaühel `signupOpen`, oma tasu (taseme ja tänase hinnaperioodi järgi; registreerunul tema kopeeritud
  tasu), järgmine hinnatõus (kuupäev + summa, kui on), osalejate arv, `signedUp`, kas tasu on võetud.
  `POST /api/events/{id}/signup`: ainult `PUBLISHED` + avatud (muidu `ForbiddenException`), mitte juba aktiivne
  (`ForbiddenException`); sama service nagu admini lisamisel, `added_by` = liige; saldo ei muutu enne tasude
  võtmist. Liikmel tühistamise endpointi pole.
  Otsused (eelvaade 2026-11-27):
  - Nimekiri: `PUBLISHED` üritused alates tänasest (Tallinna kuupäev), `PUBLISHED` möödunud üritused, kus liige on
    aktiivne osaleja (kuni admin need sulgeb), ning liikme 10 viimast `CLOSED` üritust, kus ta oli aktiivne.
    `DRAFT` ja `CANCELLED` ei paista kunagi; mustand või tundmatu id signupis → 404 (101).
  - Kaardil: nimi, algus, koht, kirjeldus, `status`, `signupOpen`, `participantCount`, `signedUp`, `charged`,
    `feeCents` (registreerumata: taseme summa tänases hinnaperioodis; registreerunul kopeeritud tasu) ja
    `nextFee {validFrom, feeCents}` — järgmine hinnaperiood, kus tema taseme summa muutub (registreerunul null).
  - Registreeruda saab ainult **parooliga sessioonis**; PIN-sessioon (baaritahvel) → 403 `SIGNUP_NEEDS_PASSWORD`
    (155), nimekirja näeb ka PIN-iga.
  - Registreerimine järgib ainult admini lülitit (ka pärast algusaega): mitte `PUBLISHED` või suletud → 403
    `SIGNUP_CLOSED` (153); juba aktiivne → 403 `ALREADY_SIGNED_UP` (154).
  - Admini eemaldatud liige (`REMOVED`) võib ise uuesti registreeruda nagu uus: rida taas `ACTIVE`, tänane tase ja
    tasu, `charged_at = null`, `added_by` = liige.
  - Ürituse rida lukustatakse esimesena (nagu B29); vastus on uuendatud kaart.
  Valmis, kui: avatud/suletud/tühistatud, topeltregistreerumine, tasu taseme järgi ja see, et
  liige ei saa end eemaldada (route'i pole; admini DELETE töötab), on testitud.

## Verstapost 8 — AI abiline (valikuline)

- [x] **B31 · Abilise klient** (M) — pärast B30
  Lisa `com.google.genai:google-genai`. `EventAssistant` liides (`infrastructure/ai/`);
  `GeminiEventAssistant`, kui `GOOGLE_API_KEY` on seatud (mudel `revkassa.ai.model`,
  vaikimisi `gemini-3.5-flash-lite`, max tokenid ja aegumine konfiguratsioonist), muidu
  `DisabledEventAssistant`. `GET /api/admin/assistant/status`.
  Otsused (eelvaade 2026-11-27; teenusepakkuja vahetatud Anthropicult Google Geminile samal päeval):
  - SDK `com.google.genai:google-genai:2.6.0` (vajab Java 17+, projektis 21). Abiline lülitub sisse **ainult**
    selgesõnaliselt seatud `GOOGLE_API_KEY`-ga (`revkassa.ai.api-key=${GOOGLE_API_KEY:}`); klient ehitatakse
    `Client.builder().apiKey(...)`-ga, mitte argumentideta `new Client()`-iga, mis loeks keskkonda ise.
  - `EventAssistant`: `isEnabled()` ja `ask(systemPrompt, userPrompt)` → vastuse tekst + tokenite arv.
    `DisabledEventAssistant.ask` keeldub (võrku ei minda kunagi).
  - Seaded (`application.properties`, üle kirjutatavad): mudel `gemini-3.5-flash-lite` (stabiilne; Google soovitab
    uutele projektidele seda või Gemini 4 Hydrogenit), `max-output-tokens` 4000, aegumine 60 s, kordusi 1
    (UI: "Abiline ei vastanud").
  - Vastuse kuju `{answer, suggestedLines:[{category, description, plannedCents}]}` nõutakse JSON-režiimiga
    (`responseMimeType("application/json")` + `responseSchema`); B32 jätab siiski "vigane JSON → ainult tekst"
    varulahenduse (vastus võib tokenilimiidil katkeda).
  - Andmekasutus (Gemini API tingimused, kehtivad 23.03.2026): tasuta kvoodi päringuid võib Google kasutada toodete
    parendamiseks ja inimesed võivad neid lugeda; arveldusega Cloudi projekti (tasuline) päringuid mitte. EMP
    kasutajatele kehtivad tasulise teenuse reeglid ka tasuta kvoodile. Kasutajal on arveldusega (ettemaksuga) projekti
    võti → tasuline teenus. Prompt ei sisalda niikuinii isikuandmeid (B32).
  - Kui ettemaks saab otsa, vastab API veaga: abiline näitab "Abiline ei vastanud" (staatus jääb `enabled: true`,
    sest võti on seatud); logisse läheb veakood ilma promptita, et admin näeks põhjust.
  - Logi: käivitusel ainult "sees/väljas, mudel"; võtit, prompti ega vastust ei logita kunagi.
  - Testid ainult võlts-abilisega; päris API-t testides ega kontrollimisel ei kutsuta.
  Valmis, kui: võtmega/võtmeta valitakse õige bean; võtmeta → staatus `{enabled: false}`.

- [x] **B32 · Ürituse abilise endpoint** (M) — pärast B31
  `POST /api/admin/events/{id}/assistant {kind, question}`. Eestikeelne prompt ehitatakse
  ainult ürituse nimest, kuupäevast, osalejatest taseme kaupa, eelarveridadest ja küsimusest —
  **ilma liikmete nimede, e-posti ja saldodeta**. Küsib JSON-i `{answer, suggestedLines:[{category,
  description, plannedCents}]}`; vigane JSON → ainult vastuse tekst. 20 päringut admini kohta
  päevas (mälus), logi kes/millal/tokenid, mitte kunagi prompti. Ettepaneku vastuvõtmine
  kasutab tavalist eelarverea POST-i `source: AI`-ga.
  Otsused (eelvaade 2026-11-27):
  - `kind`: `BUDGET` | `QUANTITIES` | `RECIPE` | `QUESTION`; `question` ≤ 1000 märki, kohustuslik ainult `QUESTION`-il.
    `RECIPE`: roa valib Gemini (küsimus on valikuline soov), inimeste arv = aktiivsete osalejate arv; kui osalejaid
    pole, palutakse retsept 10 inimesele ja prompt ütleb seda.
  - Promptis: ürituse nimi, algus, **kirjeldus**, aktiivsete osalejate arv taseme kaupa ja kokku, eelarveread
    (kategooria, kirjeldus, planeeritud, tegelik) ja küsimus. **Ei saadeta:** asukohta, eelarveridade märkusi, liikmete
    nimesid, e-posti, saldosid ega seda, kes osaleb. Test kontrollib prompti ürituse päris osalejate andmete vastu.
  - Vastus: `{answer, suggestedLines, structured, remainingToday}`. Vigane JSON → `answer` = toortekst,
    `suggestedLines` tühi, `structured: false`. Ettepanekud puhastatakse: vigased (tundmatu kategooria, tühi
    kirjeldus, summa < 0 või > 10 000 €) jäetakse välja, kirjeldus ≤ 200 märki, kuni 10 rida.
  - Päevalimiit 20 admini kohta Tallinna päevas (mälus): loetakse iga Geminile saadetud päring (ka ebaõnnestunud ja
    aegunud, sest needki võivad maksta); enne saatmist tagasi lükatud (valideerimine, tühistatud üritus, abiline
    väljas) ei loe. Üle limiidi → 429 `ASSISTANT_DAILY_LIMIT` (158), `Retry-After` Tallinna keskööni.
  - Tühistatud üritus → 403 148 (nagu eelarve); abiline väljas → 503 156; Gemini viga → 503 157.
  - Logi: admini id, ürituse id, `kind`, sisend- ja väljundtokenid; prompti ega vastust mitte kunagi.
  - Kaitsed (lisatud eelvaate järel): (1) vaba tekst (kirjeldus, eelarveridade kirjeldused, küsimus) on promptis
    märgendite vahel ja süsteemiprompt ütleb, et see on ainult andmed, mitte juhised; märgendite endi tekst
    eemaldatakse vabast tekstist; (2) ainult selle ürituse planeerimine eesti keeles, muu peale üks lause keeldumist;
    (3) summad on hinnangud, hindu ei leiutata, oletus öeldakse välja; (4) F26 näitab vastust ainult lihttekstina.
    Teist "nõuandja" mudelit ei kasutata: üks päring, tööriistu pole, admin kinnitab iga ettepaneku ise.
  Valmis, kui: võlts-abilisega testid kontrollivad, et prompt ei sisalda isikuandmeid, JSON-i
  varulahendust, päevalimiiti ja väljalülitatud olekut.

## Verstapost 9 — Väljalase

- [x] **B20 · Üks jar** (S) — kui frontend on olemas
  Gradle task ehitab `frontend/` ja kopeerib `dist/` jar-i staatilistesse ressurssidesse;
  tundmatud mitte-`/api` teed suunatakse `index.html`-ile.
  Valmis, kui: `./gradlew bootJar` + `java -jar` serveerib UI-d ja API-t.
  Tehtud: `build.gradle` ülesanded `npmInstall` (`npm ci` ainult siis, kui `node_modules` puudub) ja `buildFrontend`
  (`npm run build`); ainult `bootJar` sõltub neist ja pakib `frontend/dist` → `BOOT-INF/classes/static` (testid ja
  `bootRun` ei vaja Node'i; `-PskipFrontend` jätab vahele). `infrastructure/config/FrontendConfig`: laiendita tee =
  rakenduse route → `index.html` (sügavlingid), fail → fail või 404; `api/`, `actuator`, `swagger-ui`, `v3/api-docs`
  ei saa kunagi `index.html`-i. `/assets/**` vahemälus 1 aasta (`immutable`), muu `no-cache`. `/` on Spring Booti
  welcome page (forward `index.html`-ile). Testid `FrontendConfigTest` (test-classpath'il väike `static/index.html`);
  `RestExceptionHandlerTest.unavailablePathTest` kasutab nüüd laiendiga teed.

- [x] **B21 · Käivitamine ja varukoopiad** (S)
  Tootmise profiil (saladused keskkonnast, k.a SMTP parool ja `GOOGLE_API_KEY`, turvalised
  küpsised k.a `REVKASSA_DEVICE`, `revkassa.app-url` HTTPS aadressiga), systemd unit, öine `pg_dump` taastamise kontrolliga. Tootmise andmebaas luuakse
  `2_create.sql`-iga (ilma `3_import.sql`-ita), hilisemad muudatused `docs/database/muudatused/`
  skriptidega. Dokumenteeri kausta `docs/`.
  Otsused (eelvaade 2026-11-27):
  - Väike Linuxi VM (Ubuntu 24.04, Java 21, PostgreSQL 16 samas masinas), rakendus systemd teenusena eraldi
    kasutajana `revkassa`; saladused failis `/etc/revkassa/revkassa.env` (õigused 0600), mitte repos.
  - Cloudflare Tunnel (`cloudflared`): serveris pole avatud porte, HTTPS teeb Cloudflare; rakendus kuulab ainult
    `127.0.0.1:8080`. Päris kliendi IP (parooli lukustus IP kaupa, B05) võetakse `CF-Connecting-IP` päisest ja
    ainult siis, kui päring tuleb localhostist (tunnel); mujalt tulnud päist ei usaldata.
  - Tootmise profiil `prod`: turvalised küpsised, `revkassa.app-url` peab olema `https://`, SMTP kohustuslik
    (paroolilingid), Swagger ja API docs väljas, actuatorist ainult `health`.
  - Varukoopiad: öine `pg_dump` (systemd timer), krüpteeritakse `age`-ga (avalik võti serveris, privaatvõti ainult
    admini käes väljaspool serverit), 14 päeva serveris, koopia Cloudflare R2-sse (`rclone`, säilitus R2
    elutsükli reegliga). Taastamise kontroll igal ööl ajutisse andmebaasi + saldo invariandi päring; viga →
    e-kiri adminile sama SMTP kaudu.
  - Repos kaust `deploy/` (systemd failid, skriptid, keskkonnafaili näide, cloudflared näide) ja juhendid
    `docs/tootmine/` (paigaldus, uuendamine, varukoopiad ja taastamine). Kontrollitakse lokaalselt: prod profiil
    käivitub vajalike seadetega ja keeldub ilma; varukoopia ja taastamise kontroll arendusbaasi vastu (R2 üleslaadimine
    kuivkäivitusena).

## Verstapost 10 — Täiendused (30.11.2026)

- [x] **B41 · Viimased ostud ülevaatel** (S) — pärast B18
  `GET /api/admin/dashboard` lisab `recentPurchases`: viimased 10 ostu (ka tühistatud) — aeg, liige, read
  (`quantity`, `name`), summa, olek, makseviis.

- [x] **B42 · Toote pilt** (M) — pärast B07
  Admin laeb toote pildi üles (`PUT /api/admin/products/{id}/image`, multipart, JPEG/PNG/WebP, kuni 5 MB) ja
  saab selle eemaldada (`DELETE`). Server vähendab pildi ruuduks (max 240×240, JPEG) ja hoiab seda andmebaasis
  (tabel `product_image`, nii et varukoopia sisaldab pilte). `GET /api/products/{id}/image` (sisselogitud liige)
  serveerib pildi `ETag`-i ja vahemäluga; toote DTO-des `imageVersion` (null = pilti pole), mida UI paneb URL-i.

- [x] **B43 · Sularahamakse ja kassa** (M) — pärast B11, B12
  Ostul `paymentMethod`: `BALANCE` (vaikimisi) või `CASH`. Sularahaostu korral liikme saldo ei muutu; summa
  läheb uude pearaamatusse `cash_movement` (ainult lisatav: `SALE`, `SALE_REVERSAL`, `WITHDRAWAL`, `DEPOSIT`,
  `CORRECTION`, märgiga summa). Kassa jääk = ridade summa. Tühistatud sularahaost → `SALE_REVERSAL` (raha
  tagastatakse kassast). Admin: `GET /api/admin/cash` (jääk + read lehtedena), `POST /api/admin/cash/movements`
  (väljavõtt panka, sissemakse, loenduse parandus; kohustuslik märkus). Müügiaruanne sisaldab ka sularahaoste.

- [x] **B44 · Kohustuslik osalemine taseme järgi** (M) — pärast B28, B29
  Üritusel `mandatoryLevelIds` (tabel `event_mandatory_level`), muudetav loomisel ja `PUT`-iga. Avaldamisel
  lisatakse nende tasemete aktiivsed liikmed osalejateks (tasu nende taseme järgi, `selfSignup = false`);
  `POST /api/admin/events/{id}/participants/mandatory` lisab hiljem puuduolevad. Admin saab neid eemaldada.

- [x] **B45 · 35€ klubi** (M) — pärast B22, B24, B29
  Liikmel lipp `flatFeeClub`. Klubi liige maksab liikmemaksu asemel klubitasu (tabel `club_fee`: summa alates
  kuust, admin muudab nagu tasemete tasusid, algväärtus 35 €) ja tema ürituse osalustasu on alati 0 €.
  Kuutasu võtmisel saab klubi liige `membership_charge` rea klubitasuga (märgiga, et see on klubitasu).

## Verstapost 11 — Logid ja valve (01.12.2026)

- [x] **B46 · Tegevuste logi** (L)
  Tabel `audit_log` (ainult lisatav): aeg, tegija (`member` FK + nimi tol hetkel; null = süsteem, nt kuutasude töö),
  kategooria, tegevus, sihtmärk (tüüp, id, nimi), üksikasjad (nt "IBAN EE38… → EE47…", "hind 2,50 → 2,80 €"),
  sisselogimise viis. Kirjutatakse samas transaktsioonis kui muudatus (ebaõnnestunud muudatus logi ei jäta).
  Logitakse **kõik**: ühingu andmed; liikmed (lisamine, muutmine, aktiveerimine, tase, 35€ klubi), PIN-i
  lähtestamine ja muutmine, parooli lingid ja muutmine; saldo muutused, maksed (teatamine, kinnitamine,
  tagasilükkamine, sisestamine), kuutasud ja tühistused, arved; tooted, hinnad, pildid, tarne, inventuur,
  mahakandmine; kassa; üritused, osalejad, tasud, eelarve; tasemed; seadmed; valve kanded; ostud ja tühistused;
  **sisselogimised** (õnnestunud ja ebaõnnestunud, PIN/parool, eraldi transaktsioonis) ja väljalogimised.
  `GET /api/admin/logs` (ainult admin, parooliga): lehtedena uuemad ees, filtrid kuupäevavahemik, tegija,
  kategooria, otsing. Logi algab muudatuse paigaldamisest (vanu sündmusi tagantjärele ei looda).

- [x] **B47 · Valve** (L) — pärast B09, B43, B46
  Seade: tasemed, kelle liikmed näevad valve lehte (tabel `valve_level`, algul Täisliige; adminid alati).
  `GET /api/valve` (lubatud liige, ka PIN-iga): tooted loendamiseks, viimased valve kanded märkustega.
  `POST /api/valve/reports`: märkused ("Märkused viimasest valvest"), valikuliselt õllede loendus (rakendub kohe
  nagu inventuur) ja kassa loendus (rakendub kohe nagu "Lugesin üle"); kõik logitakse (B46).
  `POST /api/valve/session` / `DELETE`: PIN-sessiooni ooteaeg 30 min valve lehel, lahkudes tagasi 1 min.
  Admin: `GET/PUT /api/admin/valve/levels`, valve kanded nimekirjana (`GET /api/admin/valve/reports`).
  `MemberSessionDto.valveAllowed` (sisselogimise vastus ja `/api/me`) ütleb, kas menüüs on "Valve".

## Verstapost 12 — Riiul (01.12.2026)

Ostuvaate nupp on toote enda kujuga: tooted seisavad riiulil kas päris väljalõigatud pildina või joonistatud
pudeli/purgina (kujundus "E · Päris pudelid riiulil", https://claude.ai/artifact/7scK2hcbh3QjgMRjDPykXn).

- [x] **B48 · Toote kuju ja etiketi värv** (S) — pärast B07
  Tootel `shape` (`BOTTLE` | `CAN`, not null) ja `label_color` (`#RRGGBB`, valikuline): nende järgi joonistab
  ostuvaade toote, millel pilti pole. Muudatusskript: olemasolevad tooted `volume_ml` järgi (≥ 500 → `BOTTLE`,
  muidu `CAN`), värv null. Admini toote loomine ja muutmine võtavad mõlemad vastu (värv valideeritakse mustriga,
  suurtähtedeks); `ProductDto` ja `AdminProductDto` tagastavad need. Muutus logitakse (B46: "kuju pudel → purk",
  "etiketi värv – → #2D56A8").

- [x] **B49 · Väljalõigatud tootepilt** (S) — pärast B42
  Üleslaadimisel lõigatakse läbipaistva taustaga pildilt tühjad servad ära (piksel loeb, kui alfa > 24, nagu
  disainis tehtud), siis vähendatakse pikem külg 480 px-ni (seni 240), et pudel oleks tahvlis terav.
  Läbipaistvus jääb (PNG). Läbipaistmatu pilt (JPEG, valge taust) jääb nagu seni: servi ei lõigata.
  Ka paletiga PNG läbipaistvus (A. Le Coq'i saidil 18 pilti 92-st) peab töötama; testis üks RGBA, üks paletiga PNG
  ja üks WebP.
  Olemasolevaid pilte ümber ei töödelda (originaale pole alles): admin laeb vajadusel uuesti üles.

- [x] **B50 · Pildikogu** (M) — pärast B49
  Tabel `image_library`: nimi, otsingunimi (väiketähed, õ/ä/ö/ü/š/ž → o/a/o/u/s/z, arvutab server), pilt (`bytea`,
  töödeldud nagu B49: servad maha, pikem külg 480 px), eelvaade (pikem külg 160 px), `content_type`, lisaja, aeg.
  Admin: `GET /api/admin/image-library?search=&page=` (48 lehel, nime järgi; otsing osasõnaga, täpitähtedest
  sõltumata), `POST` (üks fail korraga, nimi failinimest: `double-bock.png` → "Double Bock"), `PUT /{id}` (nimi),
  `DELETE /{id}`, `GET /{id}/image` ja `GET /{id}/thumbnail` (`ETag`, vahemälu).
  `PUT /api/admin/products/{id}/image/from-library/{libraryImageId}`: **kopeerib** pildi tootele (nagu üleslaadimine,
  `imageVersion` suureneb); kogust kustutamine ega ümbernimetamine tooteid ei muuda. Logitakse (B46): kogusse
  lisamine, nimemuutus, kustutamine; tootel "Lisas toote pildi" üksikasjaga "kogust: Double Bock".
  Pilte repositooriumisse ei panda (autoriõigus, maht): kogu täidetakse admini lehelt.

## Verstapost 13 — Linnad, rollid ja õigused (23.12.2026)

Ühingul on mitu linna, igas oma laekur ja abilaekur. Linna kaupa: tooted (iga linn oma nimekiri), ladu, tarned,
inventuur, valve, kassa, maksed, ühingu andmed (IBAN), liikmemaksud, arved, üritused ja usaldatud baaritahvlid.
Liikmel on kodulinn ja **saldo igas linnas eraldi** (makstakse selle linna IBAN-ile) — nii töötab ühing praegu.
Ühised: liikmed, liikmetasemed (summad linna kaupa), Pildikogu, logid (linnaga, et saaks filtreerida).
Rollid loob admin: roll kehtib ühes linnas või kõigis, õigus on admini leht × `VIEW`/`EDIT`, liikmel võib olla mitu
rolli (õigused liituvad). Rolli lehed vajavad parooliga sisselogimist. `ADMIN` jääb sisseehitatuks (kõik + rollide leht).

- [x] **B51 · Linnad** (M) — pärast B01
  Tabel `city` (nimi unikaalne, `active`). Muudatusskript loob esimese linna ja liikmele `home_city_id` (not null,
  olemasolevad esimesse linna). Admin (ainult `ADMIN`): `GET/POST /api/admin/cities`, `PUT /{id}` (nimi, aktiivne);
  linna ei kustutata. Liikme loomine ja muutmine võtavad kodulinna vastu. Logitakse (B46).
  Valmis, kui: testid katavad loomise, nime unikaalsuse ja kodulinna muutmise.

B52 jagati viieks (23.12.2026). Ühised reeglid: admini päringud võtavad valikulise `cityId` parameetri (puudub →
esimene aktiivne linn, kuni F56 saadab selle alati; tundmatu → 404); oma id-ga kirje (toode, makse, üritus …) võtab
linna kirjelt endalt, mitte päringust, nii et teise linna kirjet ei saa muuta vale `cityId`-ga. Liikme pool: tahvlis on
alati tahvli linn; mujal (telefon, parooliga) valib liige linna (`cityId`, puudub → kodulinn; ainult aktiivne linn).
`stock_movement` linna ei saa: toode ütleb linna. `audit_log.city_id` täidetakse linnaga seotud tegevustel.

- [x] **B52a · Linn päringutes, tahvlid ja ühingu andmed** (M) — pärast B51
  Admini ja liikme linna leidmine (reeglid ülal) ühes kohas. `trusted_device.city_id` (not null, olemasolevad esimesse
  linna): registreerimine admini linnaga, nimekiri linna kaupa, `DeviceDto` linnaga. `organisation` linna kohta
  (`city_id` unikaalne; uue linnaga luuakse rida): `GET/PUT /api/admin/organisation?cityId=`. Liikmele
  `GET /api/cities` (aktiivsed linnad) ja `MemberSessionDto.homeCityId` / `deviceCityId` (tahvlis tahvli linn, muidu null).
  `audit_log.city_id` (valikuline). Seni kuni B52c/B52d/B53: maksejuhis näitab kodulinna IBAN-i; arved, kassa ja
  klubi tasu kasutavad esimese aktiivse linna rida; e-kirjade jaluses ühingu nimi esimesest linnast.
  Valmis, kui: testid katavad linna leidmise (puuduv, tundmatu, mitteaktiivne, tahvel vs telefon), tahvli linna,
  ühingu andmed kahes linnas eraldi ja uue linna ühingu rea.

- [x] **B52b · Tooted, ladu ja ostud linna kaupa** (L) — pärast B52a
  `product.city_id`, `purchase.city_id` (ostu read ainult selle linna toodetest). Admini tooted, tarne, inventuur,
  mahakandmine, müügiaruanne ja töölaua laoosa linna kaupa; liikme tooted, lemmikud ja ost liikme linnas.
  Lemmikud on igas linnas eraldi nimekiri. Töölaual on linna kaupa ka enim müüdud ja viimased ostud (need tulevad
  ostudest). Valve õlleloendus on juba siin liikme/tahvli linna toodetest; valve kassa, kanded ja tasemed B52c-s.
  Valmis, kui: testid tõestavad, et teise linna toodet ei näe, ei osta ega muuda.

- [x] **B52c · Kassa, maksed ja valve linna kaupa** (M) — pärast B52a
  `cash_movement.city_id`, `payment.city_id`, `valve_report.city_id`, `valve_level` linna kaupa (PK `city_id`+`level_id`).
  Kassa saldo, maksete nimekiri ja kinnitamine, valve leht ja seaded linna kaupa; `valveAllowed` liikme linnas.
  (B53 muutis järgmist: makse linn on nüüd liikme valitav.) Liikme teatatud makse läheb kodulinnale, sest seni kuni B53 näidatakse ka makse juhises kodulinna IBAN-i (mõlemad
  loevad linna ühest kohast, `PaymentService.getPaymentCity`; B53 muudab seal). Admini sisestatud makse läheb valitud
  linnale; kinnitamine ja tagasilükkamine linna ei muuda. Töölaua kinnitamata maksed on linna kaupa.
  `valveAllowed` on tahvlis tahvli linna, mujal kodulinna kohta. Uues linnas valvavad ainult adminid, kuni tasemed valitakse.
  Valmis, kui: testid tõestavad, et kassa, maksed ja valve ei segune linnade vahel.

- [x] **B52d · Tasud ja arved linna kaupa** (M) — pärast B52a
  `membership_fee.city_id`, `club_fee.city_id`, `membership_charge.city_id`, `invoice.city_id`. Kuu tasu võetakse
  liikme kodulinna summadega; arved linna kaupa selle linna ühingu andmetega.
  Uues linnas on kõik tasud 0, kuni admin need määrab (senised linnad said muudatusskriptiga senised tasud). Võetud tasu
  ja arve linn ei muutu, kui liige kolib. Igal linnal on oma arvete numeratsioon. (B53 muutis järgmist: igal linnal on oma
  saldo.) Kuni B53 on kogu saldo kodulinna
  võlg: arve saab saata ainult liikme kodulinnast (mujal `NOT_IN_DEBT`), nii et arve IBAN ja teatatud makse on samas
  linnas (`InvoiceService.findBalanceIn` ja `MemberRepository.findDebtors`; B53 muudab seal).
  Valmis, kui: testid katavad kahe linna erinevad tasud ja arve õige IBAN-iga.

- [x] **B52e · Üritused linna kaupa** (M) — pärast B52a
  `event.city_id`; admini üritused ja töölaua üritused linna kaupa. Liige näeb kõigi linnade avaldatud üritusi koos
  linna nimega ja saab igale registreeruda.
  Ürituse linn määratakse loomisel ja ei muutu; muutmine käib ürituse id järgi. Kohustuslik tase (B44) kohustab ainult
  ürituse linna liikmeid (kodulinn): teise linna üritus ei lisa kedagi ega võta tasu ise. Teisest linnast saab ise
  registreeruda või admin lisab. Ürituse tasu läheb ürituse linna saldole (B53).
  Valmis, kui: testid katavad admini linna filtri ja liikme nimekirja linnadega.

- [x] **B53 · Saldo linna kaupa** (L) — pärast B52a–e
  `member.balance_cents` asemel tabel `member_balance` (`member_id`, `city_id`, `balance_cents`, unikaalne paar) ja
  `account_entry.city_id` (not null). Ost läheb seadme linna saldole, makse ja tasud oma linna saldole. Muudatusskript
  tõstab olemasolevad saldod esimesse linna. `/api/me` ja sisselogimise vastus: saldod linna kaupa + seadme linna saldo;
  liikme maksejuhis (B39) näitab selle linna IBAN-i. Admini liikmete nimekiri ja liikme vaade näitavad valitud linna saldot.
  Liikmemaks läheb tasu linna, ürituse tasu ürituse linna ja saldo parandus admini valitud linna saldole; linnade saldod
  ei tasaarveldu. Arve saab saata igast linnast, kellele liige võlgneb (ka pärast kolimist). Makse linn on vaikimisi
  tahvli linn, mujal kodulinn; liige võib valida ka teise linna (ka tahvlis), mitteaktiivse ainult siis, kui tal on seal
  saldo. Muudatusskript annab vanadele ridadele nende ostu/makse/tasu/ürituse linna, parandustele esimese linna.
  Valmis, kui: testid katavad ostu teises linnas (kodulinna saldo ei muutu) ja makse kinnitamise õige linna saldole.

- [x] **B54 · Rollid ja õigused** (M) — pärast B51
  Tabelid `role` (nimi unikaalne, `city_id` valikuline = kõik linnad), `role_permission` (`role_id`, `page`,
  `level` `VIEW` | `EDIT`, unikaalne `role_id`+`page`) ja `member_role` (liige ↔ roll, mitu). Lehtede nimekiri enum'ina
  (`PAYMENTS`, `CASH`, `INVOICES`, `FEES`, `REPORTS`, `PRODUCTS`, `DELIVERY`, `STOCKTAKE`, `VALVE`, `IMAGE_LIBRARY`,
  `EVENTS`, `MEMBERS`, `LOGS`, `DEVICES`, `DASHBOARD`). Ainult `ADMIN`: `GET/POST /api/admin/roles`, `PUT/DELETE /{id}`
  (kasutuses rolli kustutamine võtab selle liikmetelt ära, kinnitab frontend), `PUT /api/admin/members/{id}/roles`.
  Kõik muudatused logitakse (B46).
  Rollil on vähemalt üks õigus ja iga leht ainult üks kord (166); nimi on unikaalne üle linnade (165). `PUT` asendab kogu
  rolli ja vajab `version`-it, mis tõuseb ka ainult õiguste muutmisel. `PUT /members/{id}/roles` saab `{roleIds}` (tühi =
  kõik ära); liikme vastustes on `roles: [{roleId, name}]`. Kustutamise logis on, kellel roll oli. Rollid veel midagi ei ava (B55).
  Valmis, kui: testid katavad rolli loomise õigustega, muutmise, kustutamise ja liikmele määramise.

- [x] **B55 · Õiguste kontroll** (L) — pärast B52a–e, B54
  Parooliga sisselogimisel arvutatakse liikme õigused rollidest: leht → tase ja linnad (`EDIT` sisaldab `VIEW`-d).
  `/api/admin/**` lubatud, kui on vähemalt üks õigus (või `ADMIN`); iga admini kontroller ütleb, mis lehte ja taset
  ta vajab (`GET` → `VIEW`, muutmine → `EDIT`) ning `cityId` peab olema õiguse linnades. Puuduv õigus: 403 koodiga
  `PERMISSION_DENIED`. `MemberSessionDto.permissions`: `[{ page, level, cityIds }]` (admin: kõik). PIN-sessioonil
  õigusi pole (nagu adminil praegu).
  Õigused loetakse igal päringul andmebaasist (mitte ainult sisselogimisel), seega kehtib muudatus kohe. Kontrolleril on
  `@RequiresPermission(leht)` või `@AdminOnly`; ilma märgiseta otspunkt on ainult `ADMIN`-ile. Id-ga päringul (makse, üritus,
  toode, arve, kuutasu, seade) loeb kirje enda linn. Kood `PERMISSION_DENIED` on 167. `permissions` real on ka `allCities`,
  muudetaval lehel on eraldi `VIEW` ja `EDIT` rida. Ainult `ADMIN`: rollid, linnade ja tasemete muutmine, IBAN-i muutmine,
  `ADMIN` rolli andmine ning admini või rolliga liikme andmete, PIN-i ja kutse muutmine. Logi ja liikme ostud said `cityId`
  filtri; ilma selleta (kõik linnad) on vaja kõigi linnade rolli. Lehtede ja otspunktide tabel: PLAN.md "Õigused".
  Valmis, kui: testid tõestavad, et `VIEW`-õigusega roll saab lugeda, aga mitte muuta, teise linna päring on 403 ja
  `ADMIN` pääseb kõikjale.

## Verstapost 14 — Laekuri tabel (28.12.2026)

Eesmärk: laekur saab "Laekuri andmebaas 3.0" asemel kasutada rakendust ja näeb samu numbreid. Arvutusreeglid on failis
[LAEKURI-TABEL.md](LAEKURI-TABEL.md) (allpool "tabel 1" = selle punkt 1); kui task ja see fail lähevad vastuollu, kehtib fail.
Järjekord: B56–B61, siis B65 ja B66 (paralleelne kasutus tabeliga saab alata), siis ülejäänud. Iga task lisab muudatusskripti ja
uuendab `2_create.sql`, DB-MODEL.md ja PLAN.md reegleid. Päris andmeid testidesse ega repositooriumi ei panda.

- [x] **B56 · Liikme laekuri andmed ja tasemed** (M)
  `member`: `register_name` ("Perenimi, Eesnimi", unikaalne, selle järgi sorteeritakse), `main_unit` (`ACTIVE` | `ALUMNI` |
  null), `konvent_city_id`, `residence_city_id` (mõlemad valikulised), `resigned_on` + `resigned` (kuupäev võib olla teadmata),
  `deceased`, `dues_exempt_until`, `repart_exempt_until` (tähtajatu = 9999-12-31), `treasurer_agreement`, `treasurer_comment`,
  `disciplined` (juhtsitud). `flat_fee_club` on tabeli 30-klubi. `email` ja `pin_hmac` võivad olla tühjad: selline liige ei saa
  sisse logida ega kirju, `lower(email)` jääb unikaalseks. `membership_level` = tabeli staatus: `pays_dues` (`ksv!`, `b!vil!`) ja
  `repart_percent` (`ksv!`, `b!vil!` 100, `lihtl!` 50, null = pole repartide nimekirjas).
  Liikme loomine ja muutmine tunneb uusi välju; e-postita loomine ei saada kutset. `fee_exempt` jääb kuni B61-ni.
  Valmis, kui: testid katavad e-postita liikme (sisselogimine, kutse, arve), vabastuse viimase päeva ja tegevkonvendi /
  vilistlaskogu kuuluvuse (tabel 9).
  Tehtud (29.12.2026), skript `2026-12-29_liikme-laekuri-andmed.sql`. Uued väljad on päringus ja vastuses objektis `treasurer`:
  puudub = ei muutu, olemas = asendatakse kõik (nii ei kustuta senine vorm enne F60 midagi). Tasemel samamoodi
  `treasurer: {paysDues, repartPercent}`. Skript lisab puuduvad staatused tasemeteks: `ksv!`, `b!vil!`, `lihtl!`, `reb!`, `vil!`,
  `lihtvil!`, `küll!`; vanad tasemed jäävad alles. E-postita loomine ei anna ka PIN-i, admin saab selle hiljem anda (siis saab liige
  tahvlis sisse). Adminil peab e-post olema (168). E-postita võlgnik on arvete nimekirjas valimata ja jäetakse vahele (`NO_EMAIL`).
  `treasurer` on liikmete nimekirjas ainult sellel, kellel on `MEMBERS` õigus. Reeglid on `Member` meetodites `belongsTo`,
  `isDuesExemptOn`, `isRepartExemptOn`. Liikmete leht on endiselt kuvatava nime järjekorras, `register_name` järgi sorteerivad
  laekuri lehed.

- [x] **B57 · Nõuded ja laekumised: tabelid ja arvutus** (L) — pärast B56
  `claim`: `member_id`, `city_id`, `position` (unikaalne, kasvav; määrab katmise järjekorra), `amount_cents` (0 ja negatiivne
  lubatud), `description`, `claim_date`, `due_date` (vaikimisi + `revkassa.claim.due-days` = 21), `source`, `note`, `type`
  (`MANUAL` | `DUES` | `REPART` | `EVENT` | `IMPORT`), `batch_id`, looja, aeg, `version`. `receipt`: `member_id` (null = maksja teadmata),
  `city_id`, `position`, `amount_cents` (negatiivne lubatud), `description`, `receipt_date`, `source`, `transaction_type`, looja, aeg,
  `version`. `receipt_source`: nimi, `report_group` (`SWED_TARTU` | `SWED_TALLINN` | `OTHER`), aktiivne; seemneks tabel 6 allikad.
  **Üks saldo linnas:** iga nõude ja laekumise lisamine, muutmine ja kustutamine kirjutab samas transaktsioonis `account_entry` rea
  vahega (uued tüübid `CLAIM`, `RECEIPT`; 0 € rida ei kirjuta) ja muudab `member_balance`-it. Kustutatud nõue ja laekumine
  jäävad alles (`deleted_at`). `purchase` saab `position` samast järjekorrast ja osaleb katmises nagu nõue (tabel 11).
  Muudatusskript teeb senistest maksetest, kuutasudest, ürituse tasudest ja parandustest nõuded ja laekumised, ilma
  saldosid muutmata; edasi loob ka saldo parandus nõude või laekumise.
  Arvutusel on valik "ilma baarita" tabeliga võrdlemiseks. Jääki, staatust ja täieliku tasumise kuupäeva **ei salvestata**: need arvutatakse päringus (window function liikme ja linna
  kaupa, tabel 1, 2 ja 4), nii et iga muudatus mõjub kohe kõigile ridadele nagu tabelis.
  Valmis, kui: testid katavad täpselt tabeli 1, 2 ja 4 reeglid: osaline katmine, 0 € ja negatiivne nõue, negatiivne laekumine,
  tagantjärele kuupäevaga rida lõpus, laekumine mitmele nõudele, ettemaks, mille hilisem nõue ära kasutab, kaks linna ei segune,
  ost nõuete vahel, tagasi võetud ost. Iga testi lõpus `member_balance` = laekumised − nõuded − ostud, ka pärast skripti.
  Päring on alla 1 s vähemalt 15 000 nõude ja 7 000 laekumisega.
  Tehtud (29.12.2026), skript `2026-12-29_nouded-ja-laekumised.sql` (kontrollib lõpus saldosid ja tühistab end, kui need ei klapi).
  **Üleminek:** `ClaimRecorder` teeb juba praegu iga makse, kuutasu, ürituse tasu ja paranduse kohta nõude või laekumise, muidu ei
  klapiks numbrid enne B61, B63 ja B64 valmimist. Nende saldoread jäävad vana tüübiga (`PAYMENT`, `MEMBERSHIP_FEE` …) ja viitavad
  `claim_id` / `receipt_id` kaudu. Tühistatud kuutasu ja täielikult tagastatud ürituse tasu = kustutatud nõue (mitte laekumine, muidu
  näitaks kuude kokkuvõte raha, mida ei tulnud); osaline tagastus vähendab nõuet. Vana makse allikas on "Swed <linn>", paranduse
  oma "Parandus" (rühm Muu). Vanade tasude tähtaeg on nende kuupäev + 21 päeva, seega osa on kohe üle tähtaja.
  Sularahaostud katmises ei osale, sest saldot need ei muuda. Muutmine on `ClaimService`-is ja `ReceiptService`-is (`version`,
  teise liikme või linna alla viimine muudab mõlemat saldot); logimine (kategooriad `CLAIM`, `RECEIPT`) ja sisendi kontroll tulevad
  B58-s. Arvutus: `ClaimRepository.findStates` ja `ReceiptRepository.findStates` (`withBar = false` = tabeli arvutus).

- [x] **B58 · Nõuete ja laekumiste API** (M) — pärast B57
  `/api/admin/claims` ja `/api/admin/receipts`: `GET` (lehekülgedena; filtrid liige, kuu, staatus, allikas, tekst; sorteerimine;
  nõuetel vaade `ALL` | `OPEN` | `SETTLED` tabel 1, 3 ja 4 veergudega), `POST` (üks või mitu rida korraga), `PUT` (`version`, 409),
  `DELETE`. Tabelis saab iga rida muuta ja kustutada, siin ka: vana ja uus väärtus lähevad logisse (B46, kategooriad
  `CLAIM`, `RECEIPT`). Allikate nimekirja muudab `RECEIPTS` muutmisõigusega.
  Uued lehed `CLAIMS`, `RECEIPTS`, `DEBTS`, `MONTHLY_INCOME` (enum, `ck_role_permission_page`, `AdminRecordCities`, PLAN.md "Õigused").
  Ilma `cityId`-ta vastus = kõik linnad, vajab kõigi linnade rolli (nagu logid).
  Valmis, kui: testid katavad õigused, linna filtri, 409, logi ja selle, et kustutamine muudab teiste ridade jääki.
  Tehtud 30.12.2026, skript `2026-12-30_nouete-ja-laekumiste-oigused.sql`. Otsused: jääk ja staatus arvestavad baari, baari oste
  nimekirjas pole; mitu rida korraga lähevad ühte linna, kõik või mitte midagi (kuni 200); teise linna viimine vajab õigust
  mõlemas; kasutatud allikat ei saa ümber nimetada (rühma saab, välja lülitada saab). Laekur saab muuta ja kustutada ka
  kuutasu ja ürituse tasu nõuet: hilisem tühistamine, tasu alandamine või eemaldamine tagastab ainult selle, mis nõudest on
  alles (`ClaimRecorder.leftOf`). Liikmete nimekiri (`GET members`) on avatud ka `CLAIMS` ja `RECEIPTS` lehele (liikme valik).
  Rollide vormis tulevad uued lehed nähtavale koos oma vaatega (F61–F64).

- [x] **B59 · Võlgade ülevaade** (M) — pärast B57
  `GET /api/admin/debts`: päise arvud ja nimekiri (tabel 5); `GET /api/admin/debts/{memberId}`: lahtised nõuded ja saldo;
  `PUT …/comment`: laekuri kommentaar ja kokkulepe (`DEBTS` muutmisõigus, logitakse). Linnaga: liikmed, kelle kodulinn see on või
  kellel on seal nõudeid või laekumisi. Kõik linnad: liikme linnade summa, tasumata nõuded kokku.
  Baar on saldos sees ja detailis kuude kaupa ühe reana ("Baar 12-2026"); tähtaega sellel pole, seega "üle tähtaja" baari ei loe.
  Valmis, kui: testid katavad, kes on nimekirjas (võlata tegevliige jah, võlata vilistlane ei, väljaarvatud vilistlane ei),
  päise arvud ja selle, et tähtaeg täna ei ole veel üle.
  Otsused (eelvaade 30.12.2026): põhiüksuseta liige on nimekirjas sama reegliga nagu vilistlane (saldo ei ole 0 või on lahtine
  nõue). Väljaarvatud ja surnud liikmed jäävad nimekirjast ja viiest päise arvust välja, aga vastuses on eraldi, mitu neist on
  võlgu ja kui palju. "Lahtisi nõudeid" loeb ainult nõudeid, mitte baari (sama arv mis Nõuete vaates "Tasumata"); ainult baari
  võlgneval liikmel on see 0. Linna nimekirja toob liikme ka baariost selles linnas. Kommentaar ja kokkulepe on liikmel ühised
  kõigile linnadele; ühe linna laekur muudab neid ainult oma linna liikmetel, `version` ja 409 nagu mujal.
  Tehtud 30.12.2026, andmebaas ei muutunud. "Oma linna liige" = kodulinn või read selles linnas, ka siis, kui võlg on just tasutud
  või liige on välja arvatud (detail avaneb, kommentaari saab muuta); muu liige annab 404. Baar on detailis eraldi loendis
  `barMonths` (`month` "2026-12"), teksti "Baar 12-2026" paneb kokku frontend. Kommentaari muutus on logis tegevusena "Muutis
  liiget". Kõigi linnade vaates on IBAN-id aktiivsetelt linnadelt.

- [x] **B60 · Igakuised tulud** (M) — pärast B57
  `GET /api/admin/monthly-income?month=&source=`: valitavad kuud, neli arvu, nõude nime järgi koos osakaaluga, viimased 20 kuud,
  allikate võrdlus ja detailne nimekiri (tabel 6).
  Baariostud on nõude nimega "Baar"; valik "ilma baarita" annab tabeli numbrid. Osakaal on 0, kui summa on 0.
  Valmis, kui: testid katavad nõude allika leidmise (viimane laekumine tasumise kuupäevaks, "Muu"), "Kuluaruanne Tartu"
  arvestuse, kuu, kus ettemaks katab hilisema nõude, 0 € nõuded arvus ja nimeta laekumise laekumiste summas.
  Otsused (eelvaade 30.12.2026): päringus on ka `cityId` (puudub = kõik linnad, ainult kõigi linnade rollile) ja `withoutBar`.
  Tasutud baar on rühmitatud: ühe liikme ühe kuu ostud, mis said tasutud samal päeval, on üks rida ("Baar 12-2026") ja loevad
  arvus 1. Kohapeal sularahas makstud ostud on eraldi arv kuu kohta ("Baar sularahas", ostu kuu Tallinna aja järgi, tagasi
  võetud ostudeta); seda ei liideta nelja arvu, nimede ega allikate summadesse, see järgib linna, aga mitte allika valikut.
  Kuud nagu tabelis: ainult need, mil mõni nõue täielikult tasuti; "viimased 20" on neist uuemad 20 ja järgib linna ja baari
  valikut, aga mitte kuud ega allikat. Kuuta päring = uusim kuu. Nõude allikas tuleb liikme laekumistest samas linnas, rühm
  `receipt_source` tabelist. Väljaarvatud liikmed ja teadmata maksja laekumised loevad nagu tabelis.
  Tehtud 30.12.2026, andmebaas ei muutunud. Baari rida: `claimId` ja `claimDate` tühjad, `description` "Baar", `claimMonth` ostu
  kuu. Nõuded rühmitatakse nime järgi täpselt (suur- ja väiketäht loeb, nagu tabeli `QUERY`). `source` võib olla ka `OTHER`.
  Kui ühtegi tasutud nõuet pole, on kuuta päringu vastus jooksev kuu nullidega. `share` on murdosa (0.25 = 25%).

- [x] **B61 · Liikmemaksu nõuded nupuga** (M) — pärast B58
  Seaded linna kaupa: kuutasu (15 €) ja 30-klubi tasu (30 €). `GET /api/admin/dues?date=` annab malli (tabel 7) kodulinna
  liikmetest, ka 0 € read koos põhjusega; `POST` lisab kinnitatud read nõuetesse (`DUES`, "Lisatud pp.kk" vajutamise päevaga),
  kõik või mitte midagi. **0 € ridu ei lisata**; kui lisada pole midagi, on vastus viga. Kui valitud kuupäeva
  kuul on linnas liikmemaksud juba lisatud, on vastuses hoiatus, aga lisamine on lubatud (nagu tabelis).
  Automaatne kuutasu (`MembershipChargeScheduler`) eemaldatakse, k.a käivitumisel; vanad `membership_charge` read jäävad ajalooks.
  `membership_fee`, `club_fee` ja `fee_exempt` ei mõjuta enam midagi ja nende muutmise API eemaldatakse.
  Valmis, kui: testid katavad iga malli rea, 0 € rea väljajätmise, üle 56 liikme, kehtiva ja lõppenud vabastuse ning
  selle, et käivitumine ei võta kelleltki tasu.
  Otsused (eelvaade 30.12.2026): **ehitatakse koos F65-ga** ühe sammuna. Suletud kontoga (mitteaktiivne) maksva staatusega liige
  saab tasu nagu teised, loeb ainult staatus; väljaarvatud ja surnud liikmed pole nimekirjas. Üks linn korraga (kodulinn).
  `GET /api/admin/dues?cityId=&date=`; `POST` saab kuupäeva ja read `{memberId, amountCents}`, server arvutab summad uuesti ja annab
  409, kui nimekiri on vahepeal muutunud. Kui kuul on linnas liikmemaksud juba olemas (ka vana töö `DUES` nõuded), keeldub `POST`,
  kuni päringus on kinnitus: topeltklõps ei võta tasu kaks korda. `GET/PUT /api/admin/dues/settings?cityId=`: kaks summat linna kaupa,
  algul 15 € ja 30 € (muudatusskript), muutmine logitakse, ajalugu ei hoita. Õigus `FEES`. Vanad `membership_charge` read jäävad
  nähtavaks ja tühistatavaks; tasude ja klubitasu muutmine ning `fee_exempt` kaovad.
  Tehtud 30.12.2026, skript `2026-12-30_liikmemaksu-summad.sql` (**käivita enne uue versiooni käivitamist**). Summad on tabelis
  `organisation` (`dues_cents`, `club_dues_cents`, > 0), seega on `version` ühine ühingu andmetega. "Juba lisatud" loeb kuu `DUES`
  nõudeid ja ka käsitsi või imporditud nõudeid tekstiga "Liikmemaks" / "30 klubi liikmemaks", nii linnas kui selle linna
  liikmetel. Uued vead 173 (nimekiri muutunud) ja 174 (kuu juba lisatud); 139 ja 140 kadusid. `GET fees/charges` ilma kuuta annab
  viimase tasudega kuu ja `months`. Veerg `member.fee_exempt` ning tabelid `membership_fee` ja `club_fee` jäävad alles, rakendus neid ei kasuta.

- [x] **B62 · Repart** (M) — pärast B58
  `GET /api/admin/reparts/preview?cityId=&amountCents=&description=&date=` annab nimekirja (tabel 8, elukoha järgi);
  `POST /api/admin/reparts` lisab laekuri muudetud read nõuetesse (`REPART`, sama `batch_id`). Ühe reparti saab `batch_id` järgi
  tervikuna tagasi võtta. Pool paaritust sendist ümardatakse poolest üles.
  Õigus: `CLAIMS`.
  Valmis, kui: testid katavad 30-klubi, lihtliikme, vabastatu, vilistlase ja teises linnas elava konvendi liikme.
  Tehtud 01.01.2027, andmebaas ei muutunud. API: PLAN.md. Otsused: nimekirjas pole väljaarvatuid, surnuid ega juhtsituid (tabelis on
  nende staatus `er` / `juhtser`); reegel annab päris tabeli nimekirjaga täpselt sama tulemuse. Vabastust vaadatakse reparti kuupäeval.
  Nõue läheb reparti linna, ka siis, kui liikme kodulinn on teine. 0 € read (30-klubi) lisatakse, nagu tabelis; allikas "Lisatud pp.kk".
  Nimekirja võib lisada iga liikme, ka mitu korda ("+kaaslane"). `batchId` tuleb eelvaatest, seega ei lisa topeltklõps reparti kaks korda.
  Tagasivõtmine kustutab ka vahepeal muudetud nõuded; teise linna viidud nõude jaoks on vaja õigust ka seal. Liikmed, kelle elukoht
  on märkimata, nimekirja ei tule; eelvaade ütleb, mitu neist on selle linna liikmed (`withoutResidenceCount`).

- [x] **B63 · Ürituse tasud nõueteks** (M) — pärast B58
  "Võta tasud" ja "Sulge" loovad iga osaleja kohta nõude ürituse linnas (`EVENT`, kirjeldus = ürituse nimi, 30-klubil 0 € ja
  " (30 klubi)") `EVENT_FEE` saldorea asemel. Osaleja eemaldamine ja ürituse tühistamine kustutavad nõude, tasu muutmine muudab
  nõude summat; kõik logitakse. Enne seda võetud tasud on nõueteks teisendatud B57 skriptis ja käituvad samamoodi.
  Valmis, kui: testid katavad võtmise, muutmise, eemaldamise, tühistamise ja vana ürituse tagastuse.
  Tehtud 01.01.2027, skript `2027-01-01_urituse-tasud-nouetena.sql`: `event_participant.claim_id` on osaleja nõue (0 € nõudel
  saldorida pole, nii et saldorea kaudu seda ei leiaks); vanad tasud seob skript oma nõudega. Nõude saavad kõik osalejad, ka need,
  kelle taseme tasu on 0 €. Tasu muutmine muudab nõuet vahe võrra, mitte alla 0 €; 0 €-ni langetatud nõue jääb alles. Laekuri
  kustutatud või teisele liikmele või linna viidud nõuet üritus ei muuda; kui sellise osaleja tasu tõstetakse, tuleb vahe kohta uus
  nõue. Liige näeb ajaloos "Nõue · <üritus>" ja muutmise märkust.

- [x] **B64 · Liikme vaade, maksed ja arved** (M) — pärast B58
  `GET /api/me/claims`: liikme nõuded, ostud, laekumised ja saldo linna kaupa (ainult enda omad, ilma laekuri kommentaarita).
  Teatatud makse kinnitamine loob laekumise (allikas "Swed <linn>", kuupäev = laekumise päev); liige ei vali, mille eest maksab.
  Arve (B26) lähtub samast saldost ja loetleb lahtised nõuded tähtajaga ning baari kuude kaupa.
  Valmis, kui: testid katavad kinnitamise, tagasilükkamise, arve sisu (ridade jääk kokku = võlg) ja võõra liikme nõuete keelu.
  Tehtud 01.01.2027 (`MemberClaimService`), skeem ei muutu. `GET /api/me/claims` näitab linna kaupa lahtisi nõudeid, tasumata baari
  kuude kaupa ja 20 uusimat laekumist; tasutud nõuded on saldo ajaloos (`/api/me/entries`). Allikat, tehinguliiki ega kommentaari
  liikmele ei saadeta. Laekumise tegi makse kinnitamine juba B57-st; uus on valikuline `receiptDate` (raha laekumise päev, vaikimisi
  kinnitamise päev) kinnitamisel ja makse sisestamisel. Ekraanile tuleb see F67-s. Miinusega nõuded vähendavad võlga, aga neil
  endil jääki pole, seega on nende osa liikmel `creditCents` ja arvel rida "Miinusega nõuded". Uuesti saadetud arve (sama number ja
  tähtaeg) küsib seda, mida liige praegu võlgneb, sest esimene kiri temani ei jõudnud.

- [x] **B65 · Tabeli import** (L) — pärast B56–B60
  Ainult `ADMIN`: `.xlsx` üleslaadimine (Apache POI, voogedastusega; fail ei jää serverisse) → **eelvaade**, mis midagi ei salvesta →
  kinnitamine ühes transaktsioonis. Lehed "Andmed", "Nõuded", "Laekumised"; tühjad read jäetakse vahele, `position` = rea number,
  lahtri märkused lähevad `note`-i, allika ja tehinguliigi tekst jääb muutmata.
  Liikmed: need, kellel on ridu või kes on tegevkonvendis / vilistlaskogus. Olemasolev konto seotakse e-posti järgi, admin saab
  seost parandada. Keegi ei saa importimisel kutset ega PIN-i. Nimi, mida registris pole → mitteaktiivne liige; nimeta laekumine →
  maksja teadmata.
  **Linn:** kõik ühe liikme vanad read lähevad ühte linna, siis on tema saldo sama mis tabelis: konvent → elukoht → allikas, kuhu
  ta on kõige rohkem maksnud → Tartu. Panga järgi ei jagata, sest liikmed on maksnud ka teise linna kontole. Eelvaade näitab
  liikmeid, kelle linn on oletus, ja admin saab seda muuta.
  **Võrdlus:** eelvaade arvutab kõik rakenduse valemitega, ilma baarita, ja võrdleb faili salvestatud tulemustega: iga nõude ja laekumise jääk
  ja staatus, tasumata ja täidetud nõuded, iga liikme saldo, valitud kuu ja viimased 20 kuud. Erinevused on nimekirjas; oodatud
  on ainult tabeli punkti 10 vead. Import tehakse üks kord;
  hilisemad muudatused tulevad B66 kaudu. Rakenduses juba olevad ostud ja nõuded jäävad alles, järjekorras imporditute järel.
  Valmis, kui: test impordib väikese väljamõeldud faili ja leiab sisse pandud erinevuse, teist importi ei lubata ning
  päris failiga (käsitsi, andmebaasi koopias) on erinevusi ainult punktist 10.
  Tehtud 01.01.2027, skript `2027-01-01_tabeli-import.sql` (**käivita enne uue versiooni käivitamist**). `GET /api/admin/import` (kas on
  tehtud), `POST …/preview`, `POST …` (fail + `fileHash` eelvaatest + muudetud valikud; teine fail 409/177, teine import 403/178).
  Otsused: `er` = välja arvatud, tase `base_status`-est; `juhtser` on ajutine: tase `base_status`-est ja märge "juhtsitud". Liikme staatust
  ja tasemete nimekirja muudab nüüd igaüks, kellel on `MEMBERS` muutmisõigus. Nõudel on uus väli "Tehinguliik" ja laekumisel kommentaar
  (nimeta veerg G). Kirjelduseta nõue = "selgituseta". Mitme inimese ühine või loetamatu e-post jääb tühjaks. Rakenduses juba olevad
  nõuded jäävad; eelvaade hoiatab samasuguste eest (liige, summa, kuupäev). Loetamatu summa või kuupäev ja korduv nimi peatavad impordi.
  Konto leitakse enne registrinime, siis e-posti järgi; kontole jääb tema nimi, kodulinn, roll ja PIN. Välja arvatud, surnud ja registrist
  puuduv uus liige on mitteaktiivne. Saldorea kuupäev on nõude või laekumise oma (ajalugu ja arve näitavad õiget kuud).
  Kiirus: read lisab `SheetImportWriter` hulgi, mitte `ClaimService`; impordi ajal saab rakendust lugeda, aga mitte muuta. Eelvaade
  arvutab Javas (`SheetCalculation`), sest andmebaasis ridu veel pole; test kontrollib, et SQL annab pärast sama.
  Päris fail koopias: 3 erinevust, kõik punktist 10 (nimeta laekumise jääk ja staatus, viimane nõue saldost väljas).

- [x] **B66 · Paralleelne kasutus tabeliga** (L) — pärast B65
  Kuni laekur kasutab ka tabelit, laeb ta aeg-ajalt üles uue `.xlsx` faili (ainult `ADMIN`; fail ei jää serverisse, tabelisse ei
  kirjutata). Vastus näitab: read ainult tabelis, read ainult rakenduses, muudetud read, ja iga liikme saldo mõlemas (tabel 11,
  ilma baarita, linnad liidetud) ning kuude kokkuvõtte erinevused. Read seotakse liikme, summa, kuupäeva ja teksti järgi;
  korduvad ühesugused read loetakse arvu järgi. "Baar kk-aaaa" read võrreldakse rakenduse baari kuusummaga ega impordita.
  Admin valib read, mis tabelist üle võetakse (lisamine, muutmine, kustutamine), kõik ühes transaktsioonis ja logis; linn tuleb
  B65 reeglist ja on muudetav. Ühiste ridade `position` võetakse tabelist, et järjekord oleks sama.
  Iga võrdluse aeg ja erinevuste arv salvestatakse, et näha, millal numbrid klapivad. "Lõpeta paralleelne kasutus" lukustab selle.
  `GET` baari kuusummad liikme kaupa tabelisse kopeerimiseks.
  Valmis, kui: testid katavad kõik kolm erinevuse liiki, kaks ühesugust rida, "Baar" rea, sama faili teistkordse võrdluse (0
  erinevust pärast ülevõtmist) ja lõpetatud kasutuse.
  Tehtud 01.01.2027, skript `2027-01-01_tabeli-vordlus.sql` (**käivita enne uue versiooni käivitamist**). API: PLAN.md.
  Otsused: üks erinevus (summa, kuupäev kuni 14 päeva, tekst, laekumisel ka allikas või leitud maksja) = muudetud rida, kaks
  erinevust = kaks eri rida; nii ei peeta järgmise kuu ega teise liikme liikmemaksu samaks reaks. Nõude allikat, tehinguliiki ja
  kommentaari ei võrrelda; muudetud real jääb tühja lahtri korral rakenduse tekst alles. Uue liikme read saab üle võtta pärast seda,
  kui ta on rakenduses sama registrinimega. Uue rea linn on see, kus liikmel on kõige rohkem ridu (importimisel valitud linn).
  Järjekord: iga liikme ühised read vahetavad omavahel kohad, ostud ja ainult rakenduses olevad read jäävad paigale
  (`SheetImportWriter.reorder`). Loetamatu rida tabelis keelab ülevõtmise, muidu paistaks see kustutatud reana. Ülevõetud rea
  saldorida on tehtud ülevõtmise päeval, nagu käsitsi muudatusel.
  Päris fail koopias: kohe pärast importi 0 erinevust tabeli ridades; rakenduses varem olnud read on "ainult rakenduses".

## Verstapost 15 — Valve logi (02.01.2027)

- [x] **B67 · Varasemate valvete loendused** (M) — pärast B47, B52c
  Valve kanne säilitab iga toote kohta, mis süsteemis oli ja mis loeti, et hiljem näha, mis mingil päeval oli ja mis erines.
  Tehtud 02.01.2027, skript `2027-01-02_valve-loendused.sql` (**käivita enne uue versiooni käivitamist**). Tabel `valve_report_line`;
  `GET /api/valve/reports` ja `…/reports/{id}` (kes valvata võib, oma linn), `GET /api/admin/valve/reports/{id}` (`VALVE`, kande linn).
  Otsused: nimi ja kogused on koopiad, hilisemad ostud ega nimemuutused kannet ei muuda; lugemata toode on real `countedQty = null`,
  mitte 0; kandeid muuta ei saa. Inventuuri loendused logisse ei lähe. Varasematel kannetel on ainult loetud toodete arv, kassa ja märkus.
