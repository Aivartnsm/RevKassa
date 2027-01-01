# Laekuri tabeli reeglid

"Laekuri andmebaas 3.0" on Google Sheetsi tabel, millega laekur praegu töötab. See dokument kirjeldab, **mida tabel
arvutab**, et rakendus teeks sama. Taskid: B56–B66 ja F60–F69. Reeglid on kontrollitud tabeli enda salvestatud
tulemuste vastu: kõik nõuded, laekumised, võlad, täidetud nõuded, kuude kokkuvõte ja mallid arvutati algridadest uuesti.

**Tabelis on päris inimeste andmed.** Faili, nimesid, IBAN-e ega summasid ei panda repositooriumi, testidesse ega
dokumentidesse; testid kasutavad väljamõeldud ridu.

## Otsused (28.12.2026)

- **Linna kaupa:** nõuded, laekumised ja saldo on linna kaupa. Tabelis linna pole: seal on liikmel üks saldo.
- **Üks saldo linnas:** baar, nõuded ja laekumised on samas saldos (`member_balance`). Teise linna ettemaks võlga ei kata.
- **Liikmemaks nupuga**, nagu tabelis. Rakenduse automaatne kuutasu lülitatakse välja.
- **Liikme andmed rakenduses:** import üks kord, edasi muudetakse neid rakenduses.
- **Ürituse tasud** lähevad nõueteks.
- **Kõrgendatud liikmemaks** on lõpetatud; vajadusel lisatakse hiljem.
- **Tabel ja rakendus on mõnda aega korraga kasutusel** (vt punkt 11). Lõppkuupäeva veel pole.

## Lehed ja nende vasted

| Tabeli leht | Mis see on | Rakenduses |
|---|---|---|
| Nõuded | iga nõue ühe reana | "Nõuded" (B57, B58, F61) |
| Laekumised | iga laekumine ühe reana | "Laekumised" (B57, B58, F62) |
| Tasumata nõuded | filter nõuetest | "Nõuded", vaade "Tasumata" |
| Täidetud nõuded | tasutud nõuded + tasumise kuupäev | "Nõuded", vaade "Täidetud" |
| Tegevkonvendi võlad | võlgade koond + ühe liikme detail | "Võlad" (B59, F63) |
| Igakuised tulud | kuu aruanne allika järgi, graafik | "Igakuised tulud" (B60, F64) |
| Liikmemaksu nõuete mall, Nupud | kuutasu nimekiri ja nupp "Lisa liikmemaksud" | "Liikmemaks" (B61, F65) |
| Repartide mall | ühise kulu jagamine linna liikmetele | "Repart" (B62, F66) |
| Andmed | liikmete register (tuleb teisest tabelist) | liikme andmed (B56, F60) |

## Mõisted

- **Nõue**: summa, mille liige võlgneb. Võib olla 0 € (nt "(30 klubi)") ja negatiivne (parandus).
- **Laekumine**: liikme kasuks loetud raha. Pangaülekanne, sularaha, kuluaruanne (liige maksis ühingu kulu ise) või
  tasaarveldus. Võib olla negatiivne (tagasimakse).
- **Järjekord** on rea järjekord tabelis (`position`), **mitte kuupäev**. Uus rida läheb alati lõppu, ka tagantjärele
  kuupäevaga. Kuupäeva järgi sorteerides muutuks osa nõuete staatus.
- Kõik summad allpool on **ühe liikme ja ühe linna piires**. Nimede ja allikate võrdlus ei erista suur- ja väiketähti.
- "Täna" on kuupäev Tallinna aja järgi.

## 1. Nõude jääk ja staatus

Laekumised katavad nõudeid järjekorras, vanim rida enne. Laekumist ei seota kindla nõudega.

```
kumulatiivne nõue  J = liikme nõuete summa esimesest reast selle reani (kaasa arvatud)
laekunud kokku     P = liikme kõigi laekumiste summa
tasumata jääk      K = max(0, min(nõue, J − P))
staatus              = K = 0 → "Tasutud" · K = nõue → "Tasumata" · muidu "Osaliselt tasutud"
maksetähtaeg         = kuupäev + 21 päeva
KP filter            = kuupäeva kuu, "mm-yyyy"
```
0 € ja negatiivne nõue on alati "Tasutud".

## 2. Laekumise jääk ja staatus

```
kumulatiivne laekumine I = liikme laekumiste summa esimesest reast selle reani
nõutud kokku           N = liikme kõigi nõuete summa
kasutamata / ettemaks  J = max(0, min(laekumine, I − N))
staatus                  = J = 0 → "Seotud" · J = laekumine → "Ettemaks" · muidu "Osaliselt seotud"
```

## 3. Tasumata nõuded

Nõuded, mille jääk > 0 ja mille liikmel **pole väljaarvamise kuupäeva** (ka "?" loeb kuupäevaks). Veerud: nimi, algne
summa, mis, kuupäev, tasumata jääk, staatus, maksetähtaeg.

