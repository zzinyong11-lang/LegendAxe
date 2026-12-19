#!/usr/bin/env python3
"""
LegendAxe 리소스팩 생성기.
 - 16x16 픽셀 도끼를 '복셀'(작은 큐브)로 쌓아서 진짜 3D 모델 JSON 으로 변환
 - 색상은 팔레트 텍스처 한 줄에서 가져오는 방식이라 텍스처 파일이 아주 작음
 - 도끼를 더 만들려면 아래 AXES 에 팔레트만 추가하면 됨 (config.yml 의 model 값과 이름 일치!)
사용법:  python3 tools/generate_pack.py     (Pillow 필요: pip install pillow)
"""
import json, os, hashlib, zipfile
from PIL import Image

PACK_FORMAT = 46   # 1.21.4. 서버 버전이 다르면 이 숫자를 바꾸세요.
NS = "legendaxe"

# 위쪽 줄이 도끼 머리, 아래쪽이 손잡이 끝. 글자 = 팔레트 키
GRID = [
    "..........DDD...",
    ".........DBbbDD.",
    "........DBbBBEED",
    "........DBBBBEEE",
    ".........DBBGBEE",
    "..........HhBEE.",
    ".........HhDDE..",
    "........Hh......",
    ".......Hh.......",
    "......Hh........",
    ".....Hh.........",
    "....WW..........",
    "...WW...........",
    "..Hh............",
    ".Hh.............",
    "DD..............",
]

# 글자별 두께(z 범위, 가운데=8). 머리는 두껍게, 날은 얇게, 보석은 튀어나오게.
DEPTH = {
    "H": (7.25, 8.75), "h": (7.25, 8.75),
    "W": (7.0, 9.0),
    "D": (6.5, 9.5),
    "B": (6.5, 9.5), "b": (6.5, 9.5),
    "E": (7.25, 8.75),
    "G": (6.0, 10.0),
}
ORDER = ["D", "B", "b", "E", "H", "h", "W", "G"]   # 팔레트 픽셀 순서 (x=0..7)

def rgb(h): h = h.lstrip("#"); return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

AXES = {
    "inferno_axe": dict(D="#2a1a1a", B="#c2371c", b="#ff7a2f", E="#ffd36b",
                        H="#4a2c17", h="#6b4226", W="#8a1c1c", G="#ffe44d"),
    "frost_axe":   dict(D="#1b2a3d", B="#5aa9d6", b="#a8e1ff", E="#f0fbff",
                        H="#3b3f4a", h="#565c6b", W="#2d6f9a", G="#7df9ff"),
    "thunder_axe": dict(D="#1c1530", B="#6a3fc9", b="#9a73f0", E="#fff27a",
                        H="#2b2b33", h="#43434f", W="#e6c200", G="#fff7a8"),
}

DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [1.0, 1.0, 1.0]},
    "thirdperson_lefthand":  {"rotation": [0, 90, -55], "translation": [0, 4, 0.5], "scale": [1.0, 1.0, 1.0]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.85, 0.85, 0.85]},
    "firstperson_lefthand":  {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.85, 0.85, 0.85]},
    "gui":    {"rotation": [20, -30, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed":  {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
}

def build_model(axe_id):
    elements = []
    for row, line in enumerate(GRID):
        for col, ch in enumerate(line):
            if ch == ".":
                continue
            z0, z1 = DEPTH[ch]
            k = ORDER.index(ch)
            y0 = 15 - row
            uv = {"uv": [k, 0, k + 1, 1], "texture": "#0"}
            elements.append({
                "from": [col, y0, z0], "to": [col + 1, y0 + 1, z1],
                "faces": {f: dict(uv) for f in ("north", "south", "east", "west", "up", "down")},
            })
    return {
        "parent": "minecraft:item/handheld",
        "gui_light": "side",
        "textures": {"0": f"{NS}:item/{axe_id}", "particle": f"{NS}:item/{axe_id}"},
        "elements": elements,
        "display": DISPLAY,
    }

def main():
    root = os.path.join(os.path.dirname(__file__), "..", "resourcepack")
    root = os.path.abspath(root)
    base = os.path.join(root, "assets", NS)
    for d in ("items", "models/item", "textures/item"):
        os.makedirs(os.path.join(base, d), exist_ok=True)

    with open(os.path.join(root, "pack.mcmeta"), "w", encoding="utf-8") as f:
        json.dump({"pack": {"pack_format": PACK_FORMAT, "description": "LegendAxe 3D Axes"}}, f, ensure_ascii=False, indent=2)

    for axe_id, pal in AXES.items():
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for i, ch in enumerate(ORDER):
            img.putpixel((i, 0), rgb(pal[ch]) + (255,))
        img.save(os.path.join(base, "textures", "item", f"{axe_id}.png"))

        with open(os.path.join(base, "models", "item", f"{axe_id}.json"), "w") as f:
            json.dump(build_model(axe_id), f, indent=1)
        with open(os.path.join(base, "items", f"{axe_id}.json"), "w") as f:
            json.dump({"model": {"type": "minecraft:model", "model": f"{NS}:item/{axe_id}"}}, f, indent=1)

    # 미리보기(정면 2D) - 실제 게임에선 입체로 보여요
    scale = 12
    sheet = Image.new("RGBA", (16 * scale * len(AXES) + 16 * (len(AXES) + 1), 16 * scale + 32), (34, 34, 40, 255))
    for n, (axe_id, pal) in enumerate(AXES.items()):
        ox = 16 + n * (16 * scale + 16)
        for row, line in enumerate(GRID):
            for col, ch in enumerate(line):
                if ch == ".": continue
                for dy in range(scale):
                    for dx in range(scale):
                        sheet.putpixel((ox + col * scale + dx, 16 + row * scale + dy), rgb(pal[ch]) + (255,))
    sheet.save(os.path.join(root, "..", "preview_front.png"))

    # zip + sha1
    out_zip = os.path.abspath(os.path.join(root, "..", "LegendAxe-ResourcePack.zip"))
    with zipfile.ZipFile(out_zip, "w", zipfile.ZIP_DEFLATED) as z:
        for folder, _, files in os.walk(root):
            for fn in files:
                full = os.path.join(folder, fn)
                z.write(full, os.path.relpath(full, root))
    sha1 = hashlib.sha1(open(out_zip, "rb").read()).hexdigest()
    print("ZIP :", out_zip)
    print("SHA1:", sha1)

if __name__ == "__main__":
    main()
