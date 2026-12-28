# Frontendi projekti struktuur

Vue 3 + Vite, kaustas `frontend/`. Komponendid on kirjutatud Options API stiilis (vt [vue-komponendi-struktuur.md](vue-komponendi-struktuur.md)). Kogu UI tekst on eesti keeles ja kirjutatud otse komponentidesse.

```
frontend/src/
├── main.js                  rakenduse käivitus, router, axios'e seaded
├── App.vue                  valib navigatsiooni route'i meta järgi, <router-view>
├── router/
│   └── index.js             kõik route'id ja guard'id
├── views/                   üks fail iga route'i kohta, nimega <Nimi>View.vue
│   ├── LoginView.vue        liikme vaated: ilma eesliiteta (avaleht: PIN või parool)
│   ├── BuyView.vue
│   ├── AdminDevicesView.vue admini vaated: eesliide Admin
│   └── AdminProductsView.vue
├── components/
│   ├── common/              väikesed taaskasutatavad osad (AlertDanger, MoneyAmount, StatusPill, ...)
│   ├── forms/               vormid (ProductForm, PaymentForm, ...)
│   ├── modals/              dialoogid (ConfirmModal, NewPinModal, ...)
│   └── tables/              tabelid ja nimekirjad (ProductsTable, ParticipantsTable, ...)
├── navigation/
│   ├── MemberNavigation.vue  liikme päis + alumine tabiriba (Osta · Üritused · Konto · Logi välja)
│   ├── AdminNavigation.vue   admini ülemenüü (laual) / alumine tabiriba (telefonis)
│   └── NavigationService.js  ühised suunamised (nt navigateToLogin, navigateToBuy)
├── api-services/
│   └── <Ressurss>Service.js  üks fail ressursi kohta, axios'e kutsed, tagastab promise'i
├── utils/
│   ├── format.js            formatEuro(cents), formatDate(value, 'date' | 'short' | 'dateTime')
│   ├── session.js           sisselogitud liikme info sessionStorage'is
│   ├── adminCity.js         admini lehtede valitud linn (cityId admini päringutes)
│   ├── adminPages.js        admini lehed rühmade kaupa ja rolli õigused
│   ├── adminRights.js       mida sisselogitud liige admini lehtedel valitud linnas tohib
│   ├── memberCity.js        liikme ostulinn ja saldod linna kaupa
│   ├── basket.js            ostukorv sessionStorage'is
│   └── idleLogout.js        tegevusetuse taimer
└── assets/                  main.css (värvid, fondid, põhistiilid), brand/ (vapp, sirkel)
```

## Reeglid

- **Vaade = route.** Iga route'i komponent on `views/` all. Kõik, mis kordub või teeb vaate pikaks, läheb `components/` alla õigesse alamkausta.
- **Liikme ja admini vaated** on samas kaustas, admini omad eesliitega `Admin`. Route'i `meta` ütleb, kumb navigatsioon ja millist sessiooni on vaja (`meta: { member: true }` / `meta: { admin: true }`).
- **API kutsed ainult `api-services/` kaudu.** Komponendid ei kutsu axios'it otse. Service funktsioon tagastab axios'e promise'i; vaade lisab `.then()/.catch()/.finally()`.
- **axios'e seaded** on `main.js`-is: CSRF töötab automaatselt (Spring saadab `XSRF-TOKEN` küpsise, axios saadab `X-XSRF-TOKEN` päise). Response interceptor suunab 401 korral sisselogimisse (liige → PIN, admin → admini sisselogimine).
- **Veateade** tuleb backendist kujul `{ message, errorCode }` (`error.response.data`). `message` on inglise keeles ja mõeldud arendajale. Kasutajale näidatakse eestikeelset teksti `errorCode` järgi (`utils/errorMessages.js`); `errorCode` järgi hargneb ka käitumine (nt PIN-i lukustus). Arvud tekstis tulevad `ApiError` valikulistest väljadest (nt `remainingAttempts`, `nextLockoutSeconds`) ja `Retry-After` päisest.
- **Jagatud olek:**
  - andmed liiguvad vanemalt lapsele **props**-iga ja tagasi **emit**-iga;
  - sisselogitud liikme info (nimi, roll, saldo) on `sessionStorage`'is (`utils/session.js`), tõde on alati `GET /api/me`;
  - admini valitud linn on `utils/adminCity.js`-is (vahelehe kaupa); linnaga admini päring saab selle `withAdminCity()` abil ja linna vahetamisel ehitab `App.vue` lehe uuesti;
  - liikme ostulinn on `utils/memberCity.js`-is; `localStorage`'is on ainult liikme id ja viimati valitud linn;
  - ostukorv on `sessionStorage`'is (`utils/basket.js`), sest see peab ostu- ja tellimusvaate vahel alles jääma; väljalogimisel see tühjendatakse.
  - **väljalogimine käib alati läbi `utils/session.js` `logout()`-i** (nupp, `/done`, tegevusetus, 401): see tühjendab kogu `sessionStorage`'i ka siis, kui serveri päring ebaõnnestub. Baaritahvlit kasutavad järjest eri inimesed — eelmise liikme nimi, saldo ega ostukorv ei tohi järgmisele näha jääda. `localStorage`'it liikme andmete jaoks ei kasutata; PIN-i ja parooli ei salvestata kuskile.
  - Pinia't, composable'eid ega UI raamistikku ei kasutata.
- **Raha** tuleb sentides; vorminda ainult `formatEuro(cents)` abil (`27,40 €`). Kuupäevad `formatDate()` abil (`16.10.2026`).

## Paigutus

- **Liikme vaated on mobile-first:** põhi-CSS ~390px telefonile, `@media (min-width: 1024px)` reeglid 11" baaritahvlile (~1280×800 CSS px, landscape). Telefonis üks veerg, alumine tabiriba, kleepuv alumine tegevusriba, nupud ≥ 44px, numbriväljadel `inputmode`, ei midagi ainult hover'iga.
- **Admini vaated on desktop-first,** aga peavad telefonis toimima (tabelid `overflow-x: auto` kastis, tööriistaribad murduvad).

## Valmis, kui

`npm run build` õnnestub (ja `npm test`, kui muudatus puudutab `utils/` funktsioone) ning vaade on päris backendi vastu läbi proovitud 390px laiusel, liikme vaated ka 1280×800 juures, admini vaated laua laiusel.
