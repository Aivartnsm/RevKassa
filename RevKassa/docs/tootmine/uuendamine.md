# Uue versiooni paigaldus (B21)

Sessioonid on serveri mälus: taaskäivitus logib kõik välja. Tee uuendus siis, kui baar ei tööta.
Igakuine tasutöö käivitub ka rakenduse käivitumisel; see on korduskindel (üks tasu liikme ja kuu kohta).

1. **Varukoopia enne muudatust** (ja kontrolli, et õnnestus):
   ```bash
   sudo systemctl start revkassa-backup && systemctl status revkassa-backup --no-pager
   ```
2. **Skeemimuudatused**, kui uues versioonis on `docs/database/muudatused/` alla tulnud skripte, mida tootmises
   veel käivitatud pole (failinimi algab kuupäevaga; kirjuta käivitatud skriptid üles, nt
   `/etc/revkassa/rakendatud-muudatused.txt`). Rakendus ainult valideerib skeemi ega käivitu, kui see ei klapi.
   ```bash
   sudo systemctl stop revkassa
   psql "host=localhost dbname=revkassa user=revkassa" -v ON_ERROR_STOP=1 --single-transaction -f <skript>.sql
   ```
   Ära käivita tootmises kunagi `1_reset_database.sql`, `2_create.sql` ega `3_import.sql`.
3. **Uus jar** (eelmine jääb tagavaraks):
   ```bash
   sudo cp /opt/revkassa/revkassa.jar /opt/revkassa/revkassa.jar.prev
   sudo install -o root -g root -m 644 /tmp/revkassa.jar /opt/revkassa/revkassa.jar
   sudo systemctl restart revkassa
   journalctl -u revkassa -n 50 --no-pager
   curl -s http://127.0.0.1:8080/actuator/health
   ```
4. **Tagasi eelmisele**, kui midagi läks valesti: taasta `revkassa.jar.prev` ja taaskäivita. Kui vahepeal käivitati
   skeemimuudatus, taasta ka andmebaas sammu 1 varukoopiast ([varukoopiad.md](varukoopiad.md), "Taastamine").

Uued seaded (`application.properties` muutused) tulevad jar-iga kaasa; uued saladused lisa `/etc/revkassa/revkassa.env`
faili ja vaata `deploy/revkassa.env.example`, mis muutus.
