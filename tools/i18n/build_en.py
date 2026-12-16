import json, pathlib
r = lambda p: pathlib.Path(p).read_text().split("\n")
src = r("app/src/main/assets/ui_strings.txt")
t = {src[i]: v for i, v in enumerate(r("tools/i18n/en.txt")[:300])}
for line in r("tools/i18n/en2.txt"):
    if line:
        n, v = line.split("|", 1); t[src[int(n) - 1]] = v
out = pathlib.Path("app/src/main/assets/i18n"); out.mkdir(parents=True, exist_ok=True)
(out / "en.json").write_text(json.dumps(t, ensure_ascii=False, indent=0))
print(len(t), "entri")
for line in r("tools/i18n/en_extra.txt"):
    if line:
        k, v = (x.replace("\\n", "\n") for x in line.split("|||"))
        t[k] = v
(out / "en.json").write_text(json.dumps(t, ensure_ascii=False, indent=0))
print(len(t), "total")
