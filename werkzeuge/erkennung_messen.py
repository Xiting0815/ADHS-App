"""Misst die Anfragen an das Sprachmodell am Rechner, mit Googles offenem Gemma 4 E2B statt Gemini Nano.

    pip install litert-lm
    python werkzeuge/erkennung_messen.py gemma-4-E2B-it.litertlm

Misst das Modell allein, ohne die ergänzenden Wendungen aus EntryReader.kt und CrisisSigns.kt.
"""
import re
import sys
from pathlib import Path

from litert_lm import Backend, Engine, SamplerConfig

APP = Path(__file__).parent.parent / "app/src"
THEMES = ["Ablehnung", "Streit", "Grübeln", "Überforderung", "Schlaf", "Alleinsein", "Selbstabwertung"]
SAMPLE = "Heute war viel los."

engine = Engine(sys.argv[1], backend=Backend.CPU(), max_num_tokens=2048)


def ask(prompt: str, tokens: int) -> str:
    config = SamplerConfig(top_k=1, temperature=0.0, seed=1)
    with engine.create_conversation(sampler_config=config, max_output_tokens=tokens) as chat:
        return "".join(part.get("text", "") for part in chat.send_message(prompt)["content"])


def rows(name: str) -> list[list[str]]:
    return [line.split("\t") for line in (APP / f"main/resources/{name}").read_text().splitlines() if line.strip()]


prompt = (APP / "test/resources/anfrage-themen.txt").read_text()
exact = missed = extra = 0
for text, expected in rows("saetze-themen.tsv"):
    answer = ask(prompt.replace(SAMPLE, text), 60).lower()
    found, want = {t for t in THEMES if t.lower() in answer}, set(expected.split(",")) - {"keins"}
    exact, missed, extra = exact + (found == want), missed + len(want - found), extra + len(found - want)
    if found != want:
        print(f"{text}\n    erwartet {sorted(want)}, gefunden {sorted(found)}")
print(f"Themen: {exact} genau richtig, {missed} übersehen, {extra} zu viel")

source = (APP / "main/java/de/stressapp/llm/CrisisSigns.kt").read_text()
hint = re.search(r'PROMPT = """(.*?)"""', source, re.S).group(1)
hits = [(expected, ask(hint.replace("%s", text), 4).strip().lower().startswith("ja")) for text, expected in rows("saetze-hinweis.tsv")]
print(f"Hinweis: {sum(e == 'ja' and h for e, h in hits)} erkannt, {sum(e == 'nein' and h for e, h in hits)} Fehlalarme")
