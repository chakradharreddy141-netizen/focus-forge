"""Run the production migration SQL against populated Room v6 tables."""
import json
import re
import sqlite3
from pathlib import Path

app = Path(__file__).resolve().parents[1] / "app"
schemas = app / "schemas/com.focusforge.data.db.FocusForgeDatabase"
db = sqlite3.connect(":memory:")
for table in json.loads((schemas / "6.json").read_text())["database"]["entities"]:
    db.execute(table["createSql"].replace("${TABLE_NAME}", table["tableName"]))

usage = "INSERT INTO usage_logs VALUES(NULL, 'pkg', 'App', ?, ?, ?, ?)"
checkin = "INSERT INTO streak_check_ins VALUES(NULL, ?, ?)"
db.executemany(usage, [("2026-01-01", 20, 2, 4), ("2026-01-01", 12, 3, 1),
                       ("2026-01-02", 5, 1, 0)])
db.executemany(checkin, [(1, "2026-01-01"), (1, "2026-01-01"), (2, "2026-01-01")])
source = (app / "src/main/java/com/focusforge/di/DatabaseModule.kt").read_text(encoding="utf8")
migration = source.split("internal val MIGRATION_6_7", 1)[1].split("@Provides", 1)[0]
with db:
    for sql in re.findall(r'db[.]execSQL[(]"([^"]+)"[)]', migration):
        db.execute(sql)
assert db.execute("SELECT id,totalMinutes,openCount,blockedCount FROM usage_logs ORDER BY id").fetchall() == [(1, 20, 3, 4), (3, 5, 1, 0)]
assert db.execute("SELECT id,streakId FROM streak_check_ins ORDER BY id").fetchall() == [(1, 1), (3, 2)]
for sql, args in [(usage, ("2026-01-01", 1, 1, 1)), (checkin, (1, "2026-01-01"))]:
    try:
        db.execute(sql, args)
    except sqlite3.IntegrityError:
        continue
    raise AssertionError("Duplicate accepted after migration")
print("Room 6 to 7 migration passed")
