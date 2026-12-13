# Veterinarna ambulancia - Java verzia

Aplikacia je prerobena z Flasku do **Java Spring Boot + Thymeleaf**. Angular nie je potrebny: frontend je jednoduche HTML/Thymeleaf GUI a backend je rozdeleny do samostatnych controllerov, repository a modelov, aby nebol cely projekt v jednom neprehladnom subore.

## CRUD

CRUD je implementovany nad vsetkymi tabulkami:

- OSOBA
- MAJITEL
- VETERINAR
- ZVIERA
- ZDRAVOTNA_KARTA
- VYSETRENIE
- FAKTURA
- POLOZKA_FAKTURY
- PLATBA
- PREDPIS

## Výstupy

V aplikácii otvorte **Výstupy** (`/report`). Pri reportoch s filtrom roka sa použije rok 2025, ak rok nezvolíte ručne. Mesačné výstupy zobrazujú aj mesiace bez záznamov.

| # | Výstup | Čo zobrazuje | Použité techniky |
| --- | --- | --- | --- |
| 1 | Zdravotný stav a rizikový index | Namerané hodnoty, riziko pri vyšetrení a priemerné riziko zo všetkých vyšetrení zvieraťa. | `T_ZDRAVOTNY_STAV`, triedenie cez `MAP`, PL/SQL `RECORD`, kolekcia `T_ZDRAVOTNY_STAV_NT` |
| 2 | Zvieratá a majitelia v JSON | Identifikáciu, druh, dátum narodenia a majiteľa každého zvieraťa. | Oracle `JSON_OBJECT`, `JSON_ARRAYAGG` |
| 3 | Vyšetrenia po mesiacoch | Za zvolený rok zobrazí všetkých 12 mesiacov vrátane mesiacov bez vyšetrení. | `COUNT`, `ADD_MONTHS`, `CONNECT BY`, `LEFT JOIN` |
| 4 | Vyťaženosť veterinárov | Poradie podľa počtu vyšetrení za rok. Pri rovnakom počte majú veterinári rovnaké poradie. | `RANK`, `COUNT`, `COUNT(DISTINCT …)`, rozsah dátumov |
| 5 | Posledné vyšetrenie zvieraťa v roku | Posledné vyšetrenie každého zvieraťa za vybraný rok. | `ROW_NUMBER`, `PARTITION BY`, metóda objektu `T_ZDRAVOTNY_STAV` |
| 6 | Najčastejšie diagnózy podľa druhu | Tri najčastejšie diagnózy za rok pre každý druh zvieraťa. | `COUNT`, `ROW_NUMBER`, `PARTITION BY`, filter roka |
| 7 | TOP 10 majiteľov podľa faktúr bez platby | Súčet faktúr splatných vo vybranom roku, ku ktorým nie je zaznamenaná žiadna platba. | `SUM`, `MIN`, `COUNT`, `ROW_NUMBER`, splatnosť a kontrola platieb |
| 8 | Mesačné tržby a kĺzavý súčet | Počet platieb a tržby za každý mesiac vrátane kĺzavého súčtu za tri mesiace. | `SUM`, časové okno `ROWS BETWEEN 2 PRECEDING AND CURRENT ROW` |
| 9 | Zvieratá podľa mesta a druhu | Počet zvierat a vlastníkov podľa druhu zvieraťa a mesta z objektu adresy. | Objekt `T_ADRESA`, `COUNT`, `COUNT(DISTINCT …)` |
| 10 | Vek zvierat podľa druhu | Počet zvierat a minimálny, priemerný a maximálny vek v rokoch. | `MONTHS_BETWEEN`, `MIN`, `AVG`, `MAX` |
| 11 | Predpisy podľa druhu zvieraťa | Počet predpisov so začiatkom liečby v zvolenom roku a ich priemerné trvanie. Priemer zahŕňa uzavreté intervaly vrátane prvého a posledného dňa. | `COUNT`, `AVG`, práca s intervalom dátumov |
| 12 | Prílohy uložené v databáze | Fotografie a skeny s veľkosťou v bajtoch. Obsah môžete otvoriť z prehľadu. | `DBMS_LOB.GETLENGTH`, načítanie obsahu BLOB podľa ID |
| 13 | Opakované návštevy do 30 dní | Počet a podiel návratov podľa druhu vrátane prechodu medzi rokmi. Jedna návšteva na zviera a deň. | `LAG`, `PARTITION BY`, `AVG` |
| 14 | Tržby podľa spôsobu platby | Počet platieb, suma a percento ročných tržieb. | `SUM`, `OVER ()`, `NULLIF` |
| 15 | Vyťaženosť ambulancie podľa hodín | Poradie hodín s vyšetreniami, počty vyšetrení, zvierat a aktívnych dní. | `DENSE_RANK`, `COUNT(DISTINCT …)` |

