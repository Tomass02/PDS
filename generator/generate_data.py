"""Generate linked test records for the Oracle index experiment."""

import argparse
import random
import sys
from dataclasses import dataclass
from datetime import datetime, timedelta
from decimal import Decimal
from functools import lru_cache
from pathlib import Path

import oracledb
from dotenv import dotenv_values


DEFAULT_ENV_FILE = Path(__file__).resolve().parent.parent / "veterina" / ".env"
BATCH_SIZE = 1000
PHOTO_INTERVAL = 900
SCAN_INTERVAL = 5_000
INVOICE_ITEM_INTERVAL = 100
VETERINARIAN_COUNT = 20
RESOURCES = Path(__file__).resolve().parent / "resources"
PHOTO_PREFIXES = {"Pes": "pes", "Mačka": "macka", "Králik": "zajac"}
DEFAULT_YEARS = (2025, 2026)
DIAGNOSES = {
    "Pes": ("Zápal ucha", "Kožná alergia", "Tráviace ťažkosti"),
    "Mačka": ("Zápal ďasien", "Infekcia dýchacích ciest", "Tráviace ťažkosti"),
    "Králik": ("Prerastené zuby", "Tráviace ťažkosti", "Zápal oka"),
}
CITIES = (("Žilina", "01001"), ("Martin", "03601"), ("Trenčín", "91101"),
          ("Bratislava", "81101"), ("Košice", "04001"))


@dataclass(frozen=True)
class GeneratedExamination:
    examination_date: datetime
    veterinarian_id: int
    temperature: Decimal
    heart_rate: int
    weight: Decimal
    severity: str
    diagnosis: str
    amount: Decimal
    due_date: datetime
    paid: bool


@dataclass(frozen=True)
class GeneratedAnimal:
    owner_id: int
    animal_name: str
    species: str
    birth_date: datetime
    examinations: list[GeneratedExamination]


class Generator:
    @staticmethod
    def generate(
        rng: random.Random,
        owner_id: int,
        veterinarian_ids: list[int],
        examination_count: int,
        years: list[int] | None = None,
    ) -> GeneratedAnimal:
        birth_date = datetime(2018, 1, 1) + timedelta(days=rng.randrange(1096))
        species = rng.choice(tuple(DIAGNOSES))
        examinations = []
        if years is None:
            years = [rng.choice(DEFAULT_YEARS) for _ in range(examination_count)]
        for year in years:
            start = datetime(year, 1, 1)
            days_in_year = (datetime(year + 1, 1, 1) - start).days
            examination_date = start + timedelta(
                days=rng.randrange(days_in_year), hours=rng.randrange(8, 18), minutes=rng.randrange(60)
            )
            examinations.append(
                GeneratedExamination(
                    examination_date=examination_date,
                    veterinarian_id=rng.choice(veterinarian_ids),
                    temperature=Decimal(rng.randrange(370, 405)) / 10,
                    heart_rate=rng.randrange(60, 181),
                    weight=Decimal(rng.randrange(100, 5001)) / 100,
                    severity=rng.choice(("Nizka", "Stredna", "Vysoka")),
                    diagnosis=rng.choice(DIAGNOSES[species]),
                    amount=Decimal(rng.randrange(1000, 50001)) / 100,
                    due_date=examination_date.replace(hour=0, minute=0)
                    + timedelta(days=rng.randrange(7, 31)),
                    paid=rng.random() < 0.6,
                )
            )
        return GeneratedAnimal(
            owner_id=owner_id,
            animal_name=rng.choice(("Luna", "Max", "Bella", "Mia", "Rocky", "Boby")),
            species=species,
            birth_date=birth_date,
            examinations=examinations,
        )


def insert_returning(connection: oracledb.Connection, sql: str, rows: list[dict]) -> list[int]:
    with connection.cursor() as cursor:
        ids = cursor.var(int, arraysize=len(rows))
        cursor.setinputsizes(new_id=ids)
        cursor.executemany(sql, rows)
        return [ids.getvalue(index)[0] for index in range(len(rows))]


def insert_people(connection: oracledb.Connection, rows: list[dict]) -> list[int]:
    sql = """INSERT INTO osoba (meno, priezvisko)
             VALUES (:first_name, :last_name)
             RETURNING id_osoba INTO :new_id"""
    with connection.cursor() as cursor:
        cursor.execute("SAVEPOINT generator_osoba")
        while True:
            try:
                return insert_returning(connection, sql, rows)
            except oracledb.IntegrityError as exc:
                error = exc.args[0]
                message = error.message.upper()
                if error.code != 1 or not (
                    ".OSOBA_PK)" in message or "(OSOBA_PK)" in message
                ):
                    raise
                # Explicit seed IDs do not advance Oracle's identity sequence.
                cursor.execute("ROLLBACK TO SAVEPOINT generator_osoba")


