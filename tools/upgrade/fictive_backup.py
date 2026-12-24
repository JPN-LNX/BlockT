#!/usr/bin/env python3
"""
Sauvegarde fictive pour les tests de mise à jour (tests Robolectric et émulateur) : même forme qu'une vraie
sauvegarde BlockT (bibliothèque intégrée, séances aux formats de plan successifs depuis octobre 2026, favoris,
réglages et paramètres modifiés), sans aucune donnée réelle. Déterministe (graine fixe).

    python3 tools/upgrade/fictive_backup.py app/src/main/assets/exercise_board.json app/src/test/resources/upgrade/fictive-backup.json
"""
import json, random, sys

CATEGORY = {"pdc": "BODYWEIGHT", "bar": "BAR", "poids": "WEIGHTS", "sangles": "STRAPS", "elastique": "BAND", "echauffement": "WARMUP", "calme": "COOLDOWN"}
EQUIPMENT = {"pdc": "BODYWEIGHT", "bar": "PULLUP_BAR", "poids": "WEIGHTS", "sangles": "STRAPS", "elastique": "BAND"}
ZONE = {1: "UPPER", 2: "LOWER", 3: "CORE", 4: "FULL"}
DAY = 86_400_000
START = 1_793_200_000_000  # fin octobre 2026


