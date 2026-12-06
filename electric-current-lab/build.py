import base64, pathlib, re
here = pathlib.Path(__file__).parent
src = (here / "src.html").read_text(encoding="utf-8")
def rep(m):
    data = (here / "img" / (m.group(1) + ".jpg")).read_bytes()
    return "data:image/jpeg;base64," + base64.b64encode(data).decode()
out = re.sub(r"\{\{(\w+)\}\}", rep, src)
(here / "electric_current_lab.html").write_text(out, encoding="utf-8")
print(len(out))
