# Writes data/load_local.sql from a fetch.mjs file: its matches, players renamed "Player <n>", for the LOCAL database only
import json, sys, uuid
from datetime import datetime, timezone

M = json.load(open(sys.argv[1]))
uid = lambda v: 'NULL' if v is None else f"'{uuid.UUID(v)}'"  # parsed: nothing but a UUID reaches the SQL
players = {}
for m in M:
    for p in (m['a1'], m['a2'], m['b1'], m['b2']):
        if p: players.setdefault(p['id'], len(players) + 1)

lines = ['BEGIN;', 'TRUNCATE players, kicker_matches CASCADE;']
lines += [f"INSERT INTO players (id, firstname, lastname) VALUES ({uid(p)}, 'Player', '{n}');" for p, n in players.items()]
for m in M:
    at = datetime.fromisoformat(m['t']).astimezone(timezone.utc).strftime('%Y-%m-%d %H:%M:%S.%f')
    team = [uid(m[k]['id'] if m[k] else None) for k in ('a1', 'a2', 'b1', 'b2')]
    lines.append('INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at, '
                 'player_one_team_a_id, player_two_team_a_id, player_one_team_b_id, player_two_team_b_id) '
                 f"VALUES ({uid(m['id'])}, {int(m['sa'])}, {int(m['sb'])}, '{at}', {', '.join(team)});")
lines.append('COMMIT;')
open('data/load_local.sql', 'w').write('\n'.join(lines) + '\n')
print('data/load_local.sql:', len(players), 'players,', len(M), 'matches')
