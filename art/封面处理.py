from PIL import Image
import shutil

src = r"C:\Users\无花果\Downloads\模组封面.png"
art = r"C:\Users\无花果\Doubao\chats\2026-12-19\new-chat\psyche\art"
res = r"C:\Users\无花果\Doubao\chats\2026-12-19\new-chat\psyche\src\main\resources\assets\psyche\icon.png"

# 原图原样（白底不透明），整数 8 倍放大到 256x256，保持像素硬边
im = Image.open(src).convert("RGB")
big = im.resize((im.width * 8, im.height * 8), Image.NEAREST)
big.save(art + r"\icon\icon_256.png")
big.save(art + r"\预览_封面_256_白底.png")
shutil.copyfile(art + r"\icon\icon_256.png", res)
print("256x256 ->", art + r"\icon\icon_256.png")
print("installed ->", res, big.mode, big.size)
