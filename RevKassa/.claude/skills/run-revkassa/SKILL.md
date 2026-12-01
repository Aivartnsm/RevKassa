---
name: run-revkassa
description: Käivita, ehita, testi või kontrolli RevKassa rakendust lokaalselt (PostgreSQL WSL-is, Spring Boot backend kaustas backend/, Vue/Vite frontend kaustas frontend/). Kasuta, kui on vaja rakendus käivitada, teste jooksutada, muudatust töös näha või kui andmebaas/Gradle ei käivitu.
---

# RevKassa käivitamine

Projekti juurkaust: kaust, kus on `backend/`, `frontend/` ja `docs/`.
Backend: `backend/` (Gradle). Frontend: `frontend/`.

## Keskkonna lõksud
- Windows seab `JAVA_HOME`-iks Windowsi JDK, mida WSL käivitada ei saa. `~/.bashrc` parandab
  selle, aga mitteinteraktiivsed shellid (nagu Claude'i Bash tööriist) seda ei lae. Lisa
  Gradle käskude ette: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew ...`
- Kasutaja käivitab asju ka IntelliJ-st Windowsis (Windowsi JDK, `gradlew.bat`). Gradle projekt
  on IntelliJ-s seotud kaustaga `backend/`. Ära muuda IntelliJ seadeid.
- `frontend/node_modules` on platvormipõhine. Kui `npm run dev` kukub puuduva natiivse sidumise
  tõttu, on see paigaldatud teisest OS-ist: kustuta `node_modules` ja tee uuesti `npm install`.

## 1. Andmebaas (PostgreSQL 16, systemd teenus WSL-is)
```bash
systemctl is-active postgresql || sudo systemctl start postgresql
PGPASSWORD=revkassa psql -h localhost -U revkassa -d revkassa -c 'select 1'
```
Andmebaas, kasutaja ja parool on kõik `revkassa`. Windows ulatub selleni aadressil `localhost:5432`.
Skeem tuleb failidest `docs/database/1_reset_database.sql`, `2_create.sql`, `3_import.sql` (vt skill
`muuda-andmebaasi-skeemi`). Kui tabelid puuduvad, küsi kasutajalt enne skriptide käivitamist —
`1_reset_database.sql` kustutab kõik andmed.

Pildikogu (tootepildid) pole skriptides (autoriõigus, maht): pärast reset'i laadi pildid uuesti töötava
rakendusega, nt `node docs/database/lae-pildikogu.mjs C:\Users\aivar\Desktop\alecoq-pildid` (ainult localhost,
arenduse admin 3_import.sql-ist; juba olemas nimed jäetakse vahele). Sama skript annab
`docs/database/tootepildid.json` järgi arenduse toodetele pildid, kuid ainult neile, millel pilti veel pole.

## 2. Backend
```bash
cd backend
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew test        # testid (vajavad andmebaasi)
REVKASSA_PIN_SECRET=dev-pin-secret JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew bootRun     # :8080
```
Ilma `REVKASSA_PIN_SECRET`-ita rakendus ei käivitu (testid saavad selle failist
`src/test/resources/config/application.properties`; IntelliJ Run Configuration'isse lisa
`REVKASSA_PIN_SECRET=dev-pin-secret`). Käivita `bootRun` taustal ja oota, kuni `curl -s localhost:8080/actuator/health` tagastab
`{"status":"UP"}`. Swagger UI: `http://localhost:8080/swagger-ui/index.html`. Peata see, kui oled valmis:
`kill $(ps -C java -o pid=,args= | awk '/RevkassaApplication/{print $1}')`. Ära kasuta `pkill -f` / `pgrep -f`:
muster leiab ka käsurea enda shelli (kui käsus on kuskil sama sõna) ja tapab selle.

E-kirjad: ilma `SPRING_MAIL_HOST`-ita kirjutatakse kirjad logisse ("Email NOT sent ..."), sealt saab parooli
lingi kopeerida. SMTP-ga peab olema seatud `REVKASSA_MAIL_FROM`
(ja tootmises `REVKASSA_APP_URL`), muidu rakendus ei käivitu. Saaja nime ja IBAN-i seab admin rakenduses (B39).

Tühjas andmebaasis (pole aktiivset adminit) loob rakendus käivitumisel esimese admini, kui on seatud
`REVKASSA_BOOTSTRAP_ADMIN_EMAIL`, `REVKASSA_BOOTSTRAP_ADMIN_PASSWORD` (paroolireeglid: nt `Bootstrap-Pass-91x`) ja soovi korral `_NAME`;
selle PIN on logis üks kord ("First admin created"). Arenduse andmetes on adminid olemas, seal see ei käivitu.

## 3. Frontend
```bash
cd frontend && npm run dev      # :5173, suunab /api ja /actuator pordile :8080
cd frontend && npm run build    # kompileerimise kontroll
```

## 4. Üks jar (nagu tootmises)
```bash
cd backend && JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew bootJar   # ehitab ka frontendi jar-i sisse
REVKASSA_PIN_SECRET=dev-pin-secret java -jar build/libs/revkassa-0.0.1-SNAPSHOT.jar   # UI ja API pordil :8080
```
`-PskipFrontend` teeb jar-i ilma frontendita. Testid ja `bootRun` frontendi ei ehita. Kui WSL-is build kukub natiivse
sidumise tõttu (Windowsis tehtud `npm install`), vt projekti märkmeid: Linuxi sidumised lisatakse `node_modules`-isse kõrvale.

## E-post arenduses
Ilma `spring.mail.host`-ita kirjutab rakendus arve e-kirjad logisse (otsi `Mailer` logiridu).
Kõigi kirjade bränditud eelvaated näidisandmetega: `./gradlew mailPreviews` → `backend/build/mail-previews/*.html`
(ava brauseris; mallifailid `src/main/resources/mail/` üksi brändingut ei näita, sest layout lisatakse kirja ehitamisel).
HTML-versioon salvestatakse faili `${java.io.tmpdir}/revkassa-mail/` (WSL-is `/tmp/revkassa-mail/`, Windowsis
`%TEMP%\revkassa-mail\`); täpne tee on logireal "HTML version of the email saved for preview". Ava see brauseris.
Ära kunagi suuna arendust päris SMTP serverile päris liikmete aadressidega.

## Muudatuse kontrollimine
- Backendi loogika: test, siis `./gradlew test`.
- API: `bootRun` + `curl` aadressil `localhost:8080/api/...` (turvatud teedel enne sisselogimine) või Swagger UI.
- UI: mõlemad serverid töötavad, siis ava `http://localhost:5173`.
Teata, mida päriselt käivitasid ja mis oli väljund; ütle, kui midagi ei saanud kontrollida.
