# RevKassa — andmemudel

PostgreSQL 16. See dokument on skeemi kavand. Skeem ise on SQL failides kaustas `docs/database/`:

- `1_reset_database.sql` — kustutab ja loob uuesti `public` skeemi (ainult arenduses!)
- `2_create.sql` — loob kõik tabelid, piirangud, indeksid ja viis algset liikmetaset
- `3_import.sql` — arenduse näidisandmed (liikmed, tooted, ...)

Skripte käivitatakse käsitsi (IntelliJ Database konsool või `psql`). Hibernate ainult valideerib
(`ddl-auto=validate`). Tootmise andmebaasi muudetakse käsitsi muudatusskriptiga kaustas
`docs/database/muudatused/` (vt skill `muuda-andmebaasi-skeemi`); `2_create.sql` uuendatakse samas
muudatuses, et see kirjeldaks alati kogu praegust skeemi.

Konventsioonid
- Tabelinimed ainsuses, `snake_case`. Primaarvõtmed `id bigint generated always as identity`.
- Raha: `*_cents bigint`, eurosendid. Kogused: `integer`, ühikutes (pudelid/purgid).
- Ajatemplid: `timestamptz`, vaikimisi `now()`.
- Enumid on `text` koos `CHECK` piiranguga (Javas `@Enumerated(EnumType.STRING)`).
- Pearaamatud (`account_entry`, `stock_movement`) on ainult lisatavad: ridu ei muudeta ega kustutata.
- 18 tabelit: 8 põhitabelit, `membership_fee`, `membership_charge`, `invoice`, sisselogimise jaoks
  `trusted_device` ja `password_token` ning ürituste jaoks `membership_level`, `event`,
  `event_level_fee`, `event_participant`, `event_budget_line`.
  Nimed on inglise keeles, kuigi UI on eesti keeles.

```mermaid
erDiagram
    member ||--o{ purchase : makes
    member ||--o{ payment : reports
    member |o--o| organisation : "last updated"
    member ||--o{ account_entry : "balance history"
    member ||--o{ member_balance : "balance per city"
    member ||--o{ claim : owes
    member |o--o{ receipt : paid
    claim |o--o{ account_entry : "changes the balance"
    receipt |o--o{ account_entry : "changes the balance"
    city ||--o{ member_balance : "owed to"
    member ||--o{ member_favourite : stars
    product ||--o{ member_favourite : "starred as"
    purchase ||--|{ purchase_line : contains
    product ||--o{ purchase_line : "sold as"
    product ||--o{ stock_movement : "stock history"
    purchase ||--o{ stock_movement : "SALE rows"
    purchase ||--o{ account_entry : "PURCHASE rows"
    payment ||--o| account_entry : "PAYMENT row"
    member ||--o{ membership_charge : "charged monthly"
    membership_charge ||--|{ account_entry : "FEE rows"
    member ||--o{ invoice : "emailed"
    membership_level ||--o{ member : "level of"
    city ||--o{ member : "home city of"
    city |o--o{ role : "rights in"
    role ||--|{ role_permission : opens
    member ||--o{ member_role : has
    role ||--o{ member_role : "given to"
    event ||--|{ event_level_fee : "fee per level"
    membership_level ||--o{ event_level_fee : priced
    event ||--o{ event_participant : has
    member ||--o{ event_participant : attends
    event_participant ||--o{ account_entry : "EVENT_FEE rows"
    claim |o--o{ event_participant : "charged fee"
    event ||--o{ event_budget_line : budget
    member ||--o| sheet_import : imported
    member ||--o{ sheet_check : compared
    member ||--o{ trusted_device : "registered by"
    member ||--o{ password_token : "set-password links"
```
`membership_fee` hoiab taseme tasu ajas; tasurida kopeerib taseme ja summa.

## Tabelid

### member
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| email | text | unikaalne `lower(email)` järgi; parooliga sisselogimine, parooli lingid, arved. null = ei saa parooliga sisse ega kirju; `ADMIN`-il kohustuslik (B56) |
| display_name | text not null | näidatakse pärast sisselogimist |
| pin_hmac | text | unikaalne; HMAC-SHA256(serveri võti, 6-kohaline PIN), hex; null = PIN-i pole (B56) |
| password_hash | text | bcrypt; null = liige pole parooli veel lingi kaudu määranud (sisse saab ainult PIN-iga tahvlis) |
| role | text not null | sisseehitatud roll: `MEMBER` \| `ADMIN` (admin tohib kõike); admini loodud rollid on tabelis `role` |
| active | boolean not null default true | mitteaktiivne liige ei saa sisse logida |
| fee_exempt | boolean not null default false | ajalugu, ei mõjuta enam midagi (B61); vabastus on `dues_exempt_until` |
| flat_fee_club | boolean not null default false | 30-klubi: liikmemaks on linna `club_dues_cents`, ürituste osalustasu alati 0 € |
| level_id | bigint not null FK membership_level | liikmetase; määrab kuu- ja ürituse tasud |
| home_city_id | bigint not null FK city | kodulinn (B51) |
| register_name | text | "Perenimi, Eesnimi", unikaalne `lower(register_name)` järgi; laekuri lehtede järjekord (B56) |
| main_unit | text | `ACTIVE` (tegevkonvent) \| `ALUMNI` (vilistlaskogu) \| null |
| convent_city_id | bigint FK city | konvent |
| residence_city_id | bigint FK city | elukoht, repartide jaoks |
| resigned | boolean not null default false | välja arvatud; kuupäev võib olla teadmata |
| resigned_on | date | ainult siis, kui `resigned` |
| deceased | boolean not null default false | |
| dues_exempt_until | date | liikmemaksu vabastuse viimane päev (kaasa arvatud); 9999-12-31 = tähtajatu |
| repart_exempt_until | date | kohustusliku reparti vabastuse viimane päev, samamoodi |
| treasurer_agreement | text | kokkulepe laekuriga |
| treasurer_comment | text | laekuri kommentaar |
| disciplined | boolean not null default false | juhtsitud: liikmemaksu ei maksa |
| pin_changed_at | timestamptz | |
| created_at | timestamptz not null | |
| version | bigint not null default 0 | optimistlik lukk |

