#!/usr/bin/env python3
"""
Données de l'appli dans l'émulateur, pour le contrôle de mise à jour (tools/upgrade/upgrade-check.sh).

  inject  <dossier> <sauvegarde.json>                    remplit la base et les paramètres récupérés de l'ancien APK
  dump    <dossier> <sortie.json>                        relevé de la base et des paramètres
  compare <avant.json> <après.json> <bibliothèque.json> <LibraryCleanup.kt>
                                                         compare les relevés ; code 1 si des données sont perdues

<dossier> contient databases/ (ct.db et ses fichiers -wal, -shm) et shared_prefs/ (ct.xml), copiés de
/data/data/com.jpnlnx.ct. Les données injectées viennent de la sauvegarde fictive : aucune donnée réelle.
"""
import json, os, re, sqlite3, sys
import xml.etree.ElementTree as ET


def key(name):
    """Clé de nom des exercices (Exercise.nameKey)."""
    return "".join(c for c in name.lower() if c.isalnum())


def open_db(folder):
    db = sqlite3.connect(os.path.join(folder, "databases", "ct.db"))
    db.row_factory = sqlite3.Row
    return db


def columns(db, table):
    return [r[1] for r in db.execute(f"PRAGMA table_info(`{table}`)")]


def read_prefs(folder):
    path = os.path.join(folder, "shared_prefs", "ct.xml")
    if not os.path.exists(path):
        return {}
    out = {}
    for el in ET.parse(path).getroot():
        name = el.get("name")
        if el.tag == "string":
            out[name] = ["string", el.text or ""]
        elif el.tag == "set":
            out[name] = ["set", sorted(x.text or "" for x in el)]
        else:
            out[name] = [el.tag, el.get("value")]
    return out


