begin;
select plan(27);

-- Blocked examples are taken from the loaded list, so no word from it is written here.
create function pg_temp.latin_word() returns text language sql as $$
  select word from public.blocked_words where word ~ '^[a-z]{6,9}$' order by word limit 1
$$;
create function pg_temp.short_word() returns text language sql as $$
  select word from public.blocked_words where word ~ '^[a-z]{3,4}$' order by word limit 1
$$;
create function pg_temp.han_word() returns text language sql as $$
  select word from public.blocked_words where word ~ '^[一-鿿]{2,4}$' order by word limit 1
$$;

select ok((select count(*) from public.blocked_words) > 2000, 'the blocklist is loaded');
select table_privs_are('public', 'blocked_words', 'anon', array[]::text[], 'clients cannot read the blocklist');
select table_privs_are('public', 'blocked_words', 'authenticated', array[]::text[]);
select function_privs_are('public', 'display_name_problem', array['text'], 'anon', array['EXECUTE']);
select function_privs_are('public', 'set_display_name', array['text'], 'authenticated', array['EXECUTE']);
select function_privs_are('public', 'set_display_name', array['text'], 'anon', array[]::text[]);

select is_empty(
  $$ select name from (values ('Anna'), ('Cassandra'), ('Hassan'), ('Francesca'), ('José'), ('Ølstad'),
       ('Jean-Luc'), ('O''Brien'), ('Ánh Nguyễn'), ('李雷'), ('王芳'), ('김민준'), ('राहुल'), ('محمد'),
       ('Владимир'), ('สมชาย'), ('Anna 2')) t(name)
     where public.display_name_problem(name) is not null $$,
  'ordinary names in many scripts are fine'
);

select is(public.display_name_problem(null), 'too_short');
select is(public.display_name_problem(' A '), 'too_short', 'length counts after trimming');
select is(public.display_name_problem('Averyveryverylongname'), 'too_long', '21 characters is too long');
select is(public.display_name_problem('Abcdefghijklmnopqrst'), null, '20 characters is fine');
select is(public.display_name_problem('Anna😀'), 'invalid_characters', 'no emoji');
select is(public.display_name_problem('Anna  B'), 'invalid_characters', 'no double spaces');
select is(public.display_name_problem('12345'), 'invalid_characters', 'at least one letter');
select is(public.display_name_problem(E'An\tna'), 'invalid_characters', 'no tabs');

select is(public.display_name_problem(pg_temp.latin_word()), 'not_allowed', 'a blocked word');
select is(public.display_name_problem(upper(pg_temp.latin_word())), 'not_allowed', 'in capitals');
select is(public.display_name_problem(translate(pg_temp.latin_word(), 'oe', '03')), 'not_allowed', 'in leetspeak');
select is(public.display_name_problem(btrim(regexp_replace(pg_temp.latin_word(), '(.)', '\1 ', 'g'))), 'not_allowed',
  'spelled out with spaces');
select is(public.display_name_problem('Xx' || pg_temp.latin_word() || 'x'), 'not_allowed', 'inside a longer word');
select is(public.display_name_problem('Big ' || pg_temp.short_word()), 'not_allowed', 'a short blocked word on its own');
select is(public.display_name_problem('王' || pg_temp.han_word()), 'not_allowed', 'a Chinese entry inside a name');

insert into auth.users (id, email, raw_user_meta_data) values
  ('11111111-1111-4111-8111-111111111111', '11111111-1111-4111-8111-111111111111@device.voyage.invalid',
   '{"display_name": "Anna"}');

set local role authenticated;
set local request.jwt.claims = '{"sub": "11111111-1111-4111-8111-111111111111", "role": "authenticated"}';

select is(public.set_display_name(' Ånne '), 'Ånne', 'renaming returns the cleaned name');
select is((select display_name from public.profiles), 'Ånne', 'and stores it');
select throws_ok($$ select public.set_display_name('A') $$, '22023', 'display_name too_short', 'a bad name is refused');
select throws_ok($$ update public.profiles set display_name = 'Bob' $$, '42501', null,
  'names change only through set_display_name');

set local request.jwt.claims = '{"role": "authenticated"}';
select throws_ok($$ select public.set_display_name('Anna') $$, '42501', 'Not signed in');

select * from finish();
rollback;
