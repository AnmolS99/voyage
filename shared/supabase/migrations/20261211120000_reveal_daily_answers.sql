-- Reveal answer ends a daily game unsolved before its last guess, even before the first. Hot or
-- Cold already took such a result after a guess; the scorers refused the rest.

-- hints_used 8 is the answer revealed, on top of the hint bits. Without it, an answer made
-- against another graph that ended before the budget still counts as solved.
create or replace function public.score_shortest_route(
  puzzle jsonb,
  guesses text[],
  hints_used int,
  graph_version text
)
returns public.daily_score
language plpgsql
stable
set search_path = ''
as $$
declare
  -- Guesses allowed beyond the shortest route; the apps' ShortestRouteGame.spareGuesses.
  spare constant int := 5;
  start_code text := puzzle ->> 'start';
  end_code text := puzzle ->> 'end';
  shortest int := (puzzle ->> 'shortest')::int;
  budget int;
  played int := cardinality(guesses);
  solved_at int;
  extra int;
  revealed boolean := hints_used & 8 <> 0;
  same_graph boolean := graph_version is null or graph_version = public.country_graph_version();
begin
  if start_code is null or end_code is null or shortest is null then
    raise exception 'The puzzle needs a start, an end and its shortest route' using errcode = '22023';
  end if;
  budget := shortest + spare;

  if hints_used not between 0 and 15 then
    raise exception 'Unknown hints' using errcode = '22023';
  end if;

  if played = 0 and not revealed then
    raise exception 'A result needs a guess' using errcode = '22023';
  end if;

  if played > budget then
    raise exception 'More guesses than the budget' using errcode = '22023';
  end if;

  if start_code = any(guesses) or end_code = any(guesses) then
    raise exception 'The start and end can''t be guessed' using errcode = '22023';
  end if;

  for i in 1..played loop
    if public.route_connects(start_code, end_code, guesses[1:i]) then
      solved_at := i;
      exit;
    end if;
  end loop;

  if revealed and (played = budget or (same_graph and solved_at is not null)) then
    raise exception 'Only an unfinished game can reveal the answer' using errcode = '22023';
  end if;

  if same_graph then
    if solved_at < played then
      raise exception 'No guess may follow the finished route' using errcode = '22023';
    end if;
    if solved_at is null and played < budget and not revealed then
      raise exception 'The guesses don''t reach the end' using errcode = '22023';
    end if;
  end if;

  extra := greatest(played - shortest, 0);
  return row(
    case when extra = 0 and hints_used = 0 then 0 else extra + 1 end,
    not revealed and (solved_at is not null or (not same_graph and played < budget))
  )::public.daily_score;
end;
$$;

-- An unsolved game with guesses left, none included, is one whose answer was revealed.
create or replace function public.score_trivia(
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

  if played > max_guesses then
    raise exception 'Trivia allows % guesses', max_guesses using errcode = '22023';
  end if;

  if answer_type = 'country' and exists (select from unnest(guesses) g where g !~ '^[A-Z]{2}$') then
    raise exception 'Guesses must be ISO codes' using errcode = '22023';
  end if;

  if answered_at < played then
    raise exception 'No guess may follow the answer' using errcode = '22023';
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

-- A give-up may come before any guess.
create or replace function public.score_hot_or_cold(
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
  answer text := puzzle ->> 'answer';
  answered_at int := array_position(guesses, answer);
begin
  if answer is null then
    raise exception 'The puzzle has no answer' using errcode = '22023';
  end if;

  if hints_used <> 0 then
    raise exception 'Hot or Cold has no hints' using errcode = '22023';
  end if;

  if answered_at < cardinality(guesses) then
    raise exception 'No guess may follow the answer' using errcode = '22023';
  end if;

  return row(cardinality(guesses), answered_at is not null)::public.daily_score;
end;
$$;