### trusted_device
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | nt "Baaritahvel" |
| token_hash | text not null | unikaalne; SHA-256(küpsise `REVKASSA_DEVICE` token), hex. Tokenit ennast ei salvestata |
| created_by | bigint not null FK member | admin, kes seadme registreeris |
| created_at | timestamptz not null | |
| last_used_at | timestamptz | viimane PIN-iga sisselogimine selles seadmes |
| revoked_by | bigint FK member | admin |
| revoked_at | timestamptz | seatud = seade pole enam usaldatud |
| city_id | bigint not null FK city | tahvli linn: ostud ja valve selles tahvlis on alati selles linnas (B52a) |

Ainult usaldatud seadmes (kehtiv, tühistamata küpsis) saab PIN-iga sisse logida. Ridu ei kustutata.

### password_token
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | |
| token_hash | text not null | unikaalne; SHA-256(lingis olev token), hex |
| purpose | text not null | `INVITE` (konto loomine, 7 päeva) \| `RESET` ("Unustasid parooli?", 1 tund) |
| expires_at | timestamptz not null | |
| used_at | timestamptz | seatakse kasutamisel või kui sama liikme uuem link kasutatakse / saadetakse |
| created_by | bigint FK member | admin; null = liige küsis ise (`RESET`) |
| created_at | timestamptz not null | |

Link kehtib, kui `used_at is null` ja `expires_at > now()`. Ühekordne.

### product
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | iga linn müüb oma tooteid, laoseis käib tootega kaasas; loomisel määratud, ei muutu (B52b) |
| name | text not null | nt "Saku Originaal" |
| style | text | nt "Lager", valikuline |
| volume_ml | integer | nt 500 |
| price_cents | bigint not null | praegune müügihind, > 0 |
| cost_cents | bigint | praegune ostuhind (admin muudab), ≥ 0; null = määramata. Ainult adminile, marginaali jaoks |
| stock_qty | integer not null default 0 | vahemälu `sum(stock_movement.quantity_delta)`; võib minna negatiivseks |
| low_stock_threshold | integer not null default 6 | ülevaate hoiatuse piir |
| sort_order | integer not null default 0 | järjekord ostuvaates |
| active | boolean not null default true | peidetud ostuvaatest, kui false |
| image_version | integer | null = pilti pole; suureneb iga üleslaadimisega (pildi URL-is `?v=`, et brauser võtaks uue). Muudetakse eraldi päringuga, mis ei puuduta `version`-it |
| shape | text not null default 'BOTTLE' | `BOTTLE` \| `CAN` — nii joonistab ostuvaade toote, millel pilti pole |
| label_color | text | `#RRGGBB` (suurtähed, CHECK); joonistatud etiketi värv, null = hall |
| created_at, updated_at | timestamptz not null | |
| version | bigint not null default 0 | optimistlik lukk |

### product_image
| veerg | tüüp | märkused |
|---|---|---|
| product_id | bigint PK FK→product | üks pilt toote kohta |
| content_type | text not null | `image/jpeg` või `image/png` (läbipaistvusega pilt jääb PNG-ks) |
| image_data | bytea not null | serveri vähendatud pilt (max 240×240), mitte originaal |
| updated_at | timestamptz not null | |

Pilt on andmebaasis, et öine varukoopia sisaldaks ka pilte. Pildi eemaldamisel rida kustutatakse ja `product.image_version` = null.

### purchase
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | |
| city_id | bigint not null FK city | linn, kus ost tehti (tahvli linn või telefonis valitud); kõik read selle linna toodetest (B52b) |
| total_cents | bigint not null | ridade summa, > 0 |
| status | text not null | `COMPLETED` \| `REVERSED` |
| created_at | timestamptz not null | |
| reversed_at | timestamptz | seatakse tagasivõtmisel |
| reversed_by | bigint FK member | liige ise või admin |
| payment_method | text not null default `BALANCE` | `BALANCE` (saldolt) \| `CASH` (sularahas kassasse: saldo ei muutu, raha läheb `cash_movement`-i) |
| request_id | uuid | unikaalne; kliendi genereeritud ostu id — sama id uuesti (katkenud ühendus, topeltvajutus) tagastab juba salvestatud ostu, uut ei tehta |
| position | bigint not null | unikaalne; koht nõuetega ühises järjekorras (`ledger_position_seq`, B57) |

