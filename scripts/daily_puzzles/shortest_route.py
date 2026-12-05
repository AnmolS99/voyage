"""Shortest Route: get from one country to another through neighbouring countries. A pair
qualifies when its shortest route has at least MIN_BETWEEN countries in between, with no upper
limit, so only countries the border graph connects (shared/data/border_crossings.json) appear.
The start's continent rotates: each day takes the continent that has gone longest without one."""

import json
from functools import cache
from pathlib import Path

GAME = "shortest_route"

MIN_BETWEEN = 2
CROSSINGS = Path(__file__).resolve().parents[2] / "shared/data/border_crossings.json"


@cache
def crossings() -> dict[tuple[str, str], int]:
    with CROSSINGS.open() as handle:
        data = json.load(handle)
    codes, found = data["codes"], {}
    for i, row in enumerate(data["rows"]):
        for k, value in enumerate(row):
            if value >= 0:
                found[codes[i], codes[i + 1 + k]] = found[codes[i + 1 + k], codes[i]] = value
    return found


def pairs(world) -> list[tuple[str, str]]:
    return sorted(
        pair
        for pair, value in crossings().items()
        if value > MIN_BETWEEN and all(code in world.countries for code in pair)
    )


def pick(draw):
    free = [(a, b) for a, b in pairs(draw.world) if a not in draw.blocked and b not in draw.blocked]
    if not free:
        return None
    continents = {draw.world.countries[a].continent for a, _ in free}
    last_seen = {continent: -1 for continent in continents}
    for day, payload in enumerate(draw.used):
        start = draw.world.countries.get(payload.get("start"))
        if start and start.continent in last_seen:
            last_seen[start.continent] = day
    oldest = min(last_seen.values())
    continent = draw.rng.choice(sorted(c for c, day in last_seen.items() if day == oldest))
    start, end = draw.rng.choice([pair for pair in free if draw.world.countries[pair[0]].continent == continent])
    return {"start": start, "end": end, "shortest": crossings()[start, end] - 1}


def answers(payload: dict) -> set[str]:
    return {payload[key] for key in ("start", "end") if isinstance(payload.get(key), str)}


def validate(payload: dict, world) -> list[str]:
    """Only the shape: a puzzle stays as written when a later graph changes its route."""
    if set(payload) != {"start", "end", "shortest"}:
        return [f"the payload must be exactly {{start, end, shortest}}, not {sorted(payload)}"]
    start, end, shortest = payload["start"], payload["end"], payload["shortest"]
    if start == end:
        return [f"{start} is both the start and the end"]
    if not isinstance(shortest, int) or shortest < MIN_BETWEEN:
        return [f"a route needs at least {MIN_BETWEEN} countries in between, not {shortest}"]
    return []