def write_prefs(folder, prefs):
    root = ET.Element("map")
    for name, (kind, value) in prefs.items():
        el = ET.SubElement(root, kind, name=name)
        if kind == "string":
            el.text = value
        elif kind == "set":
            for v in value:
                ET.SubElement(el, "string").text = v
        else:
            el.set("value", str(value))
    os.makedirs(os.path.join(folder, "shared_prefs"), exist_ok=True)
    with open(os.path.join(folder, "shared_prefs", "ct.xml"), "wb") as f:
        f.write(b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
        f.write(ET.tostring(root, encoding="utf-8"))


def inject(folder, backup_path):
    backup = json.load(open(backup_path, encoding="utf-8"))
    db = open_db(folder)
    ex_cols, s_cols = columns(db, "exercises"), columns(db, "sessions")
    rows = db.execute("SELECT id, name FROM exercises").fetchall()
    by_key = {key(r["name"]): r["id"] for r in rows}
    # Étoiles, « Trop dur » et rotation posés sur les exercices de la bibliothèque de l'ancien APK, par nom.
    marked = 0
    for e in backup["exercises"]:
        rid = by_key.get(key(e["name"]))
        if rid is None:
            continue
        sets = {"lastDone": e["lastDone"]}
        if "favorite" in ex_cols:
            sets["favorite"] = 1 if e["favorite"] else 0
        if "tooHard" in ex_cols:
            sets["tooHard"] = e["tooHard"]
        db.execute("UPDATE exercises SET " + ", ".join(f"{k} = ?" for k in sets) + " WHERE id = ?", [*sets.values(), rid])
        marked += 1
    # Séances : celles que cette version pouvait enregistrer (pas de For Time sans « forTimes », pas d'effort
    # ressenti ni de format sans « rpe »).
    db.execute("DELETE FROM sessions")
    db.execute("DELETE FROM favorites")
    kept = 0
    for s in backup["sessions"]:
        plan = json.loads(s["planJson"])
        fmt = plan.get("settings", {}).get("format", "CIRCUIT")
        if "rpe" not in s_cols and ("format" in plan.get("settings", {}) or s.get("rpe") is not None):
            continue
        if "forTimes" not in s_cols and fmt == "FOR_TIME":
            continue
        values = {k: v for k, v in s.items() if k in s_cols}
        values["completed"] = 1 if values["completed"] else 0
        db.execute(f"INSERT INTO sessions ({', '.join(values)}) VALUES ({', '.join('?' * len(values))})", list(values.values()))
        kept += 1
    for f in backup["favorites"]:
        db.execute("INSERT INTO favorites (id, name, createdAt, planJson) VALUES (?, ?, ?, ?)", [f["id"], f["name"], f["createdAt"], f["planJson"]])
    db.commit()
    db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    db.close()
    for suffix in ("-wal", "-shm"):
        p = os.path.join(folder, "databases", "ct.db" + suffix)
        if os.path.exists(p):
            os.remove(p)

    prefs = read_prefs(folder)
    p = backup["prefs"]
    prefs.update({
        "settings": ["string", json.dumps(backup["settings"], separators=(",", ":"), ensure_ascii=False)],
        "voice": ["boolean", str(p["voiceEnabled"]).lower()],
        "volume": ["float", p["voiceVolume"]],
        "rate": ["float", p["voiceRate"]],
        "voiceName": ["string", p["voiceName"]],
        "theme": ["string", p["theme"]],
        "beeps": ["boolean", str(p["beeps"]).lower()],
        "vibrations": ["boolean", str(p["vibrations"]).lower()],
        "ducking": ["string", p["ducking"]],
        "weeklyGoal": ["int", p["weeklyGoal"]],
        "dayPresets": ["string", json.dumps(p["dayPresets"], separators=(",", ":"), ensure_ascii=False)],
        "program": ["string", json.dumps(p["program"], separators=(",", ":"))],
        "languageChosen": ["boolean", "true"],
        "tutorialSeen": ["boolean", "true"],
    })
    write_prefs(folder, prefs)
    print(f"injecté : {kept} séances, {len(backup['favorites'])} favoris, {marked} exercices marqués")


def dump(folder, out_path):
    db = open_db(folder)
    data = {
        "version": db.execute("PRAGMA user_version").fetchone()[0],
        "columns": {t: columns(db, t) for t in ("exercises", "sessions", "favorites")},
        "exercises": [dict(r) for r in db.execute("SELECT * FROM exercises ORDER BY id")],
        "sessions": [dict(r) for r in db.execute("SELECT * FROM sessions ORDER BY id")],
        "favorites": [dict(r) for r in db.execute("SELECT * FROM favorites ORDER BY id")],
        "prefs": read_prefs(folder),
    }
    db.close()
    json.dump(data, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)


def compare(before_path, after_path, board_path, cleanup_path):
    before = json.load(open(before_path, encoding="utf-8"))
    after = json.load(open(after_path, encoding="utf-8"))
    board = {key(b["name"]) for b in json.load(open(board_path, encoding="utf-8"))}
    src = open(cleanup_path, encoding="utf-8").read()
    deleted_block = re.search(r"val DELETED: List<String> = listOf\((.*?)\)", src, re.S).group(1)
    cleanup = {key(n) for n in re.findall(r'"([^"]+)"', deleted_block)}
    problems, notes = [], []

    a_sessions = {s["id"]: s for s in after["sessions"]}
    for s in before["sessions"]:
        a = a_sessions.get(s["id"])
        if a is None:
            problems.append(f"séance {s['id']} perdue")
            continue
        diff = [k for k in s if a.get(k) != s[k]]
        extra = [k for k in a if k not in s and a[k] is not None]
        if diff or extra:
            problems.append(f"séance {s['id']} modifiée : {diff + extra}")
    if len(after["sessions"]) != len(before["sessions"]):
        problems.append(f"{len(after['sessions'])} séances au lieu de {len(before['sessions'])}")
    if after["favorites"] != before["favorites"]:
        problems.append(f"séances favorites modifiées : {[f['name'] for f in after['favorites']]} au lieu de {[f['name'] for f in before['favorites']]}")

    a_by_id = {e["id"]: e for e in after["exercises"]}
    a_by_key = {}
    for e in after["exercises"]:
        a_by_key.setdefault(key(e["name"]), e)
    removed_by_design = []
    for e in before["exercises"]:
        a = a_by_id.get(e["id"]) if e["id"] in a_by_id and key(a_by_id[e["id"]]["name"]) == key(e["name"]) else a_by_key.get(key(e["name"])) or a_by_id.get(e["id"])
        has_data = bool(e.get("favorite")) or bool(e.get("tooHard")) or e.get("lastDone") is not None
        if a is None:
            if not has_data:
                continue
            if key(e["name"]) in cleanup or key(e["name"]) not in board:
                removed_by_design.append(e["name"])
            else:
                problems.append(f"exercice « {e['name']} » perdu avec ses données")
            continue
        if e.get("favorite") and not a.get("favorite"):
            problems.append(f"« {e['name']} » : étoile perdue")
        if e.get("tooHard") and e.get("tooHard") != a.get("tooHard"):
            problems.append(f"« {e['name']} » : Trop dur {e['tooHard']} → {a.get('tooHard')}")
        if e.get("lastDone") != a.get("lastDone"):
            problems.append(f"« {e['name']} » : date de rotation {e.get('lastDone')} → {a.get('lastDone')}")
    if removed_by_design:
        notes.append(f"{len(removed_by_design)} exercice(s) marqué(s) retiré(s) de la bibliothèque (voulu) : {', '.join(removed_by_design)}")

    bp, ap = before["prefs"], after["prefs"]
    for name, value in bp.items():
        if name == "settings":
            continue
        if ap.get(name) != value:
            problems.append(f"paramètre « {name} » : {value} → {ap.get(name)}")
    if "settings" in bp:
        s_before = json.loads(bp["settings"][1])
        s_after = json.loads(ap["settings"][1]) if "settings" in ap else None
        if s_after is None:
            problems.append("réglages de séance perdus")
        else:
            changed = [k for k in s_before if s_after.get(k) != s_before[k]]
            if changed:
                problems.append(f"réglages de séance modifiés : {', '.join(f'{k} {s_before[k]} → {s_after.get(k)}' for k in changed)}")
    notes.append(f"base v{before['version']} → v{after['version']}, {len(after['sessions'])} séances, {len(after['favorites'])} favoris, "
                 f"{sum(1 for e in after['exercises'] if e.get('favorite'))} étoiles, {len(after['exercises'])} exercices")
    for n in notes:
        print("  " + n)
    for p in problems:
        print("  PERTE : " + p)
    return 1 if problems else 0


if __name__ == "__main__":
    cmd, args = sys.argv[1], sys.argv[2:]
    if cmd == "inject":
        inject(*args)
    elif cmd == "dump":
        dump(*args)
    elif cmd == "compare":
        sys.exit(compare(*args))
    else:
        sys.exit(f"commande inconnue : {cmd}")