def ensure_veterinarians(connection: oracledb.Connection) -> tuple[list[int], int]:
    with connection.cursor() as cursor:
        cursor.execute("SELECT id_veterinar FROM veterinar ORDER BY id_veterinar")
        veterinarian_ids = [row[0] for row in cursor.fetchall()]

    missing = VETERINARIAN_COUNT - len(veterinarian_ids)
    if missing <= 0:
        return veterinarian_ids, 0

    people = [
        {"first_name": first, "last_name": last}
        for first in ("Eva", "Nina", "Daniel", "Matej", "Petra")
        for last in ("Novak", "Kovac", "Sabol", "Urban")
    ]
    person_ids = insert_people(connection, people[:missing])
    specialties = ("Chirurgia", "Dermatológia", "Stomatológia", "Interná medicína", "Všeobecná medicína")
    new_ids = insert_returning(
        connection,
        """INSERT INTO veterinar (id_osoba, specializacia)
           VALUES (:person_id, :specialty) RETURNING id_veterinar INTO :new_id""",
        [
            {"person_id": person_id, "specialty": specialties[index % len(specialties)]}
            for index, person_id in enumerate(person_ids)
        ],
    )
    return veterinarian_ids + new_ids, len(new_ids)


def insert_owners(connection: oracledb.Connection, rng: random.Random, count: int) -> list[int]:
    group_sizes = []
    remaining = count
    while remaining:
        size = min(rng.randint(1, 3), remaining)
        group_sizes.append(size)
        remaining -= size

    people = [
        {"first_name": rng.choice(("Anna", "Jana", "Peter", "Martin", "Lucia", "Tomas")),
         "last_name": rng.choice(("Novak", "Kovac", "Horvath", "Varga", "Toth", "Molnar"))}
        for _ in group_sizes
    ]
    person_ids = insert_people(connection, people)
    addresses = [rng.choice(CITIES) for _ in person_ids]
    owner_ids = insert_returning(
        connection,
        """INSERT INTO majitel (id_osoba, adresa)
           VALUES (:person_id, t_adresa(:street, :city, :postal_code, :country))
           RETURNING id_majitel INTO :new_id""",
        [
            {"person_id": person_id, "street": f"Testovacia {rng.randint(1, 9999)}",
             "city": city, "postal_code": postal_code, "country": "Slovensko"}
            for person_id, (city, postal_code) in zip(person_ids, addresses)
        ],
    )
    return [owner_id for owner_id, size in zip(owner_ids, group_sizes) for _ in range(size)]


@lru_cache(maxsize=12)
def attachment(prefix: str, number: int, extension: str) -> bytes:
    path = RESOURCES / f"{prefix}_{number}.{extension}"
    data = path.read_bytes()
    if extension == "pdf":
        valid = data.startswith(b"%PDF-")
    else:
        valid = data.startswith(b"\xff\xd8\xff") or (
            data.startswith(b"RIFF") and data[8:12] == b"WEBP"
        )
    if not valid:
        raise ValueError(f"Neplatny format testovacieho suboru: {path}")
    return data