### purchase_line
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| purchase_id | bigint not null FK purchase | |
| product_id | bigint not null FK product | |
| quantity | integer not null | > 0 |
| unit_price_cents | bigint not null | hind müügi hetkel |
| unit_cost_cents | bigint | toote ostuhind müügi hetkel (≥ 0); null = tollal määramata → müügiaruanne kasutab toote praegust ostuhinda |

### organisation
| veerg | tüüp | märkused |
|---|---|---|
| id | integer PK | identity |
| city_id | bigint not null FK city | unikaalne: üks rida linna kohta (B52a); rida luuakse koos linnaga |
| name | text | saaja nimi pangaülekandel ja arvel; null = seadistamata |
| iban | text | normaliseeritud (tühikuteta, suurtähed), mod 97 kontrolliga; null = seadistamata |
| updated_by | bigint FK member | admin, kes viimati muutis |
| updated_at | timestamptz | |
| version | bigint not null | optimistlik lukk |
| dues_cents | bigint not null default 1500 | > 0; liikmemaks, mille laekur linna liikmetele lisab (B61) |
| club_dues_cents | bigint not null default 3000 | > 0; sama 30-klubi liikmetele |

`2_create.sql` lisab esimesele linnale rea tühjade väärtustega; admin täidab selle rakenduses. Kassa ja arvete
numeratsioon lukustavad linna rea (`SELECT … FOR UPDATE`).

### payment
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | kes maksis |
| city_id | bigint not null FK city | linn, kelle IBAN-ile maksti; selle linna admin kinnitab, ei muutu (B52c) |
| amount_cents | bigint not null | > 0 |
| method | text not null | `BANK_TRANSFER` (ainus viis; veerg jääb tulevase kaarditerminali jaoks) |
| reference | text | panga viide / liikme märkus |
| status | text not null | `PENDING` \| `CONFIRMED` \| `REJECTED` |
| reported_at | timestamptz not null | |
| decided_by | bigint FK member | admin |
| decided_at | timestamptz | |
| decision_note | text | nt tagasilükkamise põhjus |

### member_favourite
| veerg | tüüp | märkused |
|---|---|---|
| member_id | bigint not null FK member | PK osa 1 |
| product_id | bigint not null FK product | PK osa 2 |
| position | integer not null | järjekord liikme ostuvaates, liikme piires (kõik linnad kokku) unikaalne |
| created_at | timestamptz not null | |

Primaarvõti `(member_id, product_id)`. Igas linnas on oma nimekiri (linna ütleb toode): salvestamine
asendab ühes transaktsioonis (delete + insert) ainult selle linna read, uued positsioonid tulevad teiste linnade omade
järele (B52b). Mitteaktiivsed tooted
jäävad alles, aga neid ei näidata. `ON DELETE CASCADE` liikmelt on siin lubatud — see on
eelistus, mitte pearaamat.

### member_balance (B53)
| veerg | tüüp | märkused |
|---|---|---|
| member_id | bigint not null FK member | PK osa 1, `ON DELETE CASCADE` (vahemälu) |
| city_id | bigint not null FK city | PK osa 2 |
| balance_cents | bigint not null | vahemälu: liikme `account_entry` ridade summa selles linnas; negatiivne = võlg sellele linnale |

Rea puudumine tähendab saldot 0. Linnade saldod ei tasaarveldu: võlga ühes linnas ei kata ettemaks teises.

### account_entry (rahapearaamat)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | |
| city_id | bigint not null FK city | linn, mille saldot rida muudab: ostu, makse, tasu või ürituse linn; parandusel admini valitud linn (B53) |
| type | text not null | `PURCHASE` \| `PURCHASE_REVERSAL` \| `PAYMENT` \| `ADJUSTMENT` \| `MEMBERSHIP_FEE` \| `MEMBERSHIP_FEE_WAIVER` \| `EVENT_FEE` \| `EVENT_FEE_REVERSAL` \| `CLAIM` \| `RECEIPT` |
| amount_cents | bigint not null | märgiga, ≠ 0: ost ja tasu negatiivsed, makse ja tühistus positiivsed |
| purchase_id | bigint FK purchase | `PURCHASE*` jaoks |
| payment_id | bigint FK payment | `PAYMENT` jaoks, unikaalne |
| membership_charge_id | bigint FK membership_charge | `MEMBERSHIP_FEE*` jaoks; unikaalne koos `type`-iga (üks tasu- ja üks tühistusrida tasu kohta) |
| event_participant_id | bigint FK event_participant | `EVENT_FEE*` jaoks (ainult enne B63 tehtud read) |
| claim_id | bigint FK claim | nõue, mille rida tekitas või muutis (B57) |
| receipt_id | bigint FK receipt | sama laekumise kohta; igal real peale `PURCHASE*` on täpselt üks neist kahest |
| note | text | kohustuslik `ADJUSTMENT` ja `MEMBERSHIP_FEE_WAIVER` puhul |
| created_by | bigint FK member | null = kirjutas rakendus ise (kuine tasutöö) |
| created_at | timestamptz not null | |