def main(board_path, out_path):
    rnd = random.Random(20261223)
    board = json.load(open(board_path, encoding="utf-8"))
    exercises = []
    for b in board:
        unilateral = bool(b.get("unilateral", False))
        exercises.append({
            "id": b["id"], "name": b["name"], "category": b["cat"], "zone": b["col"], "level": b["diff"],
            "cues": "\n".join(b.get("cues", [])), "unilateral": unilateral, "halfway": not unilateral,
            "lastDone": None, "favorite": False, "block": b.get("block", "circuit"), "tooHard": 0,
            "pattern": b.get("pattern", "none"), "pattern2": b.get("pattern2", "none"), "mob": bool(b.get("mob", False)),
        })
    work = [e for e in exercises if e["category"] in EQUIPMENT]
    warm = [e for e in exercises if e["category"] == "echauffement"]
    cool = [e for e in exercises if e["category"] == "calme"]
    for e in rnd.sample(work, 15):
        e["favorite"] = True
    for e, v in zip(rnd.sample([e for e in work if not e["favorite"]], 6), [1, 1, 1, 1, 2, 2]):
        e["tooHard"] = v
    # Réglage à la main : bloc force et annonce de mi-exercice changés sur quelques exercices.
    for e in rnd.sample(work, 4):
        e["block"] = "force"
    for e in rnd.sample(work, 3):
        e["halfway"] = not e["halfway"]

    def ex_v1(e):  # plan d'octobre 2026
        return {"id": e["id"], "name": e["name"], "category": CATEGORY[e["category"]], "zone": ZONE[e["zone"]],
                "level": e["level"], "cues": [], "unilateral": e["unilateral"]}

    def ex_v2(e, section=None):  # novembre : consignes, mi-exercice, favori, bloc, section
        d = ex_v1(e) | {"cues": e["cues"].split("\n") if e["cues"] else [], "halfway": e["halfway"], "favorite": e["favorite"], "block": e["block"]}
        if section:
            d["section"] = section
        return d

    def ex_v3(e, section=None):  # décembre : trop dur, schémas, mob
        return ex_v2(e, section) | {"tooHard": e["tooHard"], "pattern": e["pattern"], "pattern2": e["pattern2"], "mob": e["mob"]}

    def settings_v1(split):
        return {"split": split, "totalMinutes": rnd.choice([40, 45, 60]), "effortSec": rnd.choice([40, 45, 50]),
                "transitionSec": rnd.choice([15, 20]), "pauseSec": rnd.choice([30, 60, 90]), "warmup": True}

    def settings_v2(split):
        return settings_v1(split) | {"circuitMode": rnd.choice(["PYRAMID", "ALTERNATE"]), "forceEnabled": rnd.random() < 0.5,
                                    "forceMinutes": 20, "forceExercises": 3, "forceSets": 4, "forceEffortSec": 40, "forceRestSec": 40, "forceDefaults": 2}

    def settings_v3(split, fmt):
        timing = {"totalMinutes": 45, "effortSec": 50, "transitionSec": 15, "pauseSec": 60, "forceEnabled": False, "amrapMinutes": 10}
        return settings_v2(split) | {"exerciseChoice": rnd.choice(["FAVORITES", "RANDOM"]), "format": fmt, "amrapMinutes": 10,
                                    "cooldown": rnd.choice(["OFF", "ON", "OFFER"]), "zones": ["UPPER", "LOWER", "CORE", "FULL"],
                                    "movementPattern": False, "movementBodyweight": True, "beforeMovementPattern": None, "program": None,
                                    "formatMemory": {k: timing for k in ["CIRCUIT", "TABATA", "EMOM", "PYRAMID", "HIIT", "MOBILITY", "FOR_TIME", "AMRAP", "MOVEMENT_PATTERN"]},
                                    "formatDefaults": 2}

    def split_for():
        cats = rnd.sample(list(EQUIPMENT), rnd.randint(1, 3))
        parts = [100] if len(cats) == 1 else ([50, 50] if len(cats) == 2 else [40, 30, 30])
        return {EQUIPMENT[c]: p for c, p in zip(cats, parts)}, cats

    sessions = []
    t = START
    for i in range(36):
        t += rnd.randint(1, 3) * DAY + rnd.randint(0, 6) * 3_600_000
        era = 1 if i < 12 else (2 if i < 28 else 3)
        split, cats = split_for()
        pool = [e for e in work if e["category"] in cats] or work
        nblocks = rnd.randint(2, 4)
        blocks_ex = [[rnd.choice([e for e in pool if e["zone"] == z] or pool) for z in (1, 2, 3, 4)] for _ in range(nblocks)]
        wu = rnd.sample(warm, 5)
        fmt = rnd.choice(["CIRCUIT", "CIRCUIT", "AMRAP", "FOR_TIME", "EMOM", "TABATA"]) if era == 3 else "CIRCUIT"
        ex = {1: lambda e, s=None: ex_v1(e), 2: ex_v2, 3: ex_v3}[era]

        def slot(e, k):
            d = {"exercise": ex(e), "equipment": EQUIPMENT[e["category"]], "zone": ZONE[e["zone"]], "hardSlot": e["level"] >= 3, "complement": False}
            if era >= 2:
                d |= {"section": "circuit", "level": e["level"]}
            return d

        plan = {"settings": {1: lambda: settings_v1(split), 2: lambda: settings_v2(split), 3: lambda: settings_v3(split, fmt)}[era](),
                "warmup": [ex(e, "warmup") for e in wu], "blocks": [[slot(e, k) for k, e in enumerate(b)] for b in blocks_ex]}
        if era >= 2:
            plan |= {"force": [], "forceSets": 4, "forceSkipped": False}
        if era == 3:
            plan["cooldown"] = [ex(e, "cooldown") for e in rnd.sample(cool, 3)]
        done = [ex(e, "warmup") for e in wu] + [ex(e, "circuit") for b in blocks_ex for e in b]
        completed = rnd.random() < 0.85
        if not completed:
            done = done[: rnd.randint(5, len(done) - 1)]
        active = plan["settings"]["totalMinutes"] * 60 - rnd.randint(0, 300)
        s = {"id": i + 1, "startedAt": t, "endedAt": t + active * 1000 + rnd.randint(0, 600_000), "activeSec": active,
             "completed": completed, "planJson": json.dumps(plan, separators=(",", ":")),
             "doneJson": json.dumps(done, separators=(",", ":")), "rpe": None, "rounds": None, "forTimes": None}
        if era == 3:
            s["rpe"] = rnd.choice([None, 5, 6, 7, 8, 9])
            if fmt == "AMRAP":
                s["rounds"] = ",".join(str(rnd.randint(3, 8)) for _ in range(nblocks))
            if fmt == "FOR_TIME":
                s["forTimes"] = ",".join(str(rnd.choice([rnd.randint(200, 600), -rnd.randint(3, 12)])) for _ in range(nblocks))
        sessions.append(s)
        for e in done:
            src = next(x for x in exercises if x["id"] == e["id"])
            src["lastDone"] = s["endedAt"]

    last_plan = json.loads(sessions[-1]["planJson"])
    favorites = [{"id": k + 1, "name": n, "createdAt": START + (k + 5) * 7 * DAY, "planJson": sessions[-1 - 3 * k]["planJson"]}
                 for k, n in enumerate(["Sangles du lundi", "Full body 30 min", "Circuit élastique"])]
    settings = settings_v3({"STRAPS": 50, "BAND": 30, "PULLUP_BAR": 20}, "CIRCUIT") | {
        "totalMinutes": 40, "effortSec": 45, "transitionSec": 20, "pauseSec": 75, "circuitMode": "ALTERNATE",
        "exerciseChoice": "RANDOM", "forceEnabled": False, "cooldown": "ON", "zones": ["UPPER", "CORE", "FULL", "LOWER"]}
    day = settings | {"split": {"BODYWEIGHT": 100}, "totalMinutes": 30}
    prefs = {"voiceEnabled": True, "voiceVolume": 0.8, "voiceRate": 1.2, "voiceName": "en-gb-x-gbd-local", "theme": "DARK",
             "beeps": False, "vibrations": False, "ducking": "PAUSE", "weeklyGoal": 4, "language": "en",
             "dayPresets": {"1": day, "4": day | {"totalMinutes": 50}},
             "program": {"enabled": True, "weeks": 6, "startDay": 20760, "advance": "CALENDAR_REPEAT", "manualWeek": 1, "progression": True}}
    backup = {"app": "BlockT", "version": 5, "exportedAt": sessions[-1]["endedAt"] + DAY, "exercises": exercises,
              "sessions": sessions, "favorites": favorites, "settings": settings, "prefs": prefs}
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(backup, f, ensure_ascii=False, indent=1)
        f.write("\n")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
