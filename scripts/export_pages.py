"""Build a public, read-only Pages demo from a fresh in-memory sample database."""
import os
from pathlib import Path
import shutil
import subprocess
import time
from urllib.request import urlopen

from bs4 import BeautifulSoup

OUT = Path("target/pages")
SITE = os.environ["SITE_URL"].rstrip("/")
REPO = os.environ["REPO_URL"].rstrip("/")
LOCAL = "http://127.0.0.1:18080"
CODES = ["AC-1001", "AC-1002", "AC-1003"]


def fetch(path):
    with urlopen(LOCAL + path, timeout=12) as response:
        return response.read()


def render(code=None):
    path = "/trace/" + code if code else "/"
    html = BeautifulSoup(fetch(path).decode("utf-8"), "html.parser")
    dest = OUT / path.lstrip("/")
    dest.mkdir(parents=True, exist_ok=True)
    actions = html.select_one(".actions")
    actions.clear()
    link = html.new_tag("a", href=REPO, attrs={"class":"button"})
    link.string = "View on GitHub"
    actions.append(link)
    if code:
        assert html.select_one(".sample-label")
        assert html.select_one(".validate strong").get_text(strip=True) == "Hash chain verified"
        html.select_one(".validate a").decompose()
        html.select_one(".validate strong").string = "Sample verified at export"
        html.select_one(".validate div span").string = "Read-only snapshot from the Java application."
        (dest / "qr.png").write_bytes(fetch(path + "/qr.png"))
    else:
        html.select_one(".scan").decompose()
        html.select_one(".example").string = "Read-only demo · Try AC-1001, AC-1002 or AC-1003"
        html.select_one(".intro p").string = "Explore three sample journeys. Run the Java app to register crops, record handoffs and verify new batches."
        html.select_one(".lookup")["action"] = "./"
        script = html.new_tag("script", src="assets/sample.js", defer="")
        html.head.append(script)
    for node in html.select("[src],[href]"):
        attr = "src" if node.has_attr("src") else "href"
        original = node[attr]
        if original.startswith("/"):
            target = original[1:]
            if target.startswith("trace/") and target.split("/")[-1] in CODES:
                target += "/"
            node[attr] = ("../../" if code else "./") + target
    assert not html.select('input[type="hidden"],form[method="post"]')
    assert "jsessionid" not in str(html).lower()
    (dest / "index.html").write_text(str(html), encoding="utf-8")


if __name__ == "__main__":
    if OUT.exists():
        shutil.rmtree(OUT)
    shutil.copytree("src/main/resources/static/assets", OUT / "assets")
    shutil.copyfile("scripts/sample.js", OUT / "assets/sample.js")
    app = subprocess.Popen(["java", "-jar", "target/AgriChain.jar", "--server.port=18080",
        "--server.address=127.0.0.1", "--spring.datasource.url=jdbc:h2:mem:export",
        "--agrichain.samples=true", "--agrichain.admin.email=", "--agrichain.admin.password=",
        "--agrichain.base-url=" + SITE])
    try:
        for attempt in range(90):
            if app.poll() is not None:
                raise RuntimeError("Application failed to start")
            try:
                if b"AC-1003" in fetch("/"):
                    break
            except OSError:
                pass
            time.sleep(1)
        else:
            raise TimeoutError("Samples unavailable")
        render()
        for batch in CODES:
            render(batch)
    finally:
        app.terminate()
        app.wait(timeout=20)
