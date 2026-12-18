# Raw win chances of the frozen scenario: reference values of WinChanceCalculatorServiceDefaultTests
from datetime import datetime, timezone
import numpy as np
from tune import margin_strict, HALF_LIFE_DAYS, STRENGTH_PRIOR_SD, GOAL_DIFFERENCE_NOISE_SD

# All dates in one Paris summer-time period (2026-03-29 to 2026-10-25), read as UTC instants
SCENARIO = [
    ('S1', '2026-04-01T12:00', 'A', 'B', 10, 4),
    ('S2', '2026-04-01T12:00', 'C', 'D', 10, 8),
    ('S3', '2026-04-03T18:00', 'AC', 'BD', 10, 6),
    ('S4', '2026-04-08T12:30', 'A', 'C', 7, 10),
    ('S5', '2026-04-15T12:00', 'BC', 'AD', 10, -3),
    ('S6', '2026-04-22T09:15', 'E', 'A', 10, 9),
    ('S7', '2026-05-06T12:00', 'AB', 'CE', 10, 5),
    ('S8', '2026-05-06T12:00', 'D', 'B', 10, 7),
    ('S9', '2026-10-15T12:00', 'A', 'B', 10, 2),
    ('S10', '2026-10-16T12:00', 'FA', 'DC', 4, 10),
]
PLAYERS = 'ABCDEF'

day = np.array([datetime.fromisoformat(t).replace(tzinfo=timezone.utc).timestamp() / 86400 for _, t, *_ in SCENARIO])
X = np.zeros((len(SCENARIO), len(PLAYERS)))
for i, (_, _, a, b, _, _) in enumerate(SCENARIO):
    for p in a: X[i, PLAYERS.index(p)] += 1 / len(a)
    for p in b: X[i, PLAYERS.index(p)] -= 1 / len(b)
d = [sa - sb for *_, sa, sb in SCENARIO]

for (name, *_), p in zip(SCENARIO, margin_strict(day, X, d, HALF_LIFE_DAYS, STRENGTH_PRIOR_SD, GOAL_DIFFERENCE_NOISE_SD)):
    print(f'{name} {p:.10f}')
