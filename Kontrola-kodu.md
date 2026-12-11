# Veterinárny IS – čo zostáva do odovzdania

## Povinné podľa zadania

**V zdrojovom kóde som nenašiel chýbajúcu povinnú funkciu.** Funkčnosť celej aplikácie na školskom Oracle ešte nie je overená.

### Čo chýba v dodanej dokumentácii

- [ ] Doplniť opis metód. Pri konštruktore, funkciách `vypocitaj_rizikovy_index`, `to_json_string`, triediacej metóde `sort_key`, procedúre `p_vypis_zviera` a funkcii `vysetrenia_po_mesiacoch` uviesť účel, vstupy a výsledok.
- [ ] K elektronickej dokumentácii priložiť špecifikáciu aspoň 12 výstupov. Hotovú [tabuľku výstupov z README](veterina/README.md#výstupy) možno priložiť samostatne alebo vložiť do DOCX. (doplni Peta, ale az ked sa k tej dokumentacii dostanem:D )

### Čo ešte overiť pri povinných častiach

Tieto body zatiaľ nemožno označiť za chýbajúcu implementáciu.

- [ ] Na Oracle overiť výstupy s objektmi, triedením, záznamom RECORD, kolekciou, časovým oknom a JSON. Skontrolovať aj otvorenie BLOB príloh z reportu a načítanie liekov cez DB link.
- [ ] Overiť, že pri zdokumentovanej analýze indexov mala testovaná tabuľka aspoň 100 000 riadkov. Ak počet nemožno potvrdiť, zopakovať meranie na overenom objeme dát.


## Voliteľné vylepšenia kódu

- [ ] Automaticky prepočítavať sumu faktúry pri zmene položiek a stav úhrady pri zmene platieb.
- [ ] Pri registrácii zvieraťa automaticky založiť zdravotnú kartu.
- [ ] Kontrolovať poradie dátumov narodenia zvieraťa, založenia karty a vyšetrenia naprieč tabuľkami.
- [ ] Presunúť implementáciu metód `T_ZDRAVOTNY_STAV` zo skriptu 2 do skriptu 1, aby fungovali aj bez vzorových dát.
- [ ] Doplniť automatizované integračné testy aplikácie.