def insert_batch(connection: oracledb.Connection, animals: list[GeneratedAnimal],
                 previous_animals: int, previous_invoices: int) -> tuple[int, int, int, int]:
    animal_ids = insert_returning(
        connection,
        """INSERT INTO zviera (id_majitel, meno, druh, datum_narodenia)
           VALUES (:owner_id, :name, :species, :birth_date)
           RETURNING id_zviera INTO :new_id""",
        [
            {"owner_id": animal.owner_id, "name": animal.animal_name,
             "species": animal.species, "birth_date": animal.birth_date}
            for animal in animals
        ],
    )
    photo_start = (-previous_animals - 1) % PHOTO_INTERVAL
    photos = [
        {
            "animal_id": animal_id,
            "photo": attachment(PHOTO_PREFIXES[animal.species], 1 + (animal_id - 1) % 3, "jpg"),
        }
        for animal_id, animal in zip(animal_ids[photo_start::PHOTO_INTERVAL],
                                     animals[photo_start::PHOTO_INTERVAL])
    ]
    if photos:
        with connection.cursor() as cursor:
            cursor.setinputsizes(photo=oracledb.DB_TYPE_BLOB)
            cursor.executemany(
                "UPDATE zviera SET fotografia = :photo WHERE id_zviera = :animal_id",
                photos,
            )

    card_ids = insert_returning(
        connection,
        """INSERT INTO zdravotna_karta (id_zviera, datum_zalozenia)
           VALUES (:animal_id, :birth_date)
           RETURNING id_zdravotna_karta INTO :new_id""",
        [
            {"animal_id": animal_id, "birth_date": animal.birth_date}
            for animal_id, animal in zip(animal_ids, animals)
        ],
    )
    examinations = [
        {"card_id": card_id, "examination": examination}
        for card_id, animal in zip(card_ids, animals)
        for examination in animal.examinations
    ]
    examination_ids = insert_returning(
        connection,
        """INSERT INTO vysetrenie
           (id_zdravotna_karta, id_veterinar, datum_cas_vysetrenia, diagnoza, detaily_stavu)
           VALUES (:card_id, :veterinarian_id, :exam_date, :diagnosis,
                   t_zdravotny_stav(:temperature, :heart_rate, :weight, :severity))
           RETURNING id_vysetrenie INTO :new_id""",
        [
            {"card_id": row["card_id"], "veterinarian_id": row["examination"].veterinarian_id,
             "exam_date": row["examination"].examination_date,
             "diagnosis": row["examination"].diagnosis,
             "temperature": row["examination"].temperature,
             "heart_rate": row["examination"].heart_rate,
             "weight": row["examination"].weight,
             "severity": row["examination"].severity}
            for row in examinations
        ],
    )
    invoice_ids = insert_returning(
        connection,
        """INSERT INTO faktura
           (id_vysetrenie, suma_celkom, datum_vystavenia, datum_splatnosti, stav_uhrady)
           VALUES (:exam_id, :amount, :issued, :due_date, :status)
           RETURNING id_faktura INTO :new_id""",
        [
            {"exam_id": exam_id, "amount": row["examination"].amount,
             "issued": row["examination"].examination_date,
             "due_date": row["examination"].due_date,
             "status": "UHRADENA" if row["examination"].paid else "NEUHRADENA"}
            for exam_id, row in zip(examination_ids, examinations)
        ],
    )
    prescriptions = []
    invoice_items = []
    scans = []
    exams_by_year = {}
    for invoice_position, (exam_id, invoice_id, row) in enumerate(
        zip(examination_ids, invoice_ids, examinations), start=previous_invoices + 1
    ):
        examination = row["examination"]
        starts = examination.examination_date.replace(hour=0, minute=0, second=0)
        year = starts.year
        position = exams_by_year.get(year, 0)
        exams_by_year[year] = position + 1

        if position % 10 == 0:
            number = position // 10
            prescriptions.append({
                "exam_id": exam_id,
                "medicine": f"Testovaci pripravok {'ABC'[number % 3]}",
                "starts": starts,
                "ends": starts + timedelta(days=2 + number % 8),
            })
        if (invoice_position - 1) % INVOICE_ITEM_INTERVAL == 0:
            examination_fee = (examination.amount * Decimal("0.70")).quantize(Decimal("0.01"))
            invoice_items.extend((
                {"invoice_id": invoice_id, "name": "Veterinárne vyšetrenie", "price": examination_fee},
                {"invoice_id": invoice_id, "name": "Diagnostický materiál",
                 "price": examination.amount - examination_fee},
            ))
        if invoice_position % SCAN_INTERVAL == 0:
            scans.append({
                "invoice_id": invoice_id,
                "scan": attachment("test", 1 + (invoice_id - 1) % 3, "pdf"),
            })

    with connection.cursor() as cursor:
        cursor.executemany(
            """INSERT INTO predpis (id_vysetrenie, nazov_lieku, datum_od, datum_do)
               VALUES (:exam_id, :medicine, :starts, :ends)""",
            prescriptions,
        )
    if invoice_items:
        with connection.cursor() as cursor:
            cursor.executemany(
                """INSERT INTO polozka_faktury
                   (id_faktura, nazov, mnozstvo, jednotkova_cena, sadzba_dph)
                   VALUES (:invoice_id, :name, 1, :price, 0)""",
                invoice_items,
            )
    if scans:
        with connection.cursor() as cursor:
            cursor.setinputsizes(scan=oracledb.DB_TYPE_BLOB)
            cursor.executemany(
                "UPDATE faktura SET scan_faktury = :scan WHERE id_faktura = :invoice_id",
                scans,
            )

    payments = [
        {"invoice_id": invoice_id, "payment_date": row["examination"].examination_date,
         "amount": row["examination"].amount, "method": "KARTA"}
        for invoice_id, row in zip(invoice_ids, examinations) if row["examination"].paid
    ]
    if payments:
        with connection.cursor() as cursor:
            cursor.executemany(
                """INSERT INTO platba (id_faktura, datum_cas_platby, suma, sposob_platby)
                   VALUES (:invoice_id, :payment_date, :amount, :method)""",
                payments,
            )
    return len(prescriptions), len(scans), len(photos), len(invoice_items)


