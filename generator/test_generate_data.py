import random
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from unittest.mock import patch

import generate_data


class FakeVariable:
    def __init__(self):
        self.values = []

    def getvalue(self, index):
        return [self.values[index]]


class FakeCursor:
    def __init__(self, connection):
        self.connection = connection
        self.result = []
        self.output = None

    def __enter__(self):
        return self

    def __exit__(self, *args):
        pass

    def execute(self, sql):
        if "FROM veterinar" in sql:
            self.result = [(value,) for value in self.connection.veterinarians]
        elif sql.startswith(("SAVEPOINT", "ROLLBACK TO")):
            self.result = []
        else:
            raise AssertionError(sql)

    def fetchall(self):
        return self.result

    def var(self, typ, arraysize):
        return FakeVariable()

    def setinputsizes(self, **types):
        self.output = types.get("new_id")

    def executemany(self, sql, rows):
        self.connection.batches.append((sql, rows))
        ids = []
        if self.output is not None:
            start = self.connection.next_id
            ids = list(range(start, start + len(rows)))
            self.output.values = ids
            self.connection.next_id += len(rows)
        self.connection.inserts.append((sql, rows, ids))


class FakeConnection:
    def __init__(self, veterinarians=(10, 11)):
        self.veterinarians = veterinarians
        self.next_id = 100
        self.batches = []
        self.inserts = []
        self.committed = False

    def cursor(self):
        return FakeCursor(self)

    def commit(self):
        self.committed = True


