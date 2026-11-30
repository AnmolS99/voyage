"""Hot or Cold: one country to find by tapping the globe. Any country can be the answer,
microstate dots included (both apps draw and hit-test them), except Antarctica."""

GAME = "hot_or_cold"

EXCLUDED = {"AQ"}


def pool(world) -> set[str]:
    return set(world.countries) - EXCLUDED


def pick(draw):
    free = sorted(pool(draw.world) - draw.blocked)
    return {"answer": draw.rng.choice(free)} if free else None


def answers(payload: dict) -> set[str]:
    return {payload["answer"]} if isinstance(payload.get("answer"), str) else set()


def validate(payload: dict, world) -> list[str]:
    if set(payload) != {"answer"}:
        return [f"the payload must be exactly {{answer}}, not {sorted(payload)}"]
    if payload["answer"] not in pool(world):
        return [f"{payload['answer']} can't be a Hot or Cold answer"]
    return []
