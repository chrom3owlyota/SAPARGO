"""Export rows added on top of the baseline demo DB as an ordered SQL file for a Liquibase changeset."""
import re
import subprocess
import os
import sys

PSQL = ["psql", "-h", "/tmp/pg", "-p", "5433", "-U", "postgres", "-At", "-v", "ON_ERROR_STOP=1"]
SKIP = {"databasechangelog", "databasechangeloglock", "spring_session", "spring_session_attributes",
        "password_reset_tokens", "roles", "catalog_items", "commission_settings", "promotion_tariffs"}
OUT = sys.argv[1] if len(sys.argv) > 1 else "/home/claude/seed/demo-window.sql"


def q(db, sql):
    return subprocess.run(PSQL + ["-d", db, "-c", sql], capture_output=True, text=True, check=True).stdout


def main():
    tables = [t for t in q("sapargo_demo", "select tablename from pg_tables where schemaname='public' order by 1").split()
              if t not in SKIP]
    pk = {}
    for t in tables:
        cols = q("sapargo_demo", f"""select string_agg(a.attname, ',' order by array_position(i.indkey, a.attnum))
            from pg_index i join pg_attribute a on a.attrelid=i.indrelid and a.attnum = any(i.indkey)
            where i.indrelid='public.{t}'::regclass and i.indisprimary""").strip()
        pk[t] = cols
    # FK dependency order
    deps = {t: set() for t in tables}
    for line in q("sapargo_demo", """select conrelid::regclass::text, confrelid::regclass::text from pg_constraint
                                     where contype='f' and connamespace='public'::regnamespace""").split():
        child, parent = line.split("|")
        child, parent = child.replace("public.", ""), parent.replace("public.", "")
        if child in deps and parent in deps and child != parent:
            deps[child].add(parent)
    order, seen = [], set()

    def visit(t):
        if t in seen:
            return
        seen.add(t)
        for p in sorted(deps[t]):
            visit(p)
        order.append(t)
    for t in tables:
        visit(t)

    q("sapargo_demo", "drop schema if exists delta cascade; create schema delta")
    counts = {}
    for t in order:
        keys = pk[t]
        if not keys:
            print("no pk", t)
            continue
        base = subprocess.run(PSQL + ["-d", os.environ.get("BASE_DB", "sapargo_base"), "-c", f"copy (select {keys} from public.{t}) to stdout"],
                              capture_output=True, text=True, check=True).stdout
        q("sapargo_demo", f"create table delta.{t}_base as select {keys} from public.{t} limit 0")
        subprocess.run(PSQL + ["-d", "sapargo_demo", "-c", f"copy delta.{t}_base from stdin"], input=base, text=True, check=True)
        cols = "p.*"
        if t in ("status_history", "chat_messages"):
            cols = q("sapargo_demo", f"""select string_agg('p.' || column_name, ',' order by ordinal_position)
                from information_schema.columns where table_schema='public' and table_name='{t}' and column_name <> 'id'""").strip()
        q("sapargo_demo", f"create table delta.{t} as select {cols} from public.{t} p where ({keys}) not in (select {keys} from delta.{t}_base)")
        q("sapargo_demo", f"drop table delta.{t}_base")
        counts[t] = int(q("sapargo_demo", f"select count(*) from delta.{t}").strip())
    dump = subprocess.run(["pg_dump", "-h", "/tmp/pg", "-p", "5433", "-U", "postgres", "-d", "sapargo_demo", "--data-only",
                           "--column-inserts", "--rows-per-insert=200", "--schema=delta", "--no-owner"],
                          capture_output=True, text=True, check=True).stdout
    blocks = {}
    for m in re.finditer(r"-- Data for Name: (\w+); Type: TABLE DATA; Schema: delta;.*?\n(.*?)(?=\n--\n-- Data for Name|\Z)", dump, re.S):
        blocks[m.group(1)] = m.group(2)
    with_triggers = q("sapargo_demo", """select distinct event_object_table from information_schema.triggers
                                         where trigger_schema='public'""").split()
    lines = [os.environ.get("HEADER", "-- Demo data for the 15-17.12.2026 show window (#332).") + " Generated through the app API on a local copy.",
             "-- Rows keep their ids, public numbers and status history, so table triggers are off while loading."]
    used = [t for t in order if counts.get(t)]
    for t in used:
        if t in with_triggers:
            lines.append(f"ALTER TABLE {t} DISABLE TRIGGER USER;")
    for t in used:
        if t == "chat_read_states":
            rows = q("sapargo_demo", """select format('INSERT INTO chat_read_states (conversation_id, user_id, last_read_message_id, updated_at) VALUES (%L, %L, %s, %L);',
                       r.conversation_id, r.user_id,
                       coalesce('(SELECT id FROM chat_messages WHERE client_message_id = ' || quote_literal(m.client_message_id) || ')', 'NULL'),
                       r.updated_at) from delta.chat_read_states r left join public.chat_messages m on m.id = r.last_read_message_id""")
            lines.append(f"\n-- {t}: {counts[t]}\n" + rows.strip())
            continue
        body = blocks.get(t, "")
        body = "\n".join(l for l in body.splitlines() if not l.startswith("SET ") and not l.startswith("SELECT pg_catalog") and not l.startswith("\\") and not l.startswith("--"))
        body = body.replace(f"INSERT INTO delta.{t} ", f"INSERT INTO {t} ")
        if t == "user_roles":
            body = re.sub(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})'\)",
                          lambda m: f"('{m.group(1)}', '{m.group(2)}')", body)
        lines.append(f"\n-- {t}: {counts[t]}\n" + body.strip())
    for t in used:
        if t in with_triggers:
            lines.append(f"ALTER TABLE {t} ENABLE TRIGGER USER;")
    sql = "\n".join(lines) + "\n"
    # user_roles: role ids differ between databases, map them by role name
    roles = dict(line.split("|")[::-1] for line in q("sapargo_demo", "select role_name, id from roles").split())
    for rid, name in roles.items():
        sql = sql.replace(f"'{rid}'", f"(SELECT id FROM roles WHERE role_name = '{name}')")
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(sql)
    print({t: c for t, c in counts.items() if c})


if __name__ == "__main__":
    main()