def populate(connection: oracledb.Connection, count: int, seed: int | None,
             years: tuple[int, ...] = DEFAULT_YEARS) -> dict[str, int]:
    if count < 1:
        raise ValueError("Pocet zaznamov musi byt kladne cislo.")
    veterinarian_ids, new_veterinarians = ensure_veterinarians(connection)

    rng = random.Random(seed)
    generated_counts = {
        "OSOBA": new_veterinarians,
        "VETERINAR": new_veterinarians,
        "MAJITEL": 0,
        "ZVIERA": 0,
        "ZDRAVOTNA_KARTA": 0,
        "VYSETRENIE": 0,
        "FAKTURA": 0,
        "POLOZKA_FAKTURY": 0,
        "PLATBA": 0,
        "PREDPIS": 0,
        "PDF_SKENY": 0,
        "FOTOGRAFIE": 0,
    }
    remaining = count
    while remaining:
        batch_invoice_count = min(BATCH_SIZE, remaining)
        examination_counts = []
        invoices_left = batch_invoice_count
        while invoices_left:
            examination_count = rng.randint(1, min(10, invoices_left))
            examination_counts.append(examination_count)
            invoices_left -= examination_count

        owner_ids = insert_owners(connection, rng, len(examination_counts))
        batch_years = [years[index % len(years)]
                       for index in range(count - remaining, count - remaining + batch_invoice_count)]
        rng.shuffle(batch_years)
        animals = []
        offset = 0
        for owner_id, examination_count in zip(owner_ids, examination_counts):
            end = offset + examination_count
            animals.append(Generator.generate(
                rng, owner_id, veterinarian_ids, examination_count, batch_years[offset:end]
            ))
            offset = end
        prescriptions, scans, photos, invoice_items = insert_batch(
            connection, animals, generated_counts["ZVIERA"], generated_counts["FAKTURA"]
        )
        generated_counts["PREDPIS"] += prescriptions
        generated_counts["POLOZKA_FAKTURY"] += invoice_items
        generated_counts["PDF_SKENY"] += scans
        generated_counts["FOTOGRAFIE"] += photos
        owner_count = len(set(owner_ids))
        generated_counts["OSOBA"] += owner_count
        generated_counts["MAJITEL"] += owner_count
        generated_counts["ZVIERA"] += len(animals)
        generated_counts["ZDRAVOTNA_KARTA"] += len(animals)
        generated_counts["VYSETRENIE"] += batch_invoice_count
        generated_counts["FAKTURA"] += batch_invoice_count
        generated_counts["PLATBA"] += sum(
            examination.paid for animal in animals for examination in animal.examinations
        )
        remaining -= batch_invoice_count
    connection.commit()
    return generated_counts


def connection_settings(env_file: Path) -> dict[str, str]:
    if not env_file.is_file():
        raise FileNotFoundError(f"Subor .env neexistuje: {env_file}")
    values = dotenv_values(env_file)
    missing = [key for key in ("DB_USER", "DB_PASSWORD", "DB_HOST", "DB_SERVICE") if not values.get(key)]
    user, password = values.get("DB_USER"), values.get("DB_PASSWORD")
    host, service = values.get("DB_HOST"), values.get("DB_SERVICE")
    if not user or not password or not host or not service:
        raise ValueError("V subore .env chybaju: " + ", ".join(missing))
    port = int(values.get("DB_PORT") or "1521")
    if not 1 <= port <= 65535:
        raise ValueError("DB_PORT musi byt v rozsahu 1 az 65535.")
    return {
        "user": user,
        "password": password,
        "dsn": oracledb.makedsn(host, port, service_name=service),
    }


def positive_int(value: str) -> int:
    try:
        number = int(value)
    except ValueError as exc:
        raise argparse.ArgumentTypeError("Zadajte cele cislo.") from exc
    if number < 1:
        raise argparse.ArgumentTypeError("Pocet musi byt kladne cislo.")
    return number


def main() -> int:
    parser = argparse.ArgumentParser(description="Generovanie testovacich zaznamov do Oracle.")
    parser.add_argument("-n", "--count", type=positive_int, default=100_000, help="pocet faktur (default: 100000)")
    parser.add_argument("--year", type=int, choices=DEFAULT_YEARS,
                        help="rok vysetreni (bez parametra: oba roky rovnomerne)")
    parser.add_argument("--seed", type=int, help="seed pre opakovatelne generovanie")
    parser.add_argument("--env-file", type=Path, default=DEFAULT_ENV_FILE, help="cesta k suboru .env")
    args = parser.parse_args()
    try:
        with oracledb.connect(**connection_settings(args.env_file)) as connection:
            years = DEFAULT_YEARS if args.year is None else (args.year,)
            generated_counts = populate(connection, args.count, args.seed, years)
    except (OSError, ValueError, oracledb.Error) as exc:
        print(f"Generovanie zlyhalo: {exc}", file=sys.stderr)
        return 1
    print("Vygenerovane zaznamy:")
    for table, count in generated_counts.items():
        print(f"{table}: {count}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
