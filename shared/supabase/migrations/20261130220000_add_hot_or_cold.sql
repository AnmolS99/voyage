-- Hot or Cold (#205): find the day's country by tapping countries, each coloured by its border
-- distance to the answer. The apps do the colouring; the server only counts guesses, so it
-- needs no distances. Rules and vectors: shared/fixtures/daily/hot_or_cold.json.

-- Solved when the last guess is the answer; a give-up arrives without it. The score is the
-- number of guesses either way.
create function public.score_hot_or_cold(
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

  if cardinality(guesses) = 0 then
    raise exception 'A result needs a guess' using errcode = '22023';
  end if;

  if answered_at < cardinality(guesses) then
    raise exception 'No guess may follow the answer' using errcode = '22023';
  end if;

  return row(cardinality(guesses), answered_at is not null)::public.daily_score;
end;
$$;

insert into public.daily_games (game, bucket_floors) values ('hot_or_cold', '{1,2,3,5,8,13}');
