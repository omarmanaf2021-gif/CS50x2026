-- القسم الثاني: المدن والجيوش بين الأقارب.
-- لا وصول مباشر للجداول: كل شيء عبر دوال تتحقق من مفتاح اللاعب السري.
create extension if not exists pgcrypto with schema extensions;
create schema if not exists game;
revoke all on schema game from public, anon, authenticated;

create table game.clans (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(name) between 2 and 24),
  code text not null unique,
  created_at timestamptz not null default now()
);
create table game.players (
  id uuid primary key default gen_random_uuid(),
  secret_hash bytea not null unique,
  clan_id uuid references game.clans(id) on delete set null,
  name text not null check (char_length(name) between 2 and 18),
  city_name text not null check (char_length(city_name) between 2 and 22),
  gold integer not null default 1200 check (gold >= 0),
  -- المباني
  hq smallint not null default 1, mine smallint not null default 1, wall smallint not null default 1,
  turret smallint not null default 1, sam smallint not null default 0,
  barracks smallint not null default 1, factory smallint not null default 0, airbase smallint not null default 0,
  -- الجيش
  soldiers integer not null default 8 check (soldiers >= 0), tanks integer not null default 1 check (tanks >= 0),
  drones integer not null default 0 check (drones >= 0), jets integer not null default 0 check (jets >= 0),
  trophies integer not null default 100 check (trophies >= 0),
  shield_until timestamptz not null default now(),
  mined_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  seen_at timestamptz not null default now()
);
create index players_clan_idx on game.players (clan_id);
create table game.battles (
  id uuid primary key default gen_random_uuid(),
  attacker_id uuid not null references game.players(id) on delete cascade,
  defender_id uuid not null references game.players(id) on delete cascade,
  clan_id uuid references game.clans(id) on delete cascade,
  sent jsonb not null,
  started_at timestamptz not null default now(),
  finished_at timestamptz,
  stars smallint check (stars between 0 and 3),
  destroyed smallint check (destroyed between 0 and 100),
  loot integer, trophies integer
);
create index battles_att_idx on game.battles (attacker_id, started_at desc);
create index battles_def_idx on game.battles (defender_id, started_at desc);
create index battles_clan_idx on game.battles (clan_id, finished_at desc);
alter table game.clans enable row level security;
alter table game.players enable row level security;
alter table game.battles enable row level security;

-- ===== دوال داخلية =====
create function game.auth(p_secret text) returns game.players
language plpgsql security definer set search_path = '' as $$
declare p game.players; g integer;
begin
  if p_secret is null or char_length(p_secret) < 32 then raise exception 'AUTH'; end if;
  select * into p from game.players where secret_hash = extensions.digest(p_secret, 'sha256') for update;
  if not found then raise exception 'AUTH'; end if;
  -- إنتاج المنجم: حتى 12 ساعة متراكمة
  g := floor(least(extract(epoch from now() - p.mined_at), 43200) / 3600.0 * (60 + p.mine * 90));
  if g > 0 then
    update game.players set gold = least(gold + g, 2000000), mined_at = now(), seen_at = now() where id = p.id returning * into p;
  end if;
  return p;
end $$;

create function game.cost(kind text, lvl integer) returns integer
language sql immutable set search_path = '' as $$
  select case kind
    when 'hq' then round(600 * power(2.0, lvl - 1)) when 'mine' then round(250 * power(1.7, lvl - 1))
    when 'wall' then round(200 * power(1.65, lvl - 1)) when 'turret' then round(300 * power(1.7, lvl - 1))
    when 'sam' then round(500 * power(1.75, lvl)) when 'barracks' then round(250 * power(1.6, lvl - 1))
    when 'factory' then round(700 * power(1.75, lvl)) when 'airbase' then round(1100 * power(1.8, lvl))
    when 'soldiers' then 40 when 'tanks' then 260 when 'drones' then 170 when 'jets' then 600 end::integer
$$;

create function game.view(p game.players, me boolean) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object('id', p.id, 'name', p.name, 'city', p.city_name, 'trophies', p.trophies,
    'b', jsonb_build_object('hq', p.hq, 'mine', p.mine, 'wall', p.wall, 'turret', p.turret, 'sam', p.sam, 'barracks', p.barracks, 'factory', p.factory, 'airbase', p.airbase),
    'a', jsonb_build_object('soldiers', p.soldiers, 'tanks', p.tanks, 'drones', p.drones, 'jets', p.jets),
    'shield', greatest(0, extract(epoch from p.shield_until - now()))::integer)
    || case when me then jsonb_build_object('gold', p.gold, 'rate', 60 + p.mine * 90) else '{}'::jsonb end
