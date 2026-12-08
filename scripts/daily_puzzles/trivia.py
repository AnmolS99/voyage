"""Trivia: a question answered with a country or with one capital. Questions are written and
reviewed by hand (docs/TRIVIA_QUESTIONS.md) into shared/data/trivia_questions.yaml, each with the
day it runs and the payload as the apps get it. Trivia starts on its first dated question, and
from then on every day generated needs one."""

from __future__ import annotations

import datetime as dt
from functools import cache
from pathlib import Path

GAME = "trivia"

QUESTIONS = Path(__file__).resolve().parents[2] / "shared/data/trivia_questions.yaml"
TEXT_KEYS = ("question", "hint", "source")
MAX_QUESTION_LENGTH = 150


def day_of(entry: dict) -> dt.date | None:
    """YAML reads an unquoted 2026-12-07 as a date, and a quoted one as text."""
    value = entry.get("date")
    if isinstance(value, dt.date):
        return value
    try:
        return dt.date.fromisoformat(value)
    except (TypeError, ValueError):
        return None


@cache
def bank(world) -> dict[dt.date, dict]:
    """The payload for each day, keyed by date."""
    import yaml  # only generating needs the bank, so --check runs without PyYAML

    with QUESTIONS.open() as handle:
        entries = yaml.safe_load(handle) or []
    found, by_day, seen = [], {}, set()
    for number, entry in enumerate(entries, 1):
        if not isinstance(entry, dict):
            found.append(f"question {number}: a question must be a mapping")
            continue
        day = day_of(entry)
        payload = {key: value for key, value in entry.items() if key != "date"}
        where = f"question {number} ({entry.get('date')})"
        found += [f"{where}: {problem}" for problem in validate(payload, world)]
        if day is None:
            found.append(f"{where}: date must be a day like 2026-12-07")
        elif day in by_day:
            found.append(f"{where}: another question already runs on {day}")
        if payload.get("question") in seen:
            found.append(f"{where}: asked twice")
        seen.add(payload.get("question"))
        if day is not None:
            by_day.setdefault(day, payload)
    if found:
        raise SystemExit(f"{QUESTIONS.name}:\n" + "\n".join(found))
    return by_day


def pick(draw):
    payload = bank(draw.world).get(draw.day)
    if payload is None:
        if not draw.used:
            return None
        raise SystemExit(f"{QUESTIONS.name} has no question for {draw.day}")
    if repeated := answers(payload) & draw.blocked:
        raise SystemExit(f"{QUESTIONS.name}: the question for {draw.day} repeats {', '.join(sorted(repeated))} too soon")
    return dict(payload)


def answers(payload: dict) -> set[str]:
    """The country a question gives away: the answer, or the answer capital's country."""
    if not isinstance(payload, dict):
        return set()
    code = payload.get("country") if payload.get("answer_type") == "capital" else payload.get("answer")
    return {code} if isinstance(code, str) else set()


def validate(payload: dict, world) -> list[str]:
    if not isinstance(payload, dict):
        return ["a question must be a mapping"]
    answer_type = payload.get("answer_type")
    keys = {"answer_type", "answer", *TEXT_KEYS} | ({"country"} if answer_type == "capital" else set())
    if set(payload) != keys:
        return [f"the payload must be exactly {sorted(keys)}, not {sorted(payload)}"]
    found = [f"{key} must not be empty" for key in TEXT_KEYS if not isinstance(payload[key], str) or not payload[key].strip()]
    if isinstance(payload["question"], str) and len(payload["question"]) > MAX_QUESTION_LENGTH:
        found.append(f"the question is {len(payload['question'])} characters, over {MAX_QUESTION_LENGTH}")
    if isinstance(payload["source"], str) and not payload["source"].startswith("https://"):
        found.append("source must be an https:// link, which the result screen opens")
    answer = payload["answer"]
    if answer_type == "country":
        if answer not in world.countries:
            found.append(f"{answer} is not a country in world.geojson")
    elif answer_type == "capital":
        country = world.countries.get(payload["country"])
        if country is None:
            found.append(f"{payload['country']} is not a country in world.geojson")
        elif not country.capitals:
            found.append(f"{country.name} has no capital")
        elif answer not in country.capitals:
            found.append(f"{answer} is not a capital of {country.name} ({', '.join(country.capitals)})")
    else:
        found.append(f"answer_type must be country or capital, not {answer_type}")
    return found


if __name__ == "__main__":
    import sys

    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
    from generate_daily_puzzles import NO_REPEAT_DAYS, World

    by_day = bank(World())
    days = sorted(by_day)
    found = []
    for later_index, later in enumerate(days):
        for earlier in days[:later_index]:
            if (later - earlier).days < NO_REPEAT_DAYS and answers(by_day[earlier]) & answers(by_day[later]):
                found.append(f"{later}: repeats the answer of {earlier}, within {NO_REPEAT_DAYS} days")
        if later_index and later != days[later_index - 1] + dt.timedelta(days=1):
            found.append(f"no questions from {days[later_index - 1] + dt.timedelta(days=1)} to {later - dt.timedelta(days=1)}")
    if found:
        raise SystemExit(f"{QUESTIONS.name}:\n" + "\n".join(found))
    span = f", {days[0]} to {days[-1]}" if days else ""
    print(f"{len(days)} questions in {QUESTIONS.name}{span}, all valid")
