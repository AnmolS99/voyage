# Writing Trivia questions

Trivia asks one question a day whose answer is a **country** or a **capital**. The
player has 5 guesses and can open a hint after 2 wrong ones. Questions are
written in a chat with Claude, reviewed by hand, and added to
[`shared/data/trivia_questions.yaml`](../shared/data/trivia_questions.yaml), each
with the day it runs. The puzzle generator then gives each day its question.

## Writing a batch

1. Start a chat with something like: *"Let's write Trivia questions for 1–20
   January. Follow docs/TRIVIA_QUESTIONS.md and check each fact on the web."*
2. Claude drafts the batch in the format below, with a source for each fact and
   a note on anything it couldn't confirm.
3. Review the batch: edit, drop or approve each question. Only approved ones go
   into the bank.
4. Check the bank, then commit it:
   ```bash
   python3 scripts/daily_puzzles/trivia.py
   ```

Trivia starts on the first dated question. From then on every day the generator
generates needs a question, so date them without gaps, and write the next batch
before the bank runs out.

## Format

Each entry is the day it runs, then the puzzle payload exactly as the apps get it:

```yaml
- date: 2027-01-01
  question: Which country has the most time zones, counting its overseas territories?
  answer_type: country
  answer: FR
  hint: Its overseas territories span every ocean.
  source: https://en.wikipedia.org/wiki/Time_in_France

- date: 2027-01-02
  question: Which capital is the highest above sea level?
  answer_type: capital
  answer: La Paz
  country: BO
  hint: It sits on the Altiplano, in the Andes.
  source: https://en.wikipedia.org/wiki/List_of_capital_cities_by_elevation
```

- **`date`** is the day the question runs, as `YYYY-MM-DD`. One question per day.
  Keep entries in date order. A question about a day (an anniversary, a national
  day) goes on that day.
- **Country questions:** `answer` is the country's ISO code as in
  `shared/data/world.geojson` (its feature `id`).
- **Capital questions:** `answer` is the capital's name spelled exactly as in
  `world.geojson` (`capital` or an `otherCapitals` name, e.g. `Bogota`, not
  `Bogotá`), and `country` is its country's ISO code. Only that capital counts.
  Burundi, Bolivia, Sri Lanka, Eswatini and South Africa have more than one
  capital, so a question about one of them must make clear which capital it means.

## A good question

Trivia should be **fun**. The best question makes the player think "no way,
really?" when the answer comes, then want to read more about it. A question that
is only hard, or only a lookup, isn't worth a day.

- **Surprising.** Prefer a fact that sounds wrong until you learn it: an odd
  record, a quirk of history or geography, a story behind a name, a border, a
  flag, a food or a festival. Skip what most players already know (largest
  country, most populous) unless the angle on it is new.
- **Has a story.** A question whose answer has background worth reading, since
  the result screen links to the source.
- **Mixes it up.** Vary the topics (nature, history, culture, sport, food,
  language, records) and the regions across a batch, so the week doesn't feel
  like one quiz. Mix easy and hard too.
- **One right answer, true today.** Pin down anything a superlative depends on:
  "by land area", "including overseas territories", "official capital". If
  sources disagree, drop the question.
- **Says what to answer.** Start with "Which country…" or "Which capital…".
- **Gives nothing away.** The question and the hint never name the answer, its
  capital (for a country question), its country (for a capital question), or
  an obvious derivative ("Brazilian", "Parisian").
- **Digits are fine.** Write years and counts as digits: "in 1947", "more than
  7,000 islands".
- **Short.** At most 150 characters, so it fits in a few lines on a phone.
- **Neutral.** Avoid disputed borders and sovereignty, and disasters, wars and
  tragedies.
- **Matches voyage's map.** The answer must be a country the app shows, as the
  app draws it. For example, Crimea is part of Ukraine
  ([DATA.md](DATA.md)), and territories that `world.geojson` lists separately
  are separate answers.
- **British spelling**, like the rest of the app.

## The hint

One sentence of at most about 90 characters that narrows the field without
settling it, e.g. a region, a neighbour, a landmark or a historical detail. The
player can open it only after 2 wrong guesses, so it can be fairly direct.

## The source

An `https://` link to a reputable page that states the fact (an official
statistics office, an encyclopedia, Wikipedia), opened when the question was
written. Once the game is over, solved or not, the result screen shows it as
**Read more**, so pick the page a curious player would enjoy most: the article
about the story behind the fact rather than a bare table. It also lets the
answer be checked if a player disputes it.

## What the tools check

`python3 scripts/daily_puzzles/trivia.py` and the generator refuse a bank where
an entry is missing a field or has an empty one, a date isn't a day or has two
questions, a question is over 150 characters, a source isn't an `https://`
link, an ISO code isn't in `world.geojson`, a capital isn't one of its
country's capitals, or a question appears twice. `trivia.py` also flags gaps
between dates and an answer's country coming back within 60 days, which the
generator refuses too. Whether the facts are true, and fun, is up to the review.

## After a question runs

Use the [Trivia video guide](TRIVIA_VIDEO.md) to turn a past question into a short.