$$;

-- ===== واجهة اللعبة =====
create function public.war_join(p_secret text, p_name text, p_city text, p_code text default null, p_clan text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare c game.clans; p game.players; h bytea; k text;
begin
  if p_secret is null or char_length(p_secret) < 32 or char_length(p_secret) > 128 then raise exception 'AUTH'; end if;
  h := extensions.digest(p_secret, 'sha256');
  p_name := btrim(regexp_replace(coalesce(p_name, ''), '[[:cntrl:]<>]', '', 'g')); p_city := btrim(regexp_replace(coalesce(p_city, ''), '[[:cntrl:]<>]', '', 'g'));
  if char_length(p_name) not between 2 and 18 or char_length(p_city) not between 2 and 22 then raise exception 'NAME'; end if;
  if p_code is not null and btrim(p_code) <> '' then
    select * into c from game.clans where code = upper(btrim(p_code)); if not found then raise exception 'CODE'; end if;
  else
    p_clan := btrim(regexp_replace(coalesce(p_clan, ''), '[[:cntrl:]<>]', '', 'g')); if char_length(p_clan) not between 2 and 24 then raise exception 'NAME'; end if;
    loop
      select string_agg(substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + get_byte(b, i) % 31, 1), '') into k from (select extensions.gen_random_bytes(8) b) r, generate_series(0, 7) i;
      begin insert into game.clans (name, code) values (p_clan, k) returning * into c; exit; exception when unique_violation then null; end;
    end loop;
  end if;
  if (select count(*) from game.players where clan_id = c.id) >= 40 then raise exception 'FULL'; end if;
  insert into game.players (secret_hash, clan_id, name, city_name) values (h, c.id, p_name, p_city)
    on conflict (secret_hash) do update set clan_id = excluded.clan_id, name = excluded.name, city_name = excluded.city_name returning * into p;
  return public.war_state(p_secret);
end $$;

create function public.war_peek(p_code text) returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object('clan', c.name, 'members', (select count(*) from game.players where clan_id = c.id)) from game.clans c where c.code = upper(btrim(p_code))
$$;

