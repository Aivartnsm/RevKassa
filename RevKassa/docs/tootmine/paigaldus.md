# Tootmisserveri paigaldus (B21)

RevKassa töötab väikeses Linuxi virtuaalmasinas (Ubuntu 24.04): Java 21 rakendus systemd teenusena ja PostgreSQL 16
samas masinas. Väljast pääseb ligi ainult **Cloudflare Tunneli** kaudu: `cloudflared` loob serverist väljuva
ühenduse Cloudflare'iga, HTTPS-i teeb Cloudflare ja serveris pole ühtegi avatud porti peale SSH.

Failid, millele juhend viitab, on repo kaustas `deploy/`. Varukoopiad: [varukoopiad.md](varukoopiad.md),
uue versiooni paigaldus: [uuendamine.md](uuendamine.md).

## 1. Server

1. Loo VM (nt Hetzner, Zone.ee, DigitalOcean; 2 GB RAM piisab), Ubuntu 24.04, sisselogimine ainult SSH võtmega.
2. Uuendused ja tulemüür:
   ```bash
   sudo apt update && sudo apt upgrade -y
   sudo apt install -y unattended-upgrades ufw
   sudo ufw default deny incoming && sudo ufw allow OpenSSH && sudo ufw enable
   ```
   Porte 80/443/8080 **ei avata**: liiklus tuleb tunneli kaudu.
3. Ajavöönd (logid ja varukoopiate failinimed Tallinna ajas): `sudo timedatectl set-timezone Europe/Tallinn`

## 2. Tarkvara

```bash
sudo apt install -y openjdk-21-jre-headless postgresql-16 age rclone curl
```

`cloudflared`: paigalda Cloudflare'i juhendi järgi (Cloudflare'i apt repo), vt
https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/

## 3. Kasutaja ja kaustad

```bash
sudo useradd --system --home-dir /opt/revkassa --shell /usr/sbin/nologin revkassa
sudo mkdir -p /opt/revkassa/backup /etc/revkassa/backup /var/backups/revkassa
sudo chown postgres:postgres /var/backups/revkassa && sudo chmod 700 /var/backups/revkassa
sudo chown root:postgres /etc/revkassa/backup && sudo chmod 750 /etc/revkassa/backup
```

## 4. Andmebaas

PostgreSQL kuulab vaikimisi ainult localhosti — nii see ka jääb.

```bash
# Rakenduse roll: tugev juhuslik parool (sama läheb SPRING_DATASOURCE_PASSWORD-iks)
sudo -u postgres createuser --pwprompt revkassa
sudo -u postgres createdb --owner revkassa revkassa
# Skeem: ainult 2_create.sql (mitte 1_reset_database.sql ega 3_import.sql, need on arenduse jaoks)
psql "host=localhost dbname=revkassa user=revkassa" -v ON_ERROR_STOP=1 -f 2_create.sql
```

`2_create.sql` sisaldab kogu praegust skeemi koos kõigi seni tehtud muudatustega. Kaustas
`docs/database/muudatused/` olevad skriptid on mõeldud **pärast** käivitamist tehtavate muudatuste jaoks
(vt [uuendamine.md](uuendamine.md)); kirjuta üles kuupäev, millal tootmisbaas loodi — sellest varasemaid
muudatusskripte tootmises ei käivitata.

## 5. Rakendus

Arvutis (kaustas `backend/`): `./gradlew bootJar` → `build/libs/revkassa-0.0.1-SNAPSHOT.jar`.
See ehitab ka frontendi (`npm run build`, vajab Node'i; `npm ci`, kui `node_modules` puudub) ja paneb selle jar-i: üks jar
serveerib nii UI-d kui API-t. Kontrolli enne kopeerimist: `unzip -l build/libs/*.jar | grep static/index.html`.

```bash
scp backend/build/libs/revkassa-0.0.1-SNAPSHOT.jar server:/tmp/revkassa.jar
# serveris:
sudo install -o root -g root -m 644 /tmp/revkassa.jar /opt/revkassa/revkassa.jar
```

Saladused: kopeeri `deploy/revkassa.env.example` → `/etc/revkassa/revkassa.env`, täida ja kaitse:

```bash
sudo chown root:root /etc/revkassa/revkassa.env && sudo chmod 600 /etc/revkassa/revkassa.env
```

- `REVKASSA_PIN_SECRET`: `openssl rand -base64 48`. Hoia koopia paroolihalduris: selle vahetamine muudab kõik PIN-id
  kehtetuks.
- Esimesel käivitusel jäta sisse `REVKASSA_BOOTSTRAP_ADMIN_*` read: tühjas andmebaasis luuakse esimene admin.

Rakendus keeldub käivitumast (`journalctl -u revkassa` ütleb, mis puudu), kui avalik aadress pole `https://`,
SMTP pole seadistatud või andmebaasi parool puudub.

## 6. Teenus

```bash
sudo install -m 644 deploy/revkassa.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now revkassa
journalctl -u revkassa -f
```

Esimesel käivitusel otsi logist rida "First admin created" — seal on esimese admini PIN (näidatakse ainult üks kord).
Seejärel **eemalda** `REVKASSA_BOOTSTRAP_ADMIN_*` read failist ja `sudo systemctl restart revkassa`.

Kontroll serveris: `curl -s http://127.0.0.1:8080/actuator/health` → `{"status":"UP"}`.

## 7. Cloudflare Tunnel

```bash
cloudflared tunnel login
cloudflared tunnel create revkassa                 # annab tunneli id ja credentials faili
cloudflared tunnel route dns revkassa kassa.example.ee
sudo mkdir -p /etc/cloudflared
sudo cp ~/.cloudflared/<tunneli id>.json /etc/cloudflared/
# config: deploy/cloudflared-config.yml.example → /etc/cloudflared/config.yml (täida id ja hostname)
sudo cloudflared service install
```

Rakendus usaldab külastaja IP päist (`CF-Connecting-IP`) ainult localhostist tulevatelt päringutelt, s.t ainult
tunnelist. Seepärast peab `cloudflared` jooksma **samas masinas** ja suunama aadressile `http://127.0.0.1:8080`.

Soovi korral Cloudflare'is: WAF-i kiiruspiirang teele `/api/auth/*` (lisaks rakenduse enda lukustusele).

## 8. Varukoopiad

Vt [varukoopiad.md](varukoopiad.md) — tee see enne, kui rakendust päriselt kasutama hakatakse.

## 9. Kontroll pärast paigaldust

- [ ] `https://kassa.example.ee` avaneb, brauseris on küpsistel (`JSESSIONID`, `XSRF-TOKEN`,
      `REVKASSA_DEVICE`) märge **Secure**.
- [ ] `https://kassa.example.ee/v3/api-docs` ja `/swagger-ui/index.html` → 404.
- [ ] Admin saab sisse, liikmele läheb parooli link e-postiga ja link viib `https://` aadressile.
- [ ] Mõned valed paroolid ühest seadmest ei lukusta teist seadmest sisselogijat (IP tuleb tunnelist õigesti).
- [ ] `sudo systemctl start revkassa-backup` õnnestub ja fail jõuab R2-sse.
- [ ] Taastamise proov oma arvutis (varukoopiad.md, "Kord kvartalis").