Výstupy 13 až 15 sú rezervné. [Kontrola kódu podľa zadania](../Kontrola-kodu.md)

Fotografiu nahrajte cez formulár zvieraťa a sken cez formulár faktúry.
V zozname zvierat sa zobrazí náhľad fotografie, v zozname faktúr odkaz na sken.
Prehľad príloh zobrazuje veľkosť súboru a odkaz na obsah uložený v Oracle.
Na overenie nahrajte napríklad jednu fotografiu PNG a jeden sken PDF.
Prázdne BLOB hodnoty zo skriptu checkpointu sa v prehľade nezobrazujú.

## Struktura

```text
src/main/java/sk/uniza/veterina/
  controller/     # HTTP requesty a GUI
  model/          # datove modely
  repository/     # SQL a komunikacia s Oracle
  VeterinaApplication.java

src/main/resources/
  templates/      # HTML/Thymeleaf GUI
  static/css/     # CSS
  application.properties
```

## 1. Databaza

Pre report zdravotného stavu v existujúcej schéme spusti definíciu typu `T_ZDRAVOTNY_STAV_NT` z [1CreateDbSchema.sql](../DbScripts/1CreateDbSchema.sql), ak typ ešte chýba, a definíciu funkcie `F_PRIEMERNY_RIZIKOVY_INDEX` z [2Checkpoint.sql](../DbScripts/2Checkpoint.sql). Potrebné sú iba tieto definície.

Pre existujúcu staršiu schému bez mazania dát spusti iba [5Validacie.sql](../DbScripts/5Validacie.sql). Oracle skontroluje aj uložené riadky. Ak pri niektorom pravidle nájde chybu, oprav údaje a skript zopakuj. Predchádzajúce úspešné zmeny zostanú uložené.

**Reset bez potvrdenia zmaže lokálne tabuľky projektu vrátane údajov a príloh.** V pripojení vlastníka testovacej schémy spusti [0ResetDb.sql](../DbScripts/0ResetDb.sql) cez F5. Pri obnove v skripte 1 preskoč existujúci CREATE DATABASE LINK a potom spusti skript 2. Vzdialená tabuľka LIEK zostáva zachovaná.

V Obelixe najprv spusti `DbScripts/0CreateLiekOnObelix.sql` pod svojim uctom. Tabulka `LIEK` sa vytvori v tvojej schéme.
Link `liek_obelix_link` pouziva prihlasenie aplikacie, takze pouzivatel a heslo musia byt rovnake ako v `.env` (`DB_USER`, `DB_PASSWORD`).

V Oracle (lokalna schema) potom spusti:

```sql
@1CreateDbSchema.sql
@2Checkpoint.sql
```


### Analýza výkonnosti indexov

Dopyt a indexy su v [3Index.sql](../DbScripts/3Index.sql). V testovacej
scheme priprav aspon 100 000 faktur so suvisiacimi zaznamami. Dopyt spusti
pred vytvorenim indexov a potom znova s indexmi; prikazy `DROP INDEX` spusti
po dokonceni merania. Pri spusteni celeho skriptu naraz sa indexy vytvoria
a hned odstrania.

### Generovanie testovacich dat

Generovanie spustaj iba v testovacej databaze. Po vytvoreni schemy
spusti z korena repozitara v PowerShelli (potrebujes Python 3.10+):

```powershell
.\generator\setup.ps1
.\generator\.venv\Scripts\python.exe generator\generate_data.py -n 100000 --seed 42
```

Skript `setup.ps1` vytvori `generator\.venv` a nainstaluje zavislosti;
existujuce prostredie pouzije bez prepisania.