### claim (nõuded, B57)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | |
| city_id | bigint not null FK city | kelle saldos nõue on |
| position | bigint not null | unikaalne, `ledger_position_seq`; laekumised katavad nõudeid ja oste selles järjekorras, mitte kuupäeva järgi |
| amount_cents | bigint not null | positiivne = liige võlgneb; 0 ja negatiivne (parandus) lubatud |
| description | text not null | "Mis" |
| claim_date | date not null | |
| due_date | date not null | vaikimisi `claim_date` + `revkassa.claim.due-days` (21) |
| source | text | nt "Lisatud 01.12", "Parandus" |
| transaction_type | text | "Tehinguliik"; imporditud nõuetel kuu, nt "11-2026" (B65) |
| note | text | laekuri märkus |
| type | text not null | `MANUAL` \| `DUES` \| `REPART` \| `EVENT` \| `IMPORT` |
| batch_id | uuid | koos lisatud nõuetel sama |
| created_by | bigint FK member | null = rakendus ise |
| created_at | timestamptz not null | |
| version | bigint not null | optimistlik lukk |
| deleted_at, deleted_by | timestamptz, bigint FK member | kustutatud rida jääb alles, aga ei loe kusagil |

Jääki, staatust ja täieliku tasumise kuupäeva ei salvestata: `ClaimRepository.findStates` arvutab need (LAEKURI-TABEL.md 1, 4, 11).

### receipt (laekumised, B57)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint FK member | null = maksja teadmata: ei muuda kellegi saldot |
| city_id | bigint not null FK city | |
| position | bigint not null | unikaalne, sama jada mis nõuetel |
| amount_cents | bigint not null | negatiivne = tagasimakse |
| description | text | pangaselgitus või paranduse põhjus |
| receipt_date | date not null | |
| source | text | allika nimi; tekst, mitte viide, et imporditud read jääksid muutmata |
| transaction_type | text | tehinguliik |
| note | text | laekuri kommentaar (B65) |
| created_by, created_at, version, deleted_at, deleted_by | | nagu `claim` |

Kasutamata osa ja staatus: `ReceiptRepository.findStates` (LAEKURI-TABEL.md 2, 11).

### receipt_source (laekumise allikad, B57)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | `lower(name)` unikaalne |
| report_group | text not null | `SWED_TARTU` \| `SWED_TALLINN` \| `OTHER`; nimekirjas puuduv allikas loeb rühma `OTHER` |
| active | boolean not null | |

### sheet_import (laekuri tabeli import, B65)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| file_hash | text not null | SHA-256 failist, hex; faili ei salvestata |
| member_count, claim_count, receipt_count | int not null | mitu rida imporditi |
| difference_count | int not null | mitu tabeli tulemust erines rakenduse arvutusest |
| created_by | bigint not null FK member | admin |
| created_at | timestamptz not null | |
| parallel_ended_at, parallel_ended_by | timestamptz, bigint FK member | paralleelne kasutus tabeliga lõpetatud (B66); mõlemad või kumbki mitte |

Kõige rohkem üks rida: imporditakse üks kord. Imporditud ridade `position` on rea number tabelis; rakenduse varasemad nõuded,
laekumised ja ostud nihutatakse samas järjekorras nende järele. Imporditud saldoridade `created_at` on nõude või laekumise kuupäev.

### sheet_check (võrdlused laekuri tabeliga, B66)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| file_hash | text not null | SHA-256 failist, hex; faili ei salvestata |
| only_in_sheet_count, only_in_app_count, changed_count | int not null | nõuded ja laekumised kokku |
| order_count | int not null | liikmed, kelle read on teises järjekorras |
| balance_count, month_count | int not null | erinevad saldod ja kuud, ilma baarita, linnad liidetud |
| bar_count | int not null | "Baar kk-aaaa" read, mille summa pole rakenduse kuusumma |
| created_by | bigint not null FK member | admin |
| created_at | timestamptz not null | |

Ainult arvud: näha, millal tabel ja rakendus klapivad.

### stock_movement (laopearaamat)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| product_id | bigint not null FK product | |
| type | text not null | `DELIVERY` \| `SALE` \| `SALE_REVERSAL` \| `STOCKTAKE` \| `WRITE_OFF` |
| quantity_delta | integer not null | märgiga, ≠ 0: tarne positiivne, müük negatiivne |
| unit_cost_cents | bigint | ostuhind, `DELIVERY` jaoks (marginaali aruanded) |
| purchase_id | bigint FK purchase | `SALE*` jaoks |
| note | text | |
| created_by | bigint not null FK member | |
| created_at | timestamptz not null | |

### cash_movement (kassa pearaamat)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | igas linnas oma kassa; `SALE*` ridadel ostu linn (B52c) |
| type | text not null | `SALE` (+) \| `SALE_REVERSAL` (−) \| `WITHDRAWAL` (−, viidud panka) \| `DEPOSIT` (+, vahetusraha) \| `CORRECTION` (±, loenduse vahe) |
| amount_cents | bigint not null | märgiga; märk sõltub tüübist (CHECK) |
| purchase_id | bigint FK purchase | täpselt `SALE*` ridadel; (purchase_id, type) unikaalne |
| note | text | adminile kohustuslik (`WITHDRAWAL`, `DEPOSIT`, `CORRECTION`) |
| created_by | bigint not null FK member | ostja (`SALE`), tagasivõtja või admin |
| created_at | timestamptz not null | |

Ainult lisatav. Linna kassa jääk = selle linna `sum(amount_cents)`; vahemälu veergu pole.

### membership_fee
Ajalugu: kuni B61-ni võttis rakendus kuutasu ise; `membership_fee` ja `club_fee` ei mõjuta enam midagi ja uusi ridu ei teki.

| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | tasu maksavad liikmed, kelle kodulinn see on (B52d) |
| level_id | bigint not null FK membership_level | |
| amount_cents | bigint not null | ≥ 0; 0 = sellelt tasemelt tasu ei võeta |
| valid_from | date not null | kuu esimene päev |
| created_by | bigint not null FK member | admin |
| created_at | timestamptz not null | |

Unikaalne `(city_id, level_id, valid_from)`. Taseme tasu linnas kuu jaoks on selle linna rida, mille `valid_from` on
hiliseim ≤ see kuu; rea puudumine = 0. Rida, mille kuu eest on sellelt tasemelt juba tasu võetud, ei muutu enam
kunagi (tasu kopeeritakse `membership_charge`-i), nii et ajalugu jääb nähtavaks ja tasu tõus ei muuda varasemaid
kuid. Veel võtmata kuu rida võib admin asendada (vale summa parandamine). `2_create.sql` tasusid ei loo (adminid määravad).

### club_fee
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | tasu maksavad klubi liikmed, kelle kodulinn see on (B52d) |
| amount_cents | bigint not null | ≥ 0 |
| valid_from | date not null | kuu esimene päev; unikaalne `(city_id, valid_from)` |
| created_by | bigint FK member | null = skeemiga loodud algrida |
| created_at | timestamptz not null | |

30-klubi ("35€ klubi") kuutasu enne B61. Praegune summa on `organisation.club_dues_cents`.

### membership_charge
Ajalugu nagu `membership_fee`: uusi ridu ei teki, vanu saab tühistada.

| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | |
| city_id | bigint not null FK city | liikme kodulinn tasu võtmisel, ei muutu (B52d) |
| month | date not null | tasustatud kuu esimene päev |
| level_id | bigint not null FK membership_level | liikme tase tasu võtmisel |
| amount_cents | bigint not null | > 0, kopeeritud selle taseme `membership_fee`-st |
| status | text not null | `CHARGED` \| `WAIVED` |
| created_at | timestamptz not null | |
| waived_by | bigint FK member | admin |
| waived_at | timestamptz | |
| waive_note | text | kohustuslik, kui `WAIVED` |
| club_fee | boolean not null default false | tasu on klubitasu (`club_fee`), mitte taseme tasu |

Unikaalne `(member_id, month)` — liikmelt ei saa kunagi ühe kuu eest kaks korda tasu võtta.
Kui tasu on 0, rida ei kirjutata.

### invoice
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | linn, kelle saaja nimi ja IBAN arvel on; ei muutu (B52d) |
| number | text not null | `YYYY-NNNN` linna ja aasta kaupa, unikaalne `(city_id, number)`; ka makse selgitus |
| member_id | bigint not null FK member | |
| email_to | text not null | kasutatud aadress, kopeeritud liikmelt |
| amount_cents | bigint not null | > 0, võlg selles linnas saatmise hetkel (`-balance_cents`); uuesti saatmisel uuendatakse |
| due_date | date not null | |
| status | text not null | `SENT` \| `FAILED` |
| error | text | SMTP viga, kui `FAILED` |
| sent_by | bigint not null FK member | admin |
| created_at | timestamptz not null | |
| sent_at | timestamptz | viimane õnnestunud saatmine |

Arve on maksenõude kirje; see ei muuda kunagi saldot.

### city
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | unikaalne `lower(name)` järgi, nt "Tallinn" |
| active | boolean not null default true | mitteaktiivset linna uutele valikutele ei pakuta; vähemalt üks jääb aktiivseks |
| created_at | timestamptz not null | |

`2_create.sql` loob esimese linna "Tallinn" (ümbernimetatav). Linna ei kustutata kunagi, ainult võetakse kasutusest maha.

### membership_level
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | unikaalne `lower(name)` järgi, nt "Täisliige" |
| sort_order | integer not null | järjekord nimekirjades ja tasutabelites |
| active | boolean not null default true | kasutusest maha võetud tasemel jäävad liikmed alles, aga seda ei pakuta |
| pays_dues | boolean not null default false | maksab laekuri liikmemaksu (B56) |
| repart_percent | integer | osa repardist, 1–100; null = pole repartide nimekirjas |
| created_at | timestamptz not null | |

`2_create.sql` loob tasemed Täisliige, Noorliige, Vilistlane, Toetajaliige, Auliige ning laekuri tabeli staatused
`ksv!`, `b!vil!` (liikmemaks, repart 100), `lihtl!` (repart 50), `reb!`, `vil!`, `lihtvil!`, `küll!` (kõik ümbernimetatavad). Taset, millele viitab liige või osaleja, ei saa kustutada, ainult kasutusest maha võtta.

### event
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| city_id | bigint not null FK city | korraldav linn, loomisel määratud, ei muutu; osaleda saavad kõigi linnade liikmed (B52e) |
| name | text not null | nt "Jõulupidu 2026" |
| starts_at | timestamptz not null | |
| location | text | |
| description | text | |
| status | text not null | `DRAFT` (liikmed ei näe) \| `PUBLISHED` (liikmed näevad) \| `CLOSED` \| `CANCELLED`; muuta saab ainult `DRAFT`/`PUBLISHED` |
| signup_open | boolean not null default false | liikmed saavad registreeruda; `CHECK`: tõene ainult `PUBLISHED` üritusel |
| created_by | bigint not null FK member | admin |
| created_at, updated_at | timestamptz not null | |
| version | bigint not null default 0 | optimistlik lukk |

