-- The website's players, who have no account. The id is made up for one finished
-- game, so a retry isn't counted twice and nothing links a player's games.
create table public.daily_guest_results (
  date date not null,
  game public.daily_game not null,
  id uuid not null,
  score int not null,
  solved boolean not null,
  created_at timestamptz not null default now(),
  primary key (date, game, id),
  foreign key (date, game) references public.daily_puzzles (date, game)
);

alter table public.daily_guest_results enable row level security;

create function public.check_daily_day(day date)
returns void
language plpgsql
stable
set search_path = ''
as $$
begin
  -- A day either side of UTC covers every time zone's today, and nothing older.
  if day is null or day not between public.utc_today() - 1 and public.utc_today() + 1 then
    raise exception 'Only today''s puzzle can be submitted' using errcode = '22023';
  end if;
end;
$$;

create function public.grade_daily_result(
  day date,
  game public.daily_game,
  guesses jsonb,
  hints_used int,
  graph_version text
)
returns public.daily_score
language plpgsql
stable
set search_path = ''
as $$
declare
  puzzle jsonb;
  result public.daily_score;
begin
  perform from public.daily_games g where g.game = grade_daily_result.game;
  if not found then
    raise exception '% is not playable yet', grade_daily_result.game using errcode = '22023';
  end if;

  select p.payload into puzzle
  from public.daily_puzzles p
  where p.date = day and p.game = grade_daily_result.game;
  if not found then
    raise exception 'No % puzzle on %', grade_daily_result.game, day using errcode = 'P0002';
  end if;

  result := public.score_daily(grade_daily_result.game, puzzle, guesses, hints_used, graph_version);
  if result.score is null or result.solved is null then
    raise exception 'The % scorer returned no score', grade_daily_result.game;
  end if;
  return result;
end;
$$;

create function public.count_daily_result(day date, game public.daily_game, result public.daily_score)
returns void
language plpgsql
set search_path = ''
as $$
declare
  floors int[];
  bucket int;
begin
  select g.bucket_floors into strict floors from public.daily_games g where g.game = count_daily_result.game;
  bucket := case
    when result.solved then (select count(*)::int from unnest(floors) f where f <= result.score)
    else cardinality(floors) + 1
  end;
  if bucket = 0 then
    raise exception 'Score % is below every % bucket', result.score, count_daily_result.game;
  end if;

  insert into public.daily_stats (date, game, histogram)
  values (day, count_daily_result.game, array_fill(0, array[cardinality(floors) + 1]))
  on conflict on constraint daily_stats_pkey do nothing;

  update public.daily_stats s
  set players = s.players + 1,
      solved = s.solved + result.solved::int,
      histogram[bucket] = coalesce(s.histogram[bucket], 0) + 1
  where s.date = day and s.game = count_daily_result.game;
end;
$$;

create or replace function public.submit_result(
  day date,
  game public.daily_game,
  guesses jsonb,
  hints_used int default 0,
  graph_version text default null
)
returns public.daily_score
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  result public.daily_score;
begin
  if uid is null then
    raise exception 'Not signed in' using errcode = '42501';
  end if;

  perform public.check_daily_day(day);

  select r.score, r.solved into result
  from public.daily_results r
  where r.user_id = uid and r.date = day and r.game = submit_result.game;
  if found then
    return result;
  end if;

  result := public.grade_daily_result(day, submit_result.game, guesses, hints_used, graph_version);

  insert into public.daily_results (user_id, date, game, guesses, hints_used, graph_version, score, solved)
  values (uid, day, submit_result.game, guesses, hints_used, graph_version, result.score, result.solved)
  on conflict on constraint daily_results_pkey do nothing;
  if not found then
    -- A submission from another device got in first.
    select r.score, r.solved into result
    from public.daily_results r
    where r.user_id = uid and r.date = day and r.game = submit_result.game;
    return result;
  end if;

  perform public.count_daily_result(day, submit_result.game, result);
  return result;
end;
$$;

-- Only the website's Worker calls this: it limits how often a visitor can.
create function public.submit_guest_result(
  id uuid,
  day date,
  game public.daily_game,
  guesses jsonb,
  hints_used int default 0,
  graph_version text default null
)
returns table (players int, solved int, histogram int[])
language plpgsql
security definer
set search_path = ''
as $$
declare
  result public.daily_score;
begin
  perform public.check_daily_day(day);
  result := public.grade_daily_result(day, submit_guest_result.game, guesses, hints_used, graph_version);

  insert into public.daily_guest_results (date, game, id, score, solved)
  values (day, submit_guest_result.game, submit_guest_result.id, result.score, result.solved)
  on conflict on constraint daily_guest_results_pkey do nothing;
  if found then
    perform public.count_daily_result(day, submit_guest_result.game, result);
  end if;

  return query select * from public.get_daily_stats(day, submit_guest_result.game);
end;
$$;

grant execute on function public.submit_guest_result(uuid, date, public.daily_game, jsonb, int, text) to service_role;