Parameter `-n` urcuje pocet novych faktur, predvolene 100000. Vysetrenia sa
rovnomerne rozdelia medzi roky 2025 a 2026. Pre jeden rok pouzi `--year 2025`
alebo `--year 2026`. Generator doplna diagnozy podla druhu zvierata a rozne
mesta majitelov. Kazda davka pridava vzorove predpisy. Fotku dostane kazde 900. zviera
v celom behu generatora. PDF sken dostane kazda 5 000. faktura.
Prilohy cita z `generator/resources` a uklada priamo do Oracle ako BLOB. Ku kazdemu
zvieratu sa vytvori 1 az 10 vysetreni a ku kazdemu vysetreniu jedna faktura,
preto vysledny pocet zvierat zavisi od nahodneho poctu vysetreni.
Majitelia a ich osoby sa generuju automaticky; na kazdeho majitela pripada
1 az 3 zvierata. Volitelny `--seed` umoznuje zopakovat rovnake nahodne
hodnoty pri rovnakom zozname veterinarov; databazove ID sa mozu lisit.
Kazde spustenie pridava dalsie zaznamy, aj pri pouziti rovnakeho seedu.

Pripojenie sa nacita zo suboru `veterina\.env` (pozri cast 2). Iny subor
mozno zadat cez `--env-file`.

#### Ako generator funguje

[Generator](../generator/generate_data.py) postupuje takto:

1. Z databazy nacita existujucich veterinarov a doplni ich do poctu 20.
2. Vytvori osoby a majitelov tak, aby kazdy majitel mal 1 az 3 nove zvierata.
3. Ku kazdemu zvieratu vytvori zdravotnu kartu a 1 az 10 vysetreni.
   Ku kazdemu vysetreniu vytvori jednu fakturu. Vysetrenia su z rokov
   2025 a 2026; faktury su splatne o 7 az 30 kalendarnych dni neskor, aj v nasledujucom roku.
   K prvej fakture a potom kazdej stej prida dve polozky, ktorych ceny spolu
   tvoria celkovu sumu faktury.
   Ziskane databazove ID pouzije na prepojenie zaznamov.
4. Priblizne pri 60 % faktur vytvori platbu v plnej sume. Ostatne faktury
   zostanu bez platby. Udaje su umele a cast z nich moze vyhovovat filtru
   reportu v `3Index.sql`.
5. Zaznamy vklada po davkach najviac 1000, ale potvrdi ich az po dokonceni
   celeho generovania. Pri chybe pred potvrdenim sa nepotvrdene zmeny vratia.
6. Po uspesnom potvrdeni vypise pocet novych riadkov, vzorovych predpisov,
   fotografii a PDF skenov.

#### Testy generatora

Z korena repozitara:

```powershell
.\generator\.venv\Scripts\python.exe -m unittest discover -s generator -p test_generate_data.py -v
```

Testy pouzivaju simulovane databazove pripojenie a nezapisuju do Oracle.

## 2. Nastavenie pripojenia

V koreni projektu skopiruj:

```powershell
Copy-Item .env.example .env
```

A uprav `.env`:

```env
DB_USER=username
DB_PASSWORD=TVOJE_HESLO
DB_HOST=oradb.fri.uniza.sk
DB_PORT=1521
DB_SERVICE=orclpdb.fri.uniza.sk
```

`.env` je v `.gitignore`, aby sa heslo neposielalo do Git repozitara.

## 3. Spustenie

Potrebujes Java 17+ a Maven.

Z korena projektu:

```powershell
mvn spring-boot:run
```

Potom otvor:

```text
http://localhost:8080
```

## Spustenie cez Docker

Potrebujes Docker s podporou Docker Compose. Najprv vytvor `.env` podla postupu
vyssie a nakonfiguruj pristup k Oracle databaze, ktora musi byt dostupna zo siete
Docker kontajnera. Databazu ani jej inicializacne skripty kontajner nespusta.

V adresari `veterina` spusti:

docker compose up --build

Aplikacia bude dostupna na `http://localhost:8080`. Na zastavenie pouzi
`Ctrl+C`; na odstranenie kontajnera spusti `docker compose down`.