### event_level_fee
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| event_id | bigint not null FK event | `ON DELETE CASCADE` |
| level_id | bigint not null FK membership_level | |
| valid_from | date | hinnaperioodi algus (Tallinna kuupäev); null = algusest |
| amount_cents | bigint not null | ≥ 0 |

Unikaalne `(event_id, level_id, valid_from)` (`NULLS NOT DISTINCT`). Hinnaperioodid: nt algusest 15 €, alates
01.12 25 €, peopäeval 40 €. Osaleja tasu on tema taseme summa perioodis, kuhu jääb tema liitumise päev
(`added_at` Tallinna kuupäev); kui tasemel sellel perioodil rida pole, on tasu 0. Salvestatakse ka 0 € read,
et ainult 0 € summadega periood (nt "peopäeval tasuta") säiliks.

### event_mandatory_level
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| event_id | bigint not null FK event | |
| level_id | bigint not null FK membership_level | (event_id, level_id) unikaalne |

Tasemed, kelle liikmetele on osalemine kohustuslik (nt Täisliige). Avaldamisel lisatakse nende tasemete aktiivsed
liikmed osalejateks (tasu taseme järgi). Hiljem lisab admin puuduolevad nupuga; liiget, kelle admin eemaldas
(vabandatud), uuesti ei lisata.

### event_participant
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| event_id | bigint not null FK event | |
| member_id | bigint not null FK member | |
| level_id | bigint not null FK membership_level | kopeeritakse lisamisel |
| fee_cents | bigint not null | ≥ 0, kopeeritakse lisamisel `event_level_fee`-st |
| status | text not null | `ACTIVE` \| `REMOVED` |
| added_by | bigint not null FK member | admin või liige ise (= iseregistreerimine) |
| added_at | timestamptz not null | |
| removed_at | timestamptz | |
| charged_at | timestamptz | millal tasu võeti ("Võta tasud" / sulgemine); null = veel võtmata |
| claim_id | bigint FK claim | võetud tasu nõue; null = veel võtmata või enne B63 võetud 0 € tasu |

Liitumisel kopeeritakse tase ja tasu (liitumise päeva hinnaperioodist); saldo ei muutu. Kui admin tasud võtab,
tehakse igale osalejale nõue (`claim.type = EVENT`, ka 0 €) ning täidetakse `charged_at` ja `claim_id`. Admin saab osaleja
tasu muuta: enne võtmist muutub ainult `fee_cents`, pärast võtmist ka nõude summa. Eemaldamine ja tühistamine kustutavad
nõude. Enne B63 tehti nõude kõrvale `EVENT_FEE` ja `EVENT_FEE_REVERSAL` saldoread; uusi ei teki.
Unikaalne `(event_id, member_id)`: eemaldatud liikme uuesti lisamine teeb rea taas `ACTIVE`-iks
praeguse taseme, uue liitumisaja ja selle tasuga ning `charged_at = null`, `claim_id = null`.

### event_budget_line
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| event_id | bigint not null FK event | `ON DELETE CASCADE` (planeerimisandmed, mitte pearaamat) |
| category | text not null | `DRINKS` \| `SNACKS` \| `FOOD` \| `ENTERTAINMENT` \| `VENUE` \| `DECORATION` \| `OTHER` |
| description | text not null | nt "Saku Originaal, 3 kasti" |
| planned_cents | bigint not null | ≥ 0 |
| actual_cents | bigint | ≥ 0, täidetakse pärast ostmist |
| note | text | |
| source | text not null default 'MANUAL' | `MANUAL` \| `AI` (vastu võetud abilise ettepanek) |
| sort_order | integer not null default 0 | |
| created_by | bigint not null FK member | |
| created_at, updated_at | timestamptz not null | |

### audit_log (tegevuste logi)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| created_at | timestamptz not null | |
| actor_id | bigint FK member | kes tegi; null = süsteem (nt vana kuutasude töö) või tundmatu (ebaõnnestunud sisselogimine) |
| actor_name | text | tegija nimi tol hetkel; täidetud, kui `actor_id` on |
| login_method | text | `PIN` \| `PASSWORD`; null süsteemil ja väljaspool päringut |
| category | text not null | `AUTH` \| `ORGANISATION` \| `MEMBER` \| `BALANCE` \| `PAYMENT` \| `FEE` \| `INVOICE` \| `PRODUCT` \| `STOCK` \| `CASH` \| `EVENT` \| `LEVEL` \| `DEVICE` \| `VALVE` \| `PURCHASE` \| `CITY` \| `ROLE` \| `CLAIM` \| `RECEIPT` (CHECK) |
| action | text not null | `AuditActionEnum` (nt `PRODUCT_UPDATED`); CHECK-i pole, uus tegevus ei vaja skeemimuudatust |
| target_type | text | millega: `MEMBER`, `PRODUCT`, `EVENT`, `PAYMENT`, `INVOICE`, `DEVICE`, `PURCHASE`, `MEMBERSHIP_LEVEL`, `ORGANISATION`, `VALVE_REPORT`, `ROLE` |
| target_id | bigint | sihtmärgi id (FK-ta: nt kustutatud tase) |
| target_name | text | sihtmärgi nimi tol hetkel (makse, ost, arve: liikme nimi) |
| details | text | eesti keeles, ainult muutunud väljad, nt `hind 2,50 € → 2,80 €`; kunagi PIN-i, parooli ega tokenit |
| city_id | bigint FK city | linn, kus tegevus tehti (linnaga seotud tegevustel), filtreerimiseks |