## 4. Täidetud nõuded

Kõik nõuded staatusega "Tasutud", ka 0 € ja väljaarvatud liikmete omad.

```
makse kuupäev            = esimene laekumine (järjekorras), mille kumulatiivne laekumine I ≥ nõude J;
                           sellist pole (nt 0 € nõue ilma laekumiseta) → nõude kuupäev
täieliku tasumise kuupäev = hilisem kahest: nõude kuupäev, makse kuupäev
täieliku tasumise kuu     = selle kuu, "yyyy-mm"
```
Veerud: nõude nimi, tunnus (nõude "mm-yyyy"), klient, nõude kuupäev, kogusumma, tasumise kuupäev, tasumise kuu.
Sorteeritud nõude nime ja siis tasumise kuupäeva järgi.

## 5. Tegevkonvendi võlad

**Kes on nimekirjas** (nime järgi sorteeritud):
- kõik tegevkonvendi liikmed, ka ilma võlata;
- vilistlaskogu liikmed, kellel pole väljaarvamise kuupäeva ja kelle saldo ei ole 0 **või** kellel on tasumata nõue.

**Veerud:** jrk, nimi, staatus, konvent (Tartu konvent / Tallinna konvent; muidu "Vilistlaskogu"), lahtisi nõudeid (arv
punktist 3), saldo = nõuded − laekumised (**positiivne = võlg, negatiivne = ettemaks**, rakenduse `member_balance` on vastupidise märgiga), üle
tähtaja = selle liikme jääkide summa, kus tähtaeg < täna, laekuri kommentaar.

**Päise arvud:** liikmeid kokku · võlglasi (saldo > 0) · lahtisi nõudeid · koguvõlg (ainult positiivsete saldode summa,
ettemakse ei lahutata) · üle tähtaja kokku. Päises on ka linnade IBAN-id.

**Värvid:** võlg punane, ettemaks roheline, 0 neutraalne.

**Valitud liige:** tasumata jääk või ettemaks, lahtiste nõuete arv ja nõuete tabel (jrk, mis, kuupäev, algne summa,
tasumata jääk, staatus). Nõudeid pole: "Sellel liikmel võlgnevused puuduvad (ettemaks: 12,00 €)" või "(saldo: 0,00 €)".

## 6. Igakuised tulud

Valikud: kuu (kuud, mil mõni nõue täielikult tasuti, uuemad ees) ja allikas (`Kõik`, `Swed Tartu`, `Swed Tallinn`).

**Allika rühm:** `Swed Tartu` ja `Kuluaruanne Tartu` → Swed Tartu · `Swed Tallinn` → Swed Tallinn · kõik muu (sularaha,
"Kuluaruanne" ilma linnata, SEB, tühi) → Muu.

**Täidetud nõude allikas:** liikme viimase (järjekorras) laekumise allikas, mille kuupäev ≤ tasumise kuupäev; pole → Muu.

- **Neli arvu:** tasutud nõuded kokku (nõude **kogusumma** tasumise kuus), laekumised kokku (laekumise kuupäeva kuu),
  tasutud nõuete arv (0 € nõuded kaasa arvatud), vahe = laekumised − tasutud nõuded.
- **Nõude nime järgi:** nimi, arv, summa, osakaal valitud allika tasutud nõuetest; suurem summa ees.
- **Graafik** "Suurimad tasutud nõuded (€)": 10 suurimat, horisontaalsed tulbad.
- **Viimased 20 kuud:** kuu, tasutud nõuded, laekumised, vahe, nõuete arv. Ei sõltu valikutest.
- **Allikate võrdlus** valitud kuul: Swed Tartu, Swed Tallinn, Muu samade veergudega.
- **Detailne nimekiri:** nõude nimi, tunnus, liige, nõude kuupäev, tasumise kuupäev, summa, allikas.

## 7. Liikmemaksu mall

Liikmed staatusega `ksv!` või `b!vil!`. Kuupäev on kõigil sama (leht "Nupud"), tähtaeg + 21 päeva.

| Tingimus (esimene, mis kehtib) | Summa | Mis |
|---|---|---|
| juhtsitud või kehtiv liikmemaksu vabastus | 0 € | Liikmemaks |
| 30-klubi | 30 € | 30 klubi liikmemaks |
| muu | 15 € | Liikmemaks |

`lihtl!` ja `reb!` liikmemaksu ei maksa.

**Nupp "Lisa liikmemaksud"** (Apps Scripti `lisaLiikmemaksud` järgi):
- lisab nõuete lõppu malli järjekorras ainult read, mille **summa > 0**; 0 € ridu (juhtsitud, vabastatud) ei lisata;
- iga rida: nimi, summa, mis, malli kuupäev, tähtaeg, allikas "Lisatud pp.kk" (**vajutamise** päev, mitte nõude kuupäev),
  tunnus nõude kuupäevast, kommentaar tühi;
