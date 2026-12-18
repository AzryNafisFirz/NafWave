"""Buat assets/i18n/<kode>.json dari en.json. Dijalankan saat build; gagal bila ada bahasa yang tidak lengkap."""
import json, pathlib, re, sys, time, urllib.parse, urllib.request

CODES = ("ms jw su es fr de it pt nl ru uk pl cs ro hu el tr ar iw fa hi bn ta te th vi tl ko ja zh-CN zh-TW "
         "sv no da fi is bg hr sr sk sl lt lv et kk uz ka hy az ur si my km lo sw af ca eu").split()
OUT = pathlib.Path("app/src/main/assets/i18n")
SLOT = re.compile(r"\{[ns]\}")


def google(text, to):
    data = urllib.parse.urlencode({"q": text}).encode()
    url = f"https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl={to}&dt=t"
    for attempt in range(6):
        try:
            with urllib.request.urlopen(url, data, timeout=30) as r:
                return "".join(s[0] or "" for s in json.load(r)[0])
        except Exception as e:
            err = e
            time.sleep(5 * (attempt + 1))
    raise RuntimeError(f"{to}: {err}")


def protect(s):
    i = -1
    def num(_):
        nonlocal i
        i += 1
        return "{%d}" % i
    return SLOT.sub(num, s).replace("\n", " [[N]] ")


def restore(s):
    return re.sub(r" ?\[\[ ?N ?\]\] ?", "\n", s).strip(" ")


def ok(src, out):
    return bool(out.strip()) and sorted(re.findall(r"\{\d\}", src)) == sorted(re.findall(r"\{\d\}", out))


def language(en, code, call=google):
    items = [(k, protect(v)) for k, v in en.items()]
    batches, size = [[]], 0
    for k, v in items:
        if size + len(v) > 2500:
            batches.append([]); size = 0
        batches[-1].append((k, v)); size += len(v) + 1
    result, fallback = {}, 0
    for batch in batches:
        parts = call("\n".join(v for _, v in batch), code).split("\n")
        if len(parts) != len(batch):
            parts = [call(v, code).replace("\n", " ") for _, v in batch]
        for (k, v), p in zip(batch, parts):
            if not ok(v, p):
                p = call(v, code)
            if not ok(v, p):
                p, fallback = v, fallback + 1
            result[k] = restore(p)
    return result, fallback


def main():
    en = json.loads((OUT / "en.json").read_text(encoding="utf-8"))
    for code in CODES:
        f = OUT / f"{code}.json"
        if f.exists() and json.loads(f.read_text(encoding="utf-8")).keys() == en.keys():
            continue
        result, fallback = language(en, code)
        if fallback > len(en) // 20:
            sys.exit(f"{code}: terlalu banyak teks gagal ({fallback})")
        f.write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
        print(f"{code}: {len(result)} teks, {fallback} tetap Inggris", flush=True)


if __name__ == "__main__":
    main()
