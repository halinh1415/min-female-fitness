"""Gắn nhãn chấn thương (gối / lưng dưới / tay-vai / cổ tay) cho mọi động tác theo tên + mô tả (31/10/2026).

    python3 tools/injury_tags.py home_data/all_exercise/all_exercise_en.json            # so với nhãn gắn tay, in bài mới
    python3 tools/injury_tags.py <file.json> --kt                                       # in khối Kotlin cho ExerciseTags

Nhãn gắn tay sẵn có trong ExerciseTags (≈200 bài gốc) luôn được giữ; luật chỉ dùng cho bài chưa có nhãn.
"""
import json, re, sys

RULES = {
    "KNEE": r"squat|lunge|step[ -]?up|high step|jump|burpee|wall sit|skater|plie|plié|curtsy|split|pistol|high knee|tuck jump|hop\b|leap|sumo|"
            r"box step|knee drive|sprint|in ?& ?outs?\b",
    "BACK": r"superman|(?<!side )(?<!side-lying )leg raise|(?<!side )leg lift|sit[ -]?up|v[ -]?up|v-hold|flutter kick(?! squat)|(?<!arm )scissor|"
            r"hollow|jackknife|toe touch|russian twist|cobra|hyperextension|back arch|back extension|hip hinge|swimmer|good morning|"
            r"\broll\b|roll[ -]?up|crisscross|seated abs|in ?& ?outs?\b|burpee|hindu|inchworm|one down",
    "ARM_SHOULDER": r"push[ -]?up|plank|dip\b|dips\b|pike|handstand|inchworm|bear crawl|crab|burpee|shoulder tap|wall walk|"
                    r"chest press|press[ -]?up|overhead press|tricep extension|commando|spider(?! lunge)|punch|hook|curl|side bridge|bench dip",
    "WRIST": r"push[ -]?up|(?<!elbow )(?<!knee )plank|mountain climber|bear|crawl|inchworm|burpee|dip\b|dips\b|all fours|quadruped|"
             r"hands on the (floor|ground)|donkey kick|bird dog|fire hydrant|cat cow|cat-cow|crab|shoulder tap|commando|spider|"
             r"table ?top|side bridge|in ?& ?outs?\b",
    "JUMP": r"jump|\bhop\b|hops\b|leap|burpee|jacks\b|skater|star jump|tuck|bound|squat thrust|skipping|butt kick|high stepping",
}
# Không bao giờ tính: giãn cơ, đứng thẳng (trừ khi đã khớp cụm cụ thể ở trên vẫn bị loại cho nhãn tay-vai / cổ tay).
EXCLUDE = {
    "KNEE": r"seated",
    "JUMP": r"modified|seated|step",
    "BACK": r"stretch|side|arm |bottom leg|hip bridge",
    "ARM_SHOULDER": r"stretch|kickback",
    "WRIST": r"stretch|child|standing|kickback|elbow|seated",
}


def load(path):
    d = json.load(open(path, encoding="utf-8"))
    return d if isinstance(d, list) else next(v for v in d.values() if isinstance(v, list))


def tag(ex):
    text = (ex.get("name", "") + " " + ex.get("introduce", "")).lower()
    name = ex.get("name", "").lower()
    out = set()
    for k, rx in RULES.items():
        # Cổ tay / tay-vai: dựa cả mô tả (tư thế chống tay); gối / lưng: chủ yếu theo tên, mô tả dễ nhắc "knees bent".
        src = text if k in ("WRIST", "ARM_SHOULDER") else name
        if re.search(rx, src) and not re.search(EXCLUDE.get(k, r"$^"), name):
            out.add(k)
    return out


def write_kt(exs, hand_ids, path, package):
    """Sinh InjuryTagsAuto.kt: nhãn tự động cho các bài chưa gắn tay + danh sách mọi bài đã xét (TAGGED)."""
    auto = {k: sorted(int(e["id"]) for e in exs if int(e["id"]) not in hand_ids and k in tag(e)) for k in RULES}
    def fmt(ids):
        rows, line = [], []
        for i in ids:
            line.append(str(i))
            if len(line) == 20:
                rows.append(", ".join(line)); line = []
        if line:
            rows.append(", ".join(line))
        return "setOf(\n        " + ",\n        ".join(rows) + "\n    )" if rows else "emptySet<Int>()"
    body = "\n\n".join(f"    val {k}: Set<Int> = {fmt(v)}" for k, v in auto.items())
    tagged = sorted(int(e["id"]) for e in exs)
    open(path, "w", encoding="utf-8").write(f"""package {package}

// SINH TỰ ĐỘNG bởi tools/injury_tags.py (luật theo tên + mô tả động tác, 31/10/2026) – không sửa tay.

/**
 * Nhãn chấn thương cho các động tác chưa được gắn tay trong [ExerciseTags] (bài Discover / thư viện mở rộng).
 * ExerciseTags gộp các tập này vào nhãn gắn tay; [TAGGED] = mọi động tác đã được xét (để màn Preview dám hiện ✓).
 */
internal object InjuryTagsAuto {{
{body}

    val TAGGED: Set<Int> = {fmt(tagged)}
}}
""")
    return auto


def compare(exs, hand):
    for k in RULES:
        h = set(hand[k]); auto = {int(e["id"]) for e in exs if int(e["id"]) in hand["ALL"] and k in tag(e)}
        tp = len(h & auto); print(f"{k:12} hand={len(h):3} auto={len(auto):3} đúng={tp:3} thiếu={len(h - auto):3} thừa={len(auto - h):3}")


def patch_exercise_tags(kt_path):
    """Gộp InjuryTagsAuto vào các tập gắn tay của ExerciseTags (chạy một lần; chạy lại không đổi gì)."""
    s = open(kt_path, encoding="utf-8").read()
    for k in RULES:
        s = re.sub(r"val %s = setOf\(" % k, "val %s = InjuryTagsAuto.%s + setOf(" % (k, k), s, count=1)
    open(kt_path, "w", encoding="utf-8").write(s)


if __name__ == "__main__" and len(sys.argv) > 1:
    exs = load(sys.argv[1])
    print(len(exs), "động tác")
    for k in RULES:
        print(k, sum(1 for e in exs if k in tag(e)))