- lõpus teade "Edukalt lisatud N uut nõuet (Allikas: "Lisatud pp.kk")!"; kui midagi lisada pole, "Lisatavaid nõudeid ei leitud!";
- kirju ei saada, kinnitust ei küsi ega kontrolli, kas sama kuu on juba lisatud.

## 8. Repartide mall

Sisend: linn, summa, seletus, kuupäev. Nimekirjas on liikmed, kelle **elukoht** on see linn (mitte konvent), kes ei ole
vilistlaskogus, kelle staatus on `ksv!`, `lihtl!` või `b!vil!` ja kellel pole kehtivat kohustusliku reparti vabastust.

| Tingimus | Summa | Mis |
|---|---|---|
| 30-klubi | 0 € | seletus + " (30 klubi)" |
| `lihtl!` | pool summast | seletus |
| muu | summa | seletus |

Tähtaeg + 21 päeva. Laekur muudab nimekirja enne lisamist (eemaldab, lisab, nt "+kaaslane").

## 9. Liikme andmed

Reeglid kasutavad ainult neid registri veerge: nimi ("Perenimi, Eesnimi"), e-post, staatus, põhiüksus (Tegevkonvent /
Vilistlaskogu), konvent, elukoht, väljaarvamise kuupäev, kokkulepe laekuriga, 30-klubi, liikmemaksu ja kohustusliku
reparti vabastuse lõpp, elus. Vabastus kehtib lõpukuupäevani; "x" on tähtajatu. Tegevkonvendi ja vilistlaskogu liige on
see, kes on elus, sellest üksusest ja väljaarvamise kuupäevata.

Staatus `er` = välja arvatud ja `juhtser` = ajutiselt juhtsitud: taseme annab siis `base_status`, juhtser ei ole välja arvatud.

Ülejäänud (sünni- ja surmaaeg, kodune aadress, telefon, akadeemilised vanemad, coetus, ametid, eriala, valve- ja
koosolekute vabastused, kvoorum) ükski laekuri leht ei kasuta ja **neid ei impordita**.

## 10. Vead tabelis, mida ei kopeerita

- **Maksetähtaja valemit ei ole alates oktoobrist 2026 allapoole kopeeritud**, seega "Üle tähtaja" ei sisalda uuemaid
  nõudeid. Rakenduses on tähtaeg igal nõudel.
- **Nõuete viimane rida jääb "Tegevkonvendi võlad" saldost välja** (nimega vahemik lõpeb rida varem).
- **Liikmemaksu nupp loeb mallist ainult 56 rida** (`A2:E57`) ja jätab ülejäänud liikmed teateta välja. Rakenduses piiri pole.
- **Liikmemaksu nupp ei hoiata topeltlisamise eest.** Rakendus hoiatab, aga lubab.
- "Laekuri kommentaar" on käsitsi veerg automaatselt sorteeruva nimekirja kõrval ja võib sattuda vale liikme juurde.
  Rakenduses on kommentaar liikme küljes.
- Üks nõue ja kolm laekumist on nimel, mida registris pole; ühel laekumisel pole nime. Import näitab need eraldi.
- Allika rühm vaatab täpset teksti: "Kuluaruanne" ilma linnata läheb rühma Muu. See on **kopeeritud** (6), aga uusi
  allikaid valitakse nimekirjast.

## 11. Baar samas saldos ja paralleelne kasutus

**Baar järjekorras.** Tabelis baarioste regulaarselt pole. Rakenduses on iga (tagasi võtmata) ost järjekorras nagu nõue, ostu
hetke kohal; laekumine katab vanima rea, olgu see ost või nõue. Seega võib nõue, mis tabelis on "Tasutud", olla rakenduses
"Tasumata", kui sama raha kattis varasema ostu.

```
saldo (laekuri märgiga, + = võlg) = nõuded + baariostud − laekumised = −member_balance
```

**Kaks arvutust.** Kõik lehed näitavad arvutust koos baariga. Tabeliga võrdlemiseks tehakse sama arvutus **ilma baarita**;
see peab andma tabeli numbrid. Linnad liidetakse: liikme linnade saldode summa = tabeli saldo.

**Paralleelse kasutuse ajal:**
- tabel on õige allikas; rakendus loeb tabelit üles laaditud failist ega kirjuta sinna kunagi;
- kui liige maksab baarivõla pangas, läheb laekumine ka tabelisse ja seal tekib ettemaks, sest ostu tabelis pole. Selle
  vältimiseks võib laekur lisada tabelisse kuu lõpus nõude "Baar kk-aaaa" rakenduse kuusummaga. Võrdlus tunneb selle ära ega
  impordi seda, muidu loetaks baar kaks korda;
- tasu lisatakse mõlemas kohas eraldi ("Lisa liikmemaksud" ka rakenduses) või võetakse rakendusse võrdluse kaudu.
