-- Every user has a display name, chosen when the app sets up the account and checked here:
-- the apps ask display_name_problem() as the player types, the sign-up hook refuses a bad
-- name, and set_display_name() renames. Names are not unique.

-- The LDNOOBW lists, loaded by the *_load_blocked_words.sql migrations
-- (scripts/generate_blocked_words.py), each entry in its blocklist_form().
create table public.blocked_words (
  word text primary key
);

alter table public.blocked_words enable row level security;

-- Lower case, NFKC, common leetspeak undone, and the separators a name may contain
-- removed, so "B.A.D", "b a d" and "8@d" compare alike.
create function public.blocklist_form(value text)
returns text
language sql
immutable
set search_path = ''
as $$
  select regexp_replace(
    translate(lower(normalize(value, nfkc)), '013457@$', 'oieastas'),
    '[[:space:].''_*0-9-]', '', 'g'
  )
$$;

create function public.clean_display_name(name text)
returns text
language sql
immutable
set search_path = ''
as $$ select normalize(btrim(name), nfkc) $$;

-- Why a name can't be used, or null when it can: too_short, too_long, invalid_characters
-- or not_allowed. Letters may be in any script; the \u ranges are the combining marks
-- that ICU doesn't count as letters (Indic, Tibetan, Myanmar and Khmer vowel signs,
-- Hebrew and Arabic vowel points).
create function public.display_name_problem(name text)
returns text
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  cleaned text := public.clean_display_name(name);
  compact text;
begin
  if cleaned is null or char_length(cleaned) < 2 then
    return 'too_short';
  elsif char_length(cleaned) > 20 then
    return 'too_long';
  elsif cleaned !~ '^[[:alpha:][:digit:] .''_̀-֑ͯ-ׇؐ-ًؚ-ٰٟऀ-෿ༀ-࿿က-႟ក-៿-]+$'
    or cleaned ~ '  '
    or cleaned !~ '[[:alpha:]]'
  then
    return 'invalid_characters';
  end if;

  compact := public.blocklist_form(cleaned);

  -- A whole word of the name (or the whole name, spaces removed) matches any entry.
  -- Inside a word, only entries of 6+ characters, or 2+ in a script written without
  -- spaces (Thai, kana, CJK, Hangul), so "Cassandra", "Francesca" and ordinary Chinese
  -- names pass.
  if exists (
    select from public.blocked_words b
    where b.word in (
        select public.blocklist_form(part)
        from regexp_split_to_table(cleaned, '[ .''_-]+') part
      )
      or b.word = compact
      or (
        (
          char_length(b.word) >= 6
          or (b.word ~ '[\u0e00-\u0e7f\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]' and char_length(b.word) >= 2)
        )
        and strpos(compact, b.word) > 0
      )
  ) then
    return 'not_allowed';
  end if;

  return null;
end;
$$;

grant execute on function public.display_name_problem(text) to anon, authenticated;

alter table public.profiles add column display_name text;
update public.profiles set display_name = 'Player';
alter table public.profiles alter column display_name set not null;

-- Users created outside the apps (the dashboard, tests) have no name in their metadata.
create or replace function public.create_profile_for_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id, display_name)
  values (
    new.id,
    coalesce(public.clean_display_name(new.raw_user_meta_data ->> 'display_name'), 'Player')
  );
  return new;
end;
$$;

-- Now also refuses a sign-up without a usable display name, so no account exists
-- without one.
create or replace function public.hook_before_user_created(event jsonb)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  problem text;
begin
  if not coalesce(
    event -> 'user' -> 'app_metadata' ->> 'provider' = 'email'
    and event -> 'user' ->> 'email'
      ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}@device\.voyage\.invalid$',
    false
  ) then
    return jsonb_build_object(
      'error', jsonb_build_object(
        'message', 'Sign-ups are only available in the voyage app.',
        'http_code', 403
      )
    );
  end if;

  problem := public.display_name_problem(event -> 'user' -> 'user_metadata' ->> 'display_name');
  if problem is not null then
    return jsonb_build_object(
      'error', jsonb_build_object(
        'message', 'display_name ' || problem,
        'http_code', 422
      )
    );
  end if;

  return '{}'::jsonb;
end;
$$;

create function public.set_display_name(name text)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  problem text := public.display_name_problem(name);
  cleaned text := public.clean_display_name(name);
begin
  if auth.uid() is null then
    raise exception 'Not signed in' using errcode = '42501';
  end if;
  if problem is not null then
    raise exception 'display_name %', problem using errcode = '22023';
  end if;

  update public.profiles set display_name = cleaned where id = auth.uid();
  return cleaned;
end;
$$;

grant execute on function public.set_display_name(text) to authenticated;