Ainult lisatav. Rida kirjutatakse samas transaktsioonis kui muudatus (ebaõnnestunud muudatus rida ei jäta);
ebaõnnestunud sisselogimine eraldi transaktsioonis (tegijat pole). Sisestatud tundmatut e-posti ei salvestata.
Logi algab B46 paigaldamisest.

### role (B54)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | unikaalne `lower(name)` järgi, nt "Laekur Tartu" |
| city_id | bigint FK city | linn, kus õigused kehtivad; null = kõik linnad |
| created_at | timestamptz not null | |
| version | bigint not null default 0 | optimistlik lukk; tõuseb ka siis, kui muutuvad ainult õigused |

### role_permission (B54)
| veerg | tüüp | märkused |
|---|---|---|
| role_id | bigint not null FK role | PK osa 1, `ON DELETE CASCADE` |
| page | text not null | PK osa 2; `AdminPageEnum` (CHECK): `DASHBOARD`, `PAYMENTS`, `CASH`, `INVOICES`, `FEES`, `CLAIMS`, `RECEIPTS`, `DEBTS`, `MONTHLY_INCOME`, `REPORTS`, `PRODUCTS`, `DELIVERY`, `STOCKTAKE`, `VALVE`, `IMAGE_LIBRARY`, `EVENTS`, `MEMBERS`, `LOGS`, `DEVICES` |
| level | text not null | `VIEW` \| `EDIT` (CHECK); `EDIT` sisaldab `VIEW`-d |

Puuduv leht on rollile suletud. Uus leht vajab nii enum'i väärtust kui ka CHECK-i muudatust.

### member_role (B54)
| veerg | tüüp | märkused |
|---|---|---|
| member_id | bigint not null FK member | PK osa 1 |
| role_id | bigint not null FK role | PK osa 2, `ON DELETE CASCADE`: rolli kustutamine võtab selle liikmetelt ära |

Liikmel võib olla mitu rolli, õigused liituvad.

### valve_level
| veerg | tüüp | märkused |
|---|---|---|
| city_id | bigint not null FK city | PK osa 1 (B52c) |
| level_id | bigint not null FK membership_level | PK osa 2; selle taseme liikmed näevad selles linnas valve lehte (adminid alati); taseme kustutamisel kaob ka rida |

Esimeses linnas algul Täisliige, uues linnas ainult adminid. Admin valib tasemed linna kaupa (`PUT /api/admin/valve/levels?cityId=`).

### valve_report
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| member_id | bigint not null FK member | kes valves oli |
| city_id | bigint not null FK city | linn, kus valvati; loendused on selle linna õlu ja kassa (B52c) |
| note | text | "Märkused viimasest valvest" |
| products_counted | integer | > 0; null = õlut ei loendatud (tooted on `valve_report_line`-is, parandused `stock_movement` `STOCKTAKE` read, märkusega "Valve") |
| cash_counted_cents | bigint | null = kassat ei loendatud (vahe on `cash_movement` `CORRECTION` rida) |
| cash_expected_cents | bigint | kassa jääk enne loendust; täidetud täpselt siis, kui `cash_counted_cents` on |
| created_at | timestamptz not null | |

Vähemalt üks: märkus, õlleloendus või kassaloendus (CHECK). Kanne, loendused ja logirida on üks transaktsioon.

### valve_report_line (B67)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| valve_report_id | bigint not null FK valve_report | |
| position | integer not null | järjekord valve lehel |
| product_id | bigint not null FK product | |
| product_name | text not null | nimi valve ajal |
| expected_qty | integer not null | laoseis enne loendust (võib olla negatiivne) |
| counted_qty | integer | >= 0; null = lugemata |

Kui vähemalt üks toode loeti, on kandel rida iga valve lehel olnud toote kohta. Ridu ei muudeta, ka siis, kui toode saab uue
nime või võetakse müügilt. Enne B67 tehtud kannetel ridu pole.

### image_library (pildikogu)
| veerg | tüüp | märkused |
|---|---|---|
| id | bigint PK | |
| name | text not null | nt "Double Bock"; üleslaadimisel failinimest, admin saab muuta |
| search_name | text not null | nimi väiketähtedes, täpitähtedeta, kirjavahemärgid tühikuks (otsing) |
| content_type | text not null | `image/png` \| `image/jpeg` (pildil ja eelvaatel sama) |
| image_data | bytea not null | töödeldud nagu toote pilt: läbipaistvad servad maha, pikem külg ≤ 480 px |
| thumbnail_data | bytea not null | eelvaade, pikem külg ≤ 160 px |
| created_by | bigint not null FK member | admin |
| created_at | timestamptz not null | |

Pilti pärast üleslaadimist ei muudeta. Tootele valimisel **kopeeritakse** pilt `product_image`-sse, nii et kogu
muutmine või kustutamine tooteid ei mõjuta. Pilte repositooriumis pole: admin laeb need üles.

