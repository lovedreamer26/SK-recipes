"""Execute the actual Kotlin 8->9 SQL against Room's exported SQLite schemas."""
import json
import re
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCHEMAS = ROOT / "app/schemas/com.sk.app.data.db.SkDatabase"


def load(version):
    return json.loads((SCHEMAS / f"{version}.json").read_text())["database"]


def create(schema):
    db = sqlite3.connect(":memory:")
    for entity in schema["entities"]:
        name = entity["tableName"]
        db.execute(entity["createSql"].replace("${TABLE_NAME}", name))
        for index in entity["indices"]:
            db.execute(index["createSql"].replace("${TABLE_NAME}", name))
    return db


old, new = load(8), load(9)
db = create(old)
before = {}
for entity in old["entities"]:
    name = entity["tableName"]
    fields = entity["fields"]
    values = [1 if f["affinity"] in ("INTEGER", "REAL") else "seed" for f in fields]
    if name == "media_titles":
        overrides = {"title": "Матрица", "originalTitle": "The Matrix", "type": "movie",
                     "status": "watched", "rating": 10, "comment": "Личный отзыв",
                     "year": 1999, "genres": '["фантастика"]', "tmdbId": 603,
                     "posterPath": "/local/poster.jpg"}
        values = [overrides.get(f["columnName"], v) for f, v in zip(fields, values)]
    columns = ",".join(f'`{f["columnName"]}`' for f in fields)
    db.execute(f"INSERT INTO `{name}` ({columns}) VALUES ({','.join('?' for _ in fields)})", values)
    before[name] = (columns, db.execute(f"SELECT {columns} FROM `{name}`").fetchall())

source = (ROOT / "app/src/main/kotlin/com/sk/app/data/db/SkDatabase.kt").read_text(encoding="utf-8-sig")
body = source.split("val MIGRATION_8_9 =", 1)[1].split("fun build(", 1)[0]
statements = re.findall(r"db\.execSQL\((.*?)\)", body, re.S)
# CREATE statements contain SQL parentheses inside Kotlin strings: tokenize calls instead.
statements = []
for match in re.finditer(r"db\.execSQL\(", body):
    index, depth, quoted, escaped = match.end(), 1, False, False
    start = index
    while depth:
        char = body[index]
        if quoted:
            if escaped:
                escaped = False
            elif char == "\\":
                escaped = True
            elif char == '"':
                quoted = False
        elif char == '"':
            quoted = True
        elif char == "(":
            depth += 1
        elif char == ")":
            depth -= 1
        index += 1
    literals = re.findall(r'"(?:[^"\\]|\\.)*"', body[start:index - 1])
    statements.append("".join(json.loads(s) for s in literals))

assert len(statements) == 16, f"Unexpected migration SQL count: {len(statements)}"
for sql in statements:
    db.execute(sql)

expected = create(new)
for entity in new["entities"]:
    name = entity["tableName"]
    # ALTER appends columns; Room validates columns by name, not physical order.
    for pragma in ("table_info", "foreign_key_list"):
        actual = sorted(tuple(row[1:]) if pragma == "table_info" else tuple(row) for row in db.execute(f"PRAGMA {pragma}(`{name}`)"))
        target = sorted(tuple(row[1:]) if pragma == "table_info" else tuple(row) for row in expected.execute(f"PRAGMA {pragma}(`{name}`)"))
        assert actual == target, (name, pragma, actual, target)
    actual_indexes = {r[1]: r[2] for r in db.execute(f"PRAGMA index_list(`{name}`)")}
    target_indexes = {r[1]: r[2] for r in expected.execute(f"PRAGMA index_list(`{name}`)")}
    assert actual_indexes == target_indexes, (name, "indexes")
    for index in actual_indexes:
        assert list(db.execute(f"PRAGMA index_info(`{index}`)")) == list(expected.execute(f"PRAGMA index_info(`{index}`)")), (name, index)

for name, (columns, rows) in before.items():
    assert db.execute(f"SELECT {columns} FROM `{name}`").fetchall() == rows, name
assert db.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
assert db.execute("SELECT imdbId, imdbRating FROM media_titles").fetchone() == (None, None)
db.execute("UPDATE media_titles SET imdbId='tt0133093',imdbRating=8.7")
db.execute("INSERT INTO omdb_cache VALUES ('detail|tt0133093','detail','{}',123)")
assert db.execute("SELECT rating,comment,tmdbId,imdbRating FROM media_titles").fetchone() == (10, "Личный отзыв", 603, 8.7)
print(f"PASS: {len(statements)} actual migration statements; {len(new['entities'])} tables match v9; rows in all {len(before)} existing tables unchanged; new OMDb fields and cache writable; SQLite integrity OK.")