class GeneratorTests(unittest.TestCase):
    def test_seed_dates_and_examination_counts(self):
        def generate(seed):
            rng = random.Random(seed)
            return [
                generate_data.Generator.generate(rng, owner_id, [3, 4], rng.randint(1, 10))
                for owner_id in range(1000)
            ]

        records = generate(42)
        self.assertEqual(records, generate(42))
        self.assertNotEqual(records, generate(43))
        examinations = [exam for animal in records for exam in animal.examinations]
        self.assertTrue(all(1 <= len(animal.examinations) <= 10 for animal in records))
        self.assertTrue(any(exam.due_date.year == 2025 and not exam.paid for exam in examinations))
        self.assertTrue(any(exam.paid for exam in examinations))
        self.assertTrue(all(
            animal.birth_date <= exam.examination_date < exam.due_date
            for animal in records
            for exam in animal.examinations
        ))

    def test_invoices_examinations_and_owner_relationships(self):
        connection = FakeConnection()
        generated_counts = generate_data.populate(connection, 1001, 42)
        self.assertTrue(connection.committed)
        animals = [
            row for sql, rows, _ in connection.inserts if "INSERT INTO zviera" in sql for row in rows
        ]
        cards = [
            (row, card_id)
            for sql, rows, ids in connection.inserts if "INSERT INTO zdravotna_karta" in sql
            for row, card_id in zip(rows, ids)
        ]
        exams = [
            (row, exam_id)
            for sql, rows, ids in connection.inserts if "INSERT INTO vysetrenie" in sql
            for row, exam_id in zip(rows, ids)
        ]
        invoices = [
            (row, invoice_id)
            for sql, rows, ids in connection.inserts if "INSERT INTO faktura" in sql
            for row, invoice_id in zip(rows, ids)
        ]
        payments = [
            row for sql, rows, _ in connection.inserts if "INSERT INTO platba" in sql for row in rows
        ]

        self.assertEqual(len(invoices), 1001)
        self.assertEqual(len(exams), len(invoices))
        self.assertEqual(Counter(row["exam_date"].year for row, _ in exams), {2025: 501, 2026: 500})
        self.assertTrue(all(row["diagnosis"] for row, _ in exams))
        self.assertEqual(len(cards), len(animals))
        inserted_counts = {
            table.upper(): sum(
                len(rows) for sql, rows, _ in connection.inserts
                if f"INSERT INTO {table.upper()}" in sql.upper()
            )
            for table in ("osoba", "majitel", "zviera", "zdravotna_karta",
                          "vysetrenie", "faktura", "platba", "predpis", "veterinar", "polozka_faktury")
        }
        scan_rows = [row for sql, rows, _ in connection.inserts
                     if "SET scan_faktury" in sql for row in rows]
        photo_rows = [row for sql, rows, _ in connection.inserts
                      if "SET fotografia" in sql for row in rows]
        inserted_counts["PDF_SKENY"] = len(scan_rows)
        inserted_counts["FOTOGRAFIE"] = len(photo_rows)
        self.assertEqual(generated_counts, inserted_counts)
        self.assertEqual(generated_counts["VETERINAR"], 18)
        item_totals = Counter()
        item_counts = Counter()
        for sql, rows, _ in connection.inserts:
            if "INSERT INTO polozka_faktury" in sql:
                for row in rows:
                    item_totals[row["invoice_id"]] += row["price"]
                    item_counts[row["invoice_id"]] += 1
        self.assertEqual(dict(item_totals), {invoice_id: row["amount"]
                                            for row, invoice_id in invoices[::100]})
        self.assertTrue(all(count == 2 for count in item_counts.values()))

        species_by_animal = {animal_id: row["species"] for sql, rows, ids in connection.inserts
                             if "INSERT INTO zviera" in sql for row, animal_id in zip(rows, ids)}
        for row in photo_rows:
            prefix = generate_data.PHOTO_PREFIXES[species_by_animal[row["animal_id"]]]
            self.assertIn(row["photo"], [generate_data.attachment(prefix, n, "jpg") for n in (1, 2, 3)])
        self.assertEqual(len(photo_rows), 0)
        self.assertEqual(scan_rows, [])
        self.assertTrue(all(row["scan"].startswith(b"%PDF-") for row in scan_rows))

        exam_dates = {exam_id: row["exam_date"] for row, exam_id in exams}
        prescriptions = [row for sql, rows, _ in connection.inserts
                         if "INSERT INTO predpis" in sql for row in rows]
        self.assertEqual({row["starts"].year for row in prescriptions}, {2025, 2026})
        for row in prescriptions:
            self.assertEqual(row["starts"].date(), exam_dates[row["exam_id"]].date())
            self.assertGreater(row["ends"], row["starts"])
        card_ids_by_animal = {row["animal_id"]: card_id for row, card_id in cards}
        exam_counts_by_card = Counter(row["card_id"] for row, _ in exams)
        self.assertEqual(set(card_ids_by_animal.values()), set(exam_counts_by_card))
        self.assertTrue(all(1 <= count <= 10 for count in exam_counts_by_card.values()))
        animal_counts_by_owner = Counter(row["owner_id"] for row in animals)
        self.assertTrue(all(1 <= count <= 3 for count in animal_counts_by_owner.values()))
        self.assertEqual({row["exam_id"] for row, _ in invoices}, {exam_id for _, exam_id in exams})
        paid = {
            invoice_id: row["amount"]
            for row, invoice_id in invoices
            if row["status"] == "UHRADENA"
        }
        self.assertEqual({row["invoice_id"]: row["amount"] for row in payments}, paid)

    def test_100000_invoices_are_batched(self):
        connection = FakeConnection()
        sizes = []
        next_owner_id = iter(range(1, 100001))
        with patch.object(
            generate_data,
            "insert_owners",
            side_effect=lambda _, __, count: [next(next_owner_id) for _ in range(count)],
        ), patch.object(
            generate_data,
            "insert_batch",
            side_effect=lambda _, animals, _previous_animals, _previous_invoices: sizes.append(
                sum(len(animal.examinations) for animal in animals)
            ) or (0, 0, 0, 0),
        ):
            generated_counts = generate_data.populate(connection, 100000, 42)
        self.assertEqual(sum(sizes), 100000)
        self.assertEqual(len(sizes), 100)
        self.assertTrue(connection.committed)
        self.assertEqual(generated_counts["VYSETRENIE"], 100000)
        self.assertEqual(generated_counts["FAKTURA"], 100000)
    def test_populates_empty_veterinarian_table(self):
        connection = FakeConnection(veterinarians=())
        counts = generate_data.populate(connection, 25, 42)
        veterinarian_ids = {vet_id for sql, _, ids in connection.inserts
                            if "INSERT INTO veterinar" in sql for vet_id in ids}
        self.assertEqual(counts["VETERINAR"], 20)
        self.assertEqual(len(veterinarian_ids), 20)
        self.assertTrue(all(row["veterinarian_id"] in veterinarian_ids
                            for sql, rows, _ in connection.inserts if "INSERT INTO vysetrenie" in sql
                            for row in rows))
        self.assertTrue(connection.committed)

    def test_separate_attachment_intervals_across_batches(self):
        connection = FakeConnection()
        counts = generate_data.populate(connection, 65_000, 42)
        animal_ids = [animal_id for sql, _, ids in connection.inserts if "INSERT INTO zviera" in sql
                      for animal_id in ids]
        photo_ids = [row["animal_id"] for sql, rows, _ in connection.inserts
                     if "SET fotografia" in sql for row in rows]
        self.assertGreaterEqual(len(animal_ids), 10_000)
        self.assertEqual(photo_ids, animal_ids[899::900])
        self.assertEqual(counts["PDF_SKENY"], 13)

    def test_generation_for_a_single_year(self):
        connection = FakeConnection()
        generate_data.populate(connection, 25, 42, (2026,))
        dates = [row["exam_date"] for sql, rows, _ in connection.inserts
                 if "INSERT INTO vysetrenie" in sql for row in rows]
        self.assertEqual(len(dates), 25)
        self.assertTrue(all(date.year == 2026 for date in dates))

    def test_batch_failure_does_not_commit(self):
        connection = FakeConnection()
        with patch.object(
            generate_data, "insert_owners", side_effect=lambda _, __, count: list(range(count))
        ), patch.object(
            generate_data, "insert_batch", side_effect=[(0, 0, 0, 0), RuntimeError("insert failed")]
        ):
            with self.assertRaisesRegex(RuntimeError, "insert failed"):
                generate_data.populate(connection, 1001, 42)
        self.assertFalse(connection.committed)

    def test_reads_env_and_rejects_missing_settings(self):
        with tempfile.TemporaryDirectory() as directory:
            env = Path(directory) / ".env"
            env.write_text(
                "DB_USER=test\nDB_PASSWORD=test\nDB_HOST=localhost\n"
                "DB_PORT=1521\nDB_SERVICE=testdb\n", encoding="utf-8"
            )
            config = generate_data.connection_settings(env)
            self.assertEqual(config["user"], "test")
            self.assertIn("testdb", config["dsn"])
            env.write_text("DB_USER=test\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "DB_PASSWORD"):
                generate_data.connection_settings(env)


if __name__ == "__main__":
    unittest.main()