## Indeksid
- `member (lower(email))` unikaalne — parooliga sisselogimise otsing
- `trusted_device (token_hash)` unikaalne
- `password_token (token_hash)` unikaalne; `password_token (member_id)`
- `member (pin_hmac)` unikaalne — sisselogimise otsing
- `product (city_id)`
- `purchase (city_id, created_at desc)` — linna viimased ostud ja müügiaruanne; `purchase (member_id, created_at desc)`
- `payment (city_id, status, reported_at)` — admini "ootel" nimekiri; `payment (member_id, status, reported_at desc)` — liikme maksed
- `member_balance (member_id, city_id)` unikaalne (PK); `member_balance (city_id)` — linna võlglased
- `account_entry (member_id, created_at desc)` — liikme ajalugu; `(claim_id)`, `(receipt_id)`, `(event_participant_id)`
- `claim (position)`, `receipt (position)`, `purchase (position)` unikaalsed; `claim` ja `receipt (member_id, city_id, position)`; `claim (batch_id)`
- `receipt_source (lower(name))` unikaalne
- `sheet_import ((true))` unikaalne — teist importi ei saa teha
- `stock_movement (product_id, created_at desc)`
- `cash_movement (city_id, created_at desc, id desc)`; `cash_movement (purchase_id, type)` unikaalne, kui `purchase_id` pole null
- `member_favourite (member_id, position)` unikaalne
- `membership_fee (city_id, level_id, valid_from)` unikaalne; `club_fee (city_id, valid_from)` unikaalne
- `membership_charge (member_id, month)` unikaalne; `membership_charge (city_id, month)`
- `invoice (city_id, number)` unikaalne; `invoice (city_id, created_at desc)`; `invoice (member_id, created_at desc)`
- `membership_level (lower(name))` unikaalne
- `event (starts_at desc)`; `event (city_id, starts_at desc)`
- `event_level_fee (event_id, level_id, valid_from)` unikaalne (`NULLS NOT DISTINCT`)
- `event_mandatory_level (event_id, level_id)` unikaalne
- `event_participant (event_id, member_id)` unikaalne; `event_participant (member_id)`, `(claim_id)`
- `event_budget_line (event_id, category)`
- `audit_log (created_at desc, id desc)`; `audit_log (actor_id, created_at desc)`; `audit_log (category, created_at desc)`
- `valve_report (city_id, created_at desc, id desc)`; `valve_report_line (valve_report_id, product_id)` unikaalne
- `role (lower(name))` unikaalne; `role (city_id)`; `member_role (role_id)`
- `image_library (search_name)`

## Piirangud
- `balance_cents` piirangut pole: positiivne = ettemaks, negatiivne = võlg.

## Invariandid (kontrollitakse testides)
- `member_balance.balance_cents = sum(account_entry.amount_cents)` liikme ja linna kohta.
- `member_balance.balance_cents` = laekumised − nõuded − `COMPLETED` saldoostud liikme ja linna kohta (kustutatud read ei loe).
- Nõude `account_entry` ridade summa on `-amount_cents`, laekumisel `+amount_cents`; kustutatud nõudel ja laekumisel ning
  teadmata maksjaga laekumisel 0.
- `account_entry.city_id` on seotud ostu, makse, tasu või ürituse linn.
- `product.stock_qty = sum(stock_movement.quantity_delta)` toote kohta.
- Ostu iga rea toode on ostu linnast (`product.city_id = purchase.city_id`).
- Ostuga seotud `cash_movement` on ostu linnas (`cash_movement.city_id = purchase.city_id`).
- `COMPLETED` ostul on üks `SALE` laoliikumine rea kohta ja: saldoostul (`BALANCE`) üks `PURCHASE` rida summaga
  `-total_cents`, sularahaostul (`CASH`) üks `cash_movement` `SALE` rida summaga `+total_cents` ja **mitte ühtegi**
  `account_entry` rida. `REVERSED` ostul on lisaks vastavad `*_REVERSAL` read.
- Maksel on `account_entry` rida siis ja ainult siis, kui staatus on `CONFIRMED`.
- `CHARGED` liikmemaksul on üks `MEMBERSHIP_FEE` rida summaga `-amount_cents`; `WAIVED`
  tasul on lisaks üks `MEMBERSHIP_FEE_WAIVER` rida summaga `+amount_cents`. Kui laekur on tasu nõuet muutnud, on summa nõude
  jääv summa; kustutatud või teisele liikmele viidud nõude korral rida pole (B58). Sama kehtib ürituse tasu tagastusele.
- `ACTIVE` ja võetud tasuga `event_participant`-i nõue (`claim_id`) on `fee_cents`, kui laekur pole nõuet muutnud, kustutanud
  ega viinud teisele liikmele või linna; võtmata osalejal nõuet pole ja `REMOVED` osaleja nõue on kustutatud. `CANCELLED` üritusel pole `ACTIVE`
  osalejaid; `CLOSED` üritusel on kõigil `ACTIVE` osalejatel `charged_at`.

## Mida üks ost kirjutab (üks transaktsioon)
Liige ostab 2 × Saku (2,50 €) + 1 × A. Le Coq (3,00 €):
1. `purchase` (summa 800, `COMPLETED`) ja kaks `purchase_line` rida.
2. `account_entry` `PURCHASE` −800; `member_balance.balance_cents -= 800` ostu linnas.
3. `stock_movement` `SALE` −2 ja −1; `product.stock_qty` uuendatakse.
