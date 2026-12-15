-- The website's daily games are played without an account, and their result
-- screen shows how the apps' players did, as the apps' does. The stats are
-- counts only (no user, no guesses), so anyone may read them.

drop policy "Daily stats are readable by signed-in users" on public.daily_stats;

grant select on table public.daily_stats to anon;

create policy "Daily stats are readable by everyone"
  on public.daily_stats for select
  to anon, authenticated
  using (true);

grant execute on function public.get_daily_stats(date, public.daily_game) to anon;
