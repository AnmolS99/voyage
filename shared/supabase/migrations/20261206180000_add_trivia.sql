-- Trivia (#204): a daily question answered with a country or one capital, in up to 5 guesses.
-- Rules and vectors: shared/fixtures/daily/trivia.json.

-- The guesses as text, in order. Raises unless they are distinct, non-blank strings. Trivia's
-- capital guesses are names, so only the other games narrow them to ISO codes.
create function public.daily_guess_texts(guesses jsonb)
returns text[]
language plpgsql
immutable
set search_path = ''
as $$
declare
  texts text[];
begin
  if jsonb_typeof(guesses) is distinct from 'array' then
    raise exception 'Guesses must be an array' using errcode = '22023';
  end if;

  if exists (
    select from jsonb_array_elements(guesses) g
    where jsonb_typeof(g) <> 'string' or btrim(g #>> '{}') = ''
  ) then
    raise exception 'Guesses must be text' using errcode = '22023';
  end if;

  select coalesce(array_agg(g order by i), '{}') into texts
  from jsonb_array_elements_text(guesses) with ordinality as t(g, i);

  if (select count(distinct t) from unnest(texts) t) <> cardinality(texts) then
    raise exception 'Guesses must not repeat' using errcode = '22023';
  end if;

  return texts;
end;
$$;

create or replace function public.daily_guess_codes(guesses jsonb)
returns text[]
language plpgsql
immutable
set search_path = ''
as $$
begin
  if jsonb_typeof(guesses) = 'array' and exists (
    select from jsonb_array_elements(guesses) g
    where jsonb_typeof(g) <> 'string' or g #>> '{}' !~ '^[A-Z]{2}$'
  ) then
    raise exception 'Guesses must be ISO codes' using errcode = '22023';
  end if;

  return public.daily_guess_texts(guesses);
end;
$$;

create or replace function public.score_daily(
  game public.daily_game,
  puzzle jsonb,
  guesses jsonb,
  hints_used int,
  graph_version text
)
returns public.daily_score
language plpgsql
stable
set search_path = ''
as $$
begin
  if hints_used is null or hints_used < 0 then
    raise exception 'hints_used must not be negative' using errcode = '22023';
  end if;

  if game = 'shortest_route' then
    return public.score_shortest_route(puzzle, public.daily_guess_codes(guesses), hints_used, graph_version);
  elsif game = 'trivia' then
    return public.score_trivia(puzzle, public.daily_guess_texts(guesses), hints_used, graph_version);
  elsif game = 'hot_or_cold' then
    return public.score_hot_or_cold(puzzle, public.daily_guess_codes(guesses), hints_used, graph_version);
  end if;

  raise exception 'Unknown game %', game;
end;
$$;

-- A country question's answer is an ISO code, a capital question's one capital's name, and
-- only an exact match solves it. hints_used is 1 once the hint was shown, which the apps allow
-- after 2 wrong guesses; it doesn't change the score, the number of guesses.
create function public.score_trivia(
  puzzle jsonb,
  guesses text[],
  hints_used int,
  graph_version text
)
returns public.daily_score
language plpgsql
immutable
set search_path = ''
as $$
declare
  -- The apps' TriviaGame.maxGuesses and hintAfterWrongGuesses.
  max_guesses constant int := 5;
  hint_after constant int := 2;
  answer text := puzzle ->> 'answer';
  answer_type text := puzzle ->> 'answer_type';
  played int := cardinality(guesses);
  answered_at int := array_position(guesses, answer);
begin
  if answer is null or answer_type is null or answer_type not in ('country', 'capital') then
    raise exception 'The puzzle has no answer' using errcode = '22023';
  end if;

  if played = 0 then
    raise exception 'A result needs a guess' using errcode = '22023';
  end if;

  if played > max_guesses then
    raise exception 'Trivia allows % guesses', max_guesses using errcode = '22023';
  end if;

  if answer_type = 'country' and exists (select from unnest(guesses) g where g !~ '^[A-Z]{2}$') then
    raise exception 'Guesses must be ISO codes' using errcode = '22023';
  end if;

  if answered_at < played then
    raise exception 'No guess may follow the answer' using errcode = '22023';
  end if;

  if answered_at is null and played < max_guesses then
    raise exception 'An unsolved game uses every guess' using errcode = '22023';
  end if;

  if hints_used not in (0, 1) then
    raise exception 'Unknown hints' using errcode = '22023';
  end if;

  if hints_used = 1 and coalesce(answered_at - 1, played) < hint_after then
    raise exception 'The hint opens after % wrong guesses', hint_after using errcode = '22023';
  end if;

  return row(played, answered_at is not null)::public.daily_score;
end;
$$;

insert into public.daily_games (game, bucket_floors) values ('trivia', '{1,2,3,4,5}');