create function public.war_state(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p game.players;
begin
  p := game.auth(p_secret);
  return jsonb_build_object('me', game.view(p, true),
    'clan', (select jsonb_build_object('name', c.name, 'code', c.code) from game.clans c where c.id = p.clan_id),
    'members', coalesce((select jsonb_agg(game.view(q, false) order by q.trophies desc) from game.players q where q.clan_id = p.clan_id and q.id <> p.id), '[]'::jsonb),
    'log', coalesce((select jsonb_agg(x) from (select jsonb_build_object('att', a.name, 'def', d.name, 'mine', b.attacker_id = p.id, 'onme', b.defender_id = p.id, 'stars', b.stars, 'pct', b.destroyed, 'loot', b.loot, 'at', b.finished_at) x
        from game.battles b join game.players a on a.id = b.attacker_id join game.players d on d.id = b.defender_id
        where b.clan_id = p.clan_id and b.finished_at is not null order by b.finished_at desc limit 20) t), '[]'::jsonb));
end $$;

create function public.war_build(p_secret text, p_kind text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p game.players; l integer; c integer; cap integer;
begin
  p := game.auth(p_secret);
  if p_kind not in ('hq','mine','wall','turret','sam','barracks','factory','airbase') then raise exception 'KIND'; end if;
  l := (to_jsonb(p) ->> p_kind)::integer; cap := case when p_kind = 'hq' then 10 else p.hq + 1 end;
  if l >= least(cap, 10) then raise exception 'MAX'; end if;
  c := game.cost(p_kind, l); if p.gold < c then raise exception 'GOLD'; end if;
  execute format('update game.players set gold = gold - $1, %1$I = %1$I + 1 where id = $2', p_kind) using c, p.id;
  return public.war_state(p_secret);
end $$;

create function public.war_train(p_secret text, p_kind text, p_n integer) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p game.players; c integer; cap integer; cur integer;
begin
  p := game.auth(p_secret); if p_n is null or p_n not between 1 and 50 then raise exception 'KIND'; end if;
  cap := case p_kind when 'soldiers' then p.barracks * 12 when 'tanks' then p.factory * 4 + 1 when 'drones' then p.factory * 5 when 'jets' then p.airbase * 3 end;
  if cap is null then raise exception 'KIND'; end if;
  cur := (to_jsonb(p) ->> p_kind)::integer; if cur + p_n > cap then raise exception 'CAP'; end if;
  c := game.cost(p_kind, 0) * p_n; if p.gold < c then raise exception 'GOLD'; end if;
  execute format('update game.players set gold = gold - $1, %1$I = %1$I + $2 where id = $3', p_kind) using c, p_n, p.id;
  return public.war_state(p_secret);
end $$;

create function public.war_attack(p_secret text, p_target uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p game.players; t game.players; b uuid;
begin
  p := game.auth(p_secret); select * into t from game.players where id = p_target;
  if not found or t.id = p.id or t.clan_id is distinct from p.clan_id or p.clan_id is null then raise exception 'TARGET'; end if;
  if t.shield_until > now() then raise exception 'SHIELD'; end if;
  if (select count(*) from game.battles where attacker_id = p.id and started_at > now() - interval '1 hour') >= 20 then raise exception 'RATE'; end if;
  insert into game.battles (attacker_id, defender_id, clan_id, sent) values (p.id, t.id, p.clan_id, jsonb_build_object('soldiers', p.soldiers, 'tanks', p.tanks, 'drones', p.drones, 'jets', p.jets)) returning id into b;
  update game.players set shield_until = now() where id = p.id;
  return jsonb_build_object('battle', b, 'target', game.view(t, false), 'army', (select sent from game.battles where id = b));
end $$;

create function public.war_finish(p_secret text, p_battle uuid, p_destroyed integer, p_hq boolean, p_lost jsonb) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p game.players; t game.players; b game.battles; s integer; l integer; tr integer; d integer; f numeric;
begin
  p := game.auth(p_secret);
  select * into b from game.battles where id = p_battle and attacker_id = p.id for update;
  if not found or b.finished_at is not null then raise exception 'BATTLE'; end if;
  if now() - b.started_at < interval '15 seconds' or now() - b.started_at > interval '20 minutes' then raise exception 'BATTLE'; end if;
  select * into t from game.players where id = b.defender_id for update;
  d := least(100, greatest(0, coalesce(p_destroyed, 0)));
  s := (d >= 40)::integer + coalesce(p_hq, false)::integer + (d >= 95)::integer;
  l := floor(t.gold * 0.25 * d / 100.0 * case when s > 0 then 1 else 0.4 end); tr := case when s = 0 then -6 else 5 + s * 6 end;
  f := 1; -- الخسائر لا تتجاوز ما أُرسل
  update game.players set gold = least(gold + l + s * 60, 2000000), trophies = greatest(0, trophies + tr),
    soldiers = greatest(0, soldiers - least((b.sent ->> 'soldiers')::integer, greatest(0, coalesce((p_lost ->> 'soldiers')::integer, 0)))),
    tanks = greatest(0, tanks - least((b.sent ->> 'tanks')::integer, greatest(0, coalesce((p_lost ->> 'tanks')::integer, 0)))),
    drones = greatest(0, drones - least((b.sent ->> 'drones')::integer, greatest(0, coalesce((p_lost ->> 'drones')::integer, 0)))),
    jets = greatest(0, jets - least((b.sent ->> 'jets')::integer, greatest(0, coalesce((p_lost ->> 'jets')::integer, 0)))) where id = p.id;
  update game.players set gold = greatest(0, gold - l), trophies = greatest(0, trophies - tr), shield_until = case when s > 0 then now() + make_interval(hours => 1 + s * 2) else shield_until end where id = t.id;
  update game.battles set finished_at = now(), stars = s, destroyed = d, loot = l, trophies = tr where id = b.id;
  return public.war_state(p_secret) || jsonb_build_object('result', jsonb_build_object('stars', s, 'pct', d, 'loot', l, 'bonus', s * 60, 'trophies', tr));
end $$;

create function public.war_delete_me(p_secret text) returns void
language plpgsql security definer set search_path = '' as $$
declare p game.players; begin p := game.auth(p_secret); delete from game.players where id = p.id; end $$;

revoke execute on all functions in schema game from public, anon, authenticated;
revoke execute on function public.war_join(text,text,text,text,text), public.war_peek(text), public.war_state(text), public.war_build(text,text), public.war_train(text,text,integer), public.war_attack(text,uuid), public.war_finish(text,uuid,integer,boolean,jsonb), public.war_delete_me(text) from public;
grant execute on function public.war_join(text,text,text,text,text), public.war_peek(text), public.war_state(text), public.war_build(text,text), public.war_train(text,text,integer), public.war_attack(text,uuid), public.war_finish(text,uuid,integer,boolean,jsonb), public.war_delete_me(text) to anon, authenticated;
