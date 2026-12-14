# FEI Cargo – uživatelská příručka

FEI Cargo je webová aplikace pro objednávání přepravy zboží nákladní železniční dopravou po síti
České republiky. Zákazník zadá, co, odkud, kam a kdy chce přepravit. Systém k tomu sám určí typ
a počet vagónů, najde trasu po železnici a spočítá cenu. Menší objednávky se stejnou trasou pak
spojuje do společných vlaků, takže se zákazníci dělí o cenu lokomotivy a výsledná cena bývá
nižší než cena spočítaná při objednání.

Příručka má dvě části:

- [Zákazník](#zákazník): vytvoření, sledování, úprava a zrušení objednávky
- [Administrátor](#administrátor): přehled všech objednávek, sestavování vlaků, správa uživatelů

---

## Obsah

1. [Přístup do aplikace](#1-přístup-do-aplikace)
2. [Ovládání aplikace](#2-ovládání-aplikace)
3. [Zákazník](#zákazník)
   - [3.1 Nová objednávka](#31-nová-objednávka)
   - [3.2 Souhrn a kalkulace ceny](#32-souhrn-a-kalkulace-ceny)
   - [3.3 Přehled objednávek](#33-přehled-objednávek)
   - [3.4 Detail objednávky](#34-detail-objednávky)
   - [3.5 Úprava objednávky](#35-úprava-objednávky)
   - [3.6 Zrušení objednávky](#36-zrušení-objednávky)
   - [3.7 Stavy objednávky](#37-stavy-objednávky)
   - [3.8 Jak vzniká konečná cena](#38-jak-vzniká-konečná-cena)
   - [3.9 E-mailová upozornění](#39-e-mailová-upozornění)
4. [Administrátor](#administrátor)
   - [4.1 Přehled objednávek](#41-přehled-objednávek)
   - [4.2 Přehled vlaků](#42-přehled-vlaků)
   - [4.3 Detail vlaku](#43-detail-vlaku)
   - [4.4 Přehled uživatelů a blokace](#44-přehled-uživatelů-a-blokace)
5. [Časté otázky a chybové hlášky](#5-časté-otázky-a-chybové-hlášky)

---

## 1. Přístup do aplikace

### Přihlášení

Aplikace běží v prohlížeči (při lokálním spuštění na `http://localhost:4200`). Úvodní stránka je
veřejná. Ostatní stránky vyžadují přihlášení.

1. Klikněte vpravo nahoře na **Přihlásit se**.
2. Otevře se přihlašovací stránka (Keycloak). Zadejte uživatelské jméno **nebo** e-mail a heslo.
3. Po přihlášení se vrátíte do aplikace, a pokud jste předtím otevřeli chráněnou stránku, rovnou
   na ni.

### Registrace

Na přihlašovací stránce je odkaz na registraci. Každý nově registrovaný uživatel má roli
**zákazník**. Roli administrátora nastavuje správce systému.

### Správa účtu a odhlášení

- Kliknutím na své jméno v navigační liště otevřete správu účtu, kde můžete změnit jméno,
  e-mail nebo heslo. Změny se do aplikace propíší při dalším načtení dat.
- Tlačítko **Odhlásit se** vás odhlásí.

### Testovací účty (lokální vývojové prostředí)

Heslo všech účtů je `password`.

| Jméno            | E-mail                         | Role          |
|------------------|--------------------------------|---------------|
| Albus Dumbledore | `albus.dumbledore@example.com` | administrátor |
| Harry Potter     | `harry.potter@example.com`     | zákazník      |
| Ron Weasley      | `ron.weasley@example.com`      | zákazník      |

---

## 2. Ovládání aplikace

Položky v navigační liště závisí na roli přihlášeného uživatele:

| Položka                | Zákazník | Administrátor | Popis                                       |
|------------------------|:--------:|:-------------:|---------------------------------------------|
| **Přehled objednávek** |    ✔     |       ✔       | zákazník vidí své objednávky, admin všechny |
| **Nová objednávka**    |    ✔     |               | formulář pro zadání přepravy                |
| **Přehled vlaků**      |          |       ✔       | sestavené vlakové soupravy                  |
| **Přehled uživatelů**  |          |       ✔       | uživatelé, jejich statistiky a blokace      |

Další ovládací prvky v liště:

- **Přepnout na tmavý / světlý režim**: barevné schéma aplikace.
- **EN / CS**: přepnutí jazyka mezi češtinou a angličtinou.
- Na úzkých obrazovkách (mobil) se menu schová pod ikonu ☰.

Tabulky jsou stránkované. Počet záznamů na stránku nastavíte pod tabulkou. Kliknutím na řádek
otevřete detail záznamu.

---

## Zákazník

### 3.1 Nová objednávka

V menu zvolte **Nová objednávka**. Formulář má tři části.

#### Náklad

| Pole          | Pravidla                                                                  |
|---------------|---------------------------------------------------------------------------|
| **Název**     | povinný, nejvýše 100 znaků (vlastní pojmenování, např. „Dřevo pro pilu“) |
| **Typ zboží** | Dřevo, Uhlí, Železná ruda, Sypké materiály, Kapalné chemikálie            |
| **Objem**     | 1–3 000 m³, po 0,5 m³                                                     |
| **Hmotnost**  | 1–1 500 t, po 0,5 t                                                       |

Typ zboží určuje, jaký vagón se použije (viz [3.2](#32-souhrn-a-kalkulace-ceny)).

#### Trasa přepravy

- **Výchozí stanice** a **Cílová stanice**: začněte psát název a vyberte stanici z nabídky.
  Hledání nerozlišuje diakritiku, takže „plzen“ najde „Plzeň hl.n.“.
- Výchozí a cílová stanice nesmí být stejné.

#### Termíny přepravy

| Pole                   | Pravidla                                                         |
|------------------------|------------------------------------------------------------------|
| **Preferovaný odjezd** | datum a čas, **nejdříve za 7 dní** (počítáno od dnešní půlnoci) |
| **Preferovaný příjezd**| datum a čas, **alespoň 3 dny po** preferovaném odjezdu          |

Termíny vymezují **časové okno**, ve kterém má přeprava proběhnout. Vlak neodjede dřív než
v preferovaný odjezd a dorazí nejpozději v preferovaný příjezd. Čím širší okno zadáte, tím
větší je šance, že se objednávka spojí s dalšími do společného vlaku a cena klesne.

Chybně vyplněná pole formulář zvýrazní červeně a vypíše důvod. Po vyplnění klikněte na
**Spočítat cenu**.

### 3.2 Souhrn a kalkulace ceny

Po výpočtu se zobrazí **Souhrn objednávky**. Ještě nic není objednáno. Souhrn obsahuje:

**Náklad**

- typ zboží, objem a hmotnost,
- **Typ vagónů** a **Počet vagónů**, které systém určil automaticky:

  | Typ zboží          | Vagón  | Nosnost | Objem  |
  |--------------------|--------|--------:|-------:|
  | Dřevo              | Roos   | 65,5 t  | 115 m³ |
  | Uhlí               | Eaos   | 58 t    | 72 m³  |
  | Železná ruda       | Falns  | 65,5 t  | 75 m³  |
  | Sypké materiály    | Tadns  | 65,5 t  | 76 m³  |
  | Kapalné chemikálie | Zacns  | 66,5 t  | 95 m³  |

  Počet vagónů musí stačit na hmotnost i na objem nákladu.
- **Zbývající kapacita v posledním vagónu**: kolik tun a m³ by se do vašich vagónů ještě
  vešlo. Pokud je hodně volného místa, zvažte, zda nepřidat náklad, protože platíte za celé
  vagóny.

**Trasa přepravy**

- preferovaný odjezd a příjezd,
- **Vzdálenost** po železnici v km,
- **Mapa trasy** s vyznačenou cestou po kolejích.

**Kalkulace ceny**

| Položka                          | Význam                                                       |
|----------------------------------|--------------------------------------------------------------|
| Fixní pronájem vagónů            | jednorázový poplatek za každý vagón                          |
| Variabilní pronájem vagónů       | cena za km × počet vagónů                                    |
| Celkem za vagóny                 | součet dvou předchozích řádků                                |
| Energie a trakce                 | podle vzdálenosti a celkové hmotnosti (náklad + vagóny)      |
| Fixní cena lokomotivy (max.)     | cena **nejdražší** lokomotivy, jako by váš náklad jel sám    |
| **Celková maximální cena**       | nejvyšší částka, kterou za přepravu zaplatíte                |

Pak můžete:

- **Zpět k úpravám**: vrátit se do formuláře, údaje zůstanou vyplněné,
- **Objednat**: odeslat objednávku. Dostane označení `ORD-XXXXXXXX`, přejde do stavu
  **Čeká ve frontě** a přijde vám potvrzovací e-mail.

> Pokud mezi stanicemi nevede po železnici žádná trasa, výpočet skončí hláškou *„Zadané údaje
> nelze zpracovat. Zkontrolujte stanice – mezi nimi nemusí vést trasa.“* Zvolte jinou stanici.

### 3.3 Přehled objednávek

**Přehled objednávek** ukazuje všechny vaše objednávky v tabulce:

| Sloupec            | Obsah                                                              |
|--------------------|--------------------------------------------------------------------|
| Označení           | kód objednávky (`ORD-…`)                                           |
| Název              | váš název objednávky                                               |
| Stav               | barevně odlišený stav (viz [3.7](#37-stavy-objednávky))            |
| Typ zboží          |                                                                    |
| Trasa              | výchozí → cílová stanice                                           |
| Odjezd / Příjezd   | termíny vlaku; dokud vlak není přidělen, preferované termíny s poznámkou „preferovaný“ |

Kliknutím na řádek otevřete detail.

### 3.4 Detail objednávky

Detail má tyto části:

- **Informace o objednávce**: název, typ zboží, objem, hmotnost a cena. Dokud objednávka čeká
  ve frontě, zobrazuje se **Maximální možná cena**, po zařazení do vlaku **Konečná cena**.
- **Trasa a logistika**:
  - ve stavu *Čeká ve frontě*: preferovaný odjezd a příjezd,
  - po potvrzení: **Odjezd vlaku**, **Příjezd vlaku**, **Začátek nakládání** (6 h před
    odjezdem) a **Konec vykládání** (6 h po příjezdu),
  - přiřazené vagóny (počet × typ) a vzdálenost.
- **Historie objednávky**: časová osa všech změn stavu.
- **Mapa trasy**.

V horní liště jsou tlačítka **Zpět**, a dokud objednávka čeká ve frontě, také **Upravit**
a **Zrušit objednávku**.

### 3.5 Úprava objednávky

Upravit lze jen objednávku ve stavu **Čeká ve frontě**.

1. V detailu klikněte na **Upravit**.
2. Formulář je předvyplněný. Změňte, co potřebujete: náklad, stanice i termíny.
3. **Spočítat cenu** přepočítá vagóny, trasu i cenu a zobrazí nový souhrn.
4. **Uložit změny** změnu potvrdí. Přijde vám e-mail s aktuálním přehledem.

Zvláštní pravidlo pro termín odjezdu: pokud do původního preferovaného odjezdu zbývá méně než
7 dní, můžete ho ponechat nebo posunout na pozdější dobu, ale ne dříve. Formulář na to
upozorní.

> Systém sestavuje vlaky průběžně. Pokud se objednávka mezitím dostala do vlaku, uložení
> skončí hláškou *„Objednávku již nelze upravit – mezitím byla potvrzena.“*

### 3.6 Zrušení objednávky

Zrušit lze jen objednávku ve stavu **Čeká ve frontě**.

1. V detailu klikněte na **Zrušit objednávku**.
2. Potvrďte dotaz *„Opravdu chcete zrušit tuto objednávku? Tuto akci nelze vrátit zpět.“*

Objednávka se nesmaže. Přejde do stavu **Zrušená** a zůstane v přehledu i s historií. Přijde
vám o tom e-mail.

### 3.7 Stavy objednávky

```mermaid
stateDiagram-v2
    [*] --> IN_QUEUE : Objednat
    IN_QUEUE --> IN_QUEUE : Upravit
    IN_QUEUE --> CANCELLED : Zrušit
    IN_QUEUE --> CONFIRMED : zařazení do vlaku
    IN_QUEUE --> EXPIRED : nelze splnit
    CONFIRMED --> IN_TRANSIT : odjezd vlaku
    IN_TRANSIT --> DELIVERED : příjezd vlaku
    CANCELLED --> [*]
    EXPIRED --> [*]
    DELIVERED --> [*]
```

| Stav                  | Kód          | Význam                                                                         | Úprava / zrušení |
|-----------------------|--------------|--------------------------------------------------------------------------------|:----------------:|
| **Čeká ve frontě**    | `IN_QUEUE`   | objednávka čeká na zařazení do vlaku, cena je zatím maximální                  |        ✔         |
| **Potvrzená**         | `CONFIRMED`  | objednávka je ve vlaku, termíny i konečná cena jsou známé                      |                  |
| **V přepravě**        | `IN_TRANSIT` | vlak odjel                                                                     |                  |
| **Dokončená**         | `DELIVERED`  | vlak dorazil do cílové stanice                                                 |                  |
| **Nelze zrealizovat** | `EXPIRED`    | přepravu nelze uskutečnit (viz níže)                                           |                  |
| **Zrušená**           | `CANCELLED`  | objednávku zrušil zákazník nebo administrátor                                  |                  |

Objednávka skončí ve stavu **Nelze zrealizovat**, když:

- do preferovaného příjezdu už přepravu nelze stihnout, protože se ji nepodařilo včas zařadit
  do vlaku, nebo
- náklad i s vagóny je těžší, než utáhne nejsilnější lokomotiva.

Za objednávky ve stavu *Nelze zrealizovat* a *Zrušená* se neplatí.

### 3.8 Jak vzniká konečná cena

Při objednání se počítá s tím, že váš náklad pojede sám a potáhne ho nejdražší lokomotiva.
Proto se zobrazuje **maximální** cena.

Systém pak hledá další objednávky se **stejnou trasou** a **překrývajícím se časovým oknem**
a spojuje je do jednoho vlaku. Pro vlak vybere **nejlevnější lokomotivu**, která utáhne celou
soupravu, a její cenu **rozdělí rovným dílem** mezi všechny objednávky ve vlaku. Ostatní
položky (vagóny, energie) se nemění.

**Konečná cena proto nikdy nepřesáhne maximální cenu.** Obvykle je nižší, a to tím víc, čím víc
objednávek jede ve stejném vlaku.

*Příklad:* maximální cena 98 094 Kč obsahuje 48 000 Kč za nejdražší lokomotivu. Pokud pojede
objednávka ve vlaku se dvěma dalšími a postačí lokomotiva za 38 000 Kč, připadne na ni
12 666,67 Kč. Konečná cena je 98 094 − 48 000 + 12 666,67 = **62 760,67 Kč**.

Kdy se vlak sestaví:

- jakmile je souprava dostatečně vytížená, nebo
- nejpozději 3 dny před preferovaným odjezdem. Pak objednávka odjede i v málo obsazeném vlaku,
  případně sama.

### 3.9 E-mailová upozornění

Na e-mail z vašeho účtu přijde zpráva při každé důležité události:

| Událost                                   | Obsah e-mailu                                           |
|-------------------------------------------|---------------------------------------------------------|
| vytvoření objednávky                      | přehled objednávky, vzdálenost, maximální cena          |
| úprava objednávky                         | aktuální přehled objednávky                             |
| zrušení objednávky                        | potvrzení zrušení                                       |
| zařazení do vlaku (Potvrzená)             | vlak, termíny nakládky a vykládky, konečná cena         |
| odjezd vlaku (V přepravě)                 | informace o odjezdu                                     |
| příjezd vlaku (Dokončená)                 | termín dokončení vykládky                               |
| objednávku nelze splnit (Nelze zrealizovat)| důvod                                                  |

> V lokálním vývojovém prostředí se e-maily skutečně neodesílají. Zachytává je Mailpit
> a najdete je na `http://localhost:8025`.

---

## Administrátor

Administrátor má přístup ke všem objednávkám, vlakům a uživatelům. Objednávky sám nevytváří,
protože ty zakládají jen zákazníci.

### 4.1 Přehled objednávek

Funguje stejně jako u zákazníka (viz [3.3](#33-přehled-objednávek)–[3.6](#36-zrušení-objednávky)),
s těmito rozdíly:

- tabulka obsahuje objednávky **všech** zákazníků a má navíc sloupec **Uživatel**,
- detail objednávky ukazuje **Zadavatele** a **Přiřazený vlak** (nebo „Nepřiřazeno“),
- administrátor může upravit nebo zrušit objednávku kteréhokoli zákazníka, ale také jen ve
  stavu *Čeká ve frontě*.

### 4.2 Přehled vlaků

**Přehled vlaků** obsahuje sestavené vlakové soupravy:

| Sloupec           | Obsah                                                        |
|-------------------|--------------------------------------------------------------|
| Označení vlaku    | `TRAIN-<rok>-XXXXXX`                                         |
| Stav              | **Plánovaný** (před odjezdem) / **Odjetý** (po odjezdu)      |
| Trasa             | výchozí → cílová stanice                                     |
| Odjezd, Příjezd   | plánovaný čas odjezdu a příjezdu                             |
| Expirace soupravy | konec vykládky (6 h po příjezdu), pak se souprava uvolní     |

#### Tlačítko „Aktualizovat spojení vlaků“

Systém sestavuje vlaky automaticky **jednou za 24 hodin** (poprvé minutu po startu serveru).
Tlačítkem **Aktualizovat spojení vlaků** spustíte sestavení hned. Po doběhnutí se zobrazí
výsledek, například:

> *Sestaveno vlaků: 2, přiřazeno objednávek: 5. Nové soupravy: TRAIN-2026-3F9A1C, TRAIN-2026-77B0E2*

nebo *„Žádné nové vlaky nebylo možné sestavit.“*. To nastane, když ve frontě nejsou objednávky,
které by už měly odjet nebo dostatečně naplnily vlak.

Při sestavování systém současně převede na **Nelze zrealizovat** objednávky, které už splnit
nejde. Zákazníci dostanou e-mail.

Stavy objednávek se podle jízdních časů vlaků (odjezd → *V přepravě*, příjezd → *Dokončená*)
aktualizují automaticky **každých 30 minut**.

### 4.3 Detail vlaku

Kliknutím na vlak otevřete detail:

- **Trasa a parametry vlaku**: odjezd, příjezd, vzdálenost, celkový počet vagónů, typ
  lokomotivy, typy vagónů, expirace soupravy a **Celková cena** (součet konečných cen všech
  objednávek ve vlaku),
- **Mapa trasy**,
- **Přiřazené objednávky**: tabulka objednávek ve vlaku. Kliknutím přejdete na jejich detail.

### 4.4 Přehled uživatelů a blokace

**Přehled uživatelů** obsahuje všechny uživatele, kteří se do aplikace někdy přihlásili:

| Sloupec            | Obsah                                                                  |
|--------------------|------------------------------------------------------------------------|
| Uživatelské jméno  |                                                                        |
| E-mail             |                                                                        |
| Počet objednávek   | všechny objednávky uživatele                                           |
| Celková útrata     | součet cen objednávek kromě zrušených a nezrealizovaných               |
| Poslední aktivita  | kdy uživatel naposledy vytvořil objednávku                             |
| Stav               | **Aktivní** / **Blokován**                                             |
| Akce               | **Blokovat** / **Odblokovat**                                          |

Zablokovaný uživatel se nemůže přihlásit. Pokud je zrovna přihlášený, server odmítne už jeho
další požadavek a aplikace ukáže hlášku *„Váš účet byl zablokován. Pro odblokování
kontaktujte administrátora.“* Jeho objednávky zůstávají v systému beze změny.

Vlastní účet zablokovat nelze. Pokud blokaci nejde propsat do přihlašovací služby (Keycloak je
nedostupný), změna se neuloží a zobrazí se *„Stav uživatele se nepodařilo změnit.“*

---

## 5. Časté otázky a chybové hlášky

**Proč nemohu zvolit odjezd dříve než za týden?**
Systém potřebuje čas na spojení objednávek do vlaků a na přípravu soupravy. Odjezd musí být
nejméně 7 dní dopředu.

**Proč je konečná cena jiná než při objednání?**
Při objednání vidíte maximální cenu s nejdražší lokomotivou. Po zařazení do vlaku se cena
lokomotivy dělí mezi všechny objednávky ve vlaku (viz [3.8](#38-jak-vzniká-konečná-cena)).
Konečná cena tak bývá nižší, nikdy vyšší.

**Vlak odjíždí později, než jsem zadal(a).**
Preferovaný odjezd je nejdřívější možný okamžik. Vlak odjede v rámci vašeho okna tak, aby
stihl preferovaný příjezd všech objednávek, které veze.

**Proč se moje objednávka nespojila s jinou?**
Spojují se jen objednávky se stejnou výchozí a cílovou stanicí, jejichž časová okna se
překrývají a které společně utáhne jedna lokomotiva.

| Hláška                                                                   | Co dělat                                                           |
|--------------------------------------------------------------------------|--------------------------------------------------------------------|
| *Zadané údaje nelze zpracovat. Zkontrolujte stanice…*                   | mezi stanicemi nevede trasa nebo jsou údaje neplatné, změňte stanici |
| *Objednávku již nelze upravit – mezitím byla potvrzena.*                | objednávka je už ve vlaku, vraťte se na detail                     |
| *Objednávku už nelze zrušit – mezitím byla potvrzena.*                  | dtto                                                               |
| *Objednávky mohou vytvářet jen zákazníci.*                              | přihlaste se zákaznickým účtem                                     |
| *K této objednávce nemáte přístup.*                                     | objednávka patří jinému zákazníkovi                                |
| *Vaše přihlášení vypršelo. Přihlaste se prosím znovu.*                  | klikněte na **Přihlásit se**                                       |
| *Váš účet byl zablokován…*                                              | kontaktujte administrátora                                         |
| *Server je momentálně nedostupný…* / *Nepodařilo se spojit se serverem…* | zkontrolujte připojení a zkuste akci později                       |
