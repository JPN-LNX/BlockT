"""Génère app/src/main/res/values*/strings.xml à partir des fichiers strings_*.py de ce dossier."""
import glob, os, runpy
here = os.path.dirname(os.path.abspath(__file__))
S = {}
for f in sorted(glob.glob(os.path.join(here, "strings_*.py"))):
    for k, v in runpy.run_path(f)["S"].items():
        assert k not in S, k
        S[k] = v
res = os.path.join(here, "..", "..", "app", "src", "main", "res")
folders = ["values", "values-fr", "values-es", "values-zh-rCN", "values-hi", "values-ar"]
# Textes identiques dans toutes les langues : seulement dans values, marqués non traduisibles.
fixed = {"format_movement_pattern"}

def esc(s):
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s

for i, folder in enumerate(folders):
    os.makedirs(os.path.join(res, folder), exist_ok=True)
    lines = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Généré par tools/i18n/generate.py : ne pas modifier à la main. -->", "<resources>"]
    for k, v in S.items():
        if i > 0 and (k == "app_name" or k in fixed):
            continue
        attrs = ' formatted="false"' if "%" in v[i] and "%1$" not in v[i] and "%%" not in v[i] else ""
        if k in fixed:
            attrs += ' translatable="false"'
        lines.append(f'    <string name="{k}"{attrs}>{esc(v[i])}</string>')
    lines.append("</resources>")
    open(os.path.join(res, folder, "strings.xml"), "w", encoding="utf-8").write("\n".join(lines) + "\n")
print(len(S), "textes")
