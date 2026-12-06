-- Shortest Route (#206): get from the puzzle's start to its end through neighbouring countries
-- in as few guesses as possible. The payload stores the shortest route's length, so the server
-- never searches for routes: it only checks that the guesses connect the two. Rules and vectors:
-- shared/fixtures/daily/shortest_route.json.

-- Whether `via` plus the two ends hold a chain of neighbours from `a` to `b`.
create function public.route_connects(a text, b text, via text[])
returns boolean
language sql
stable
set search_path = ''
as $$
  with recursive reached(code) as (
    select route_connects.a collate "C"
    union
    select n.b
    from reached r
    join public.country_neighbors n on n.a = r.code
    where n.b = route_connects.b or n.b = any(route_connects.via)
  )
  select exists (select from reached where reached.code = route_connects.b)
$$;

-- hints_used is a bit per hint: 1 the next country's outline, 2 all outlines, 4 initials. The
-- score is 0 for a Perfect, the shortest route with no hints, and otherwise the guesses beyond
-- the shortest route plus one, so hints matter only to a Perfect: +0 with a hint scores 1.
-- A game ends when the guesses connect start and end, or when the budget runs out.
--
-- Installed apps keep the graph they shipped with. An answer made against another graph is
-- scored leniently: a game that ended before its budget can only have ended solved there.
create function public.score_shortest_route(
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
  same_graph boolean := graph_version is null or graph_version = public.country_graph_version();
begin
  if start_code is null or end_code is null or shortest is null then
    raise exception 'The puzzle needs a start, an end and its shortest route' using errcode = '22023';
  end if;
  budget := shortest + spare;

  if hints_used not between 0 and 7 then
    raise exception 'Unknown hints' using errcode = '22023';
  end if;

  if played = 0 then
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

  if same_graph then
    if solved_at < played then
      raise exception 'No guess may follow the finished route' using errcode = '22023';
    end if;
    if solved_at is null and played < budget then
      raise exception 'The guesses don''t reach the end' using errcode = '22023';
    end if;
  end if;

  extra := greatest(played - shortest, 0);
  return row(
    case when extra = 0 and hints_used = 0 then 0 else extra + 1 end,
    solved_at is not null or (not same_graph and played < budget)
  )::public.daily_score;
end;
$$;

insert into public.daily_games (game, bucket_floors) values ('shortest_route', '{0,1,2,3,4,5,6}');
