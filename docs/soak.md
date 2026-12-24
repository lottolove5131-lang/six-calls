# Soak test: 60 matches in a row

One browser, the game and the crowd screen open side by side at 1920 x 1080, 23.1 minutes without a pause. Six ways of playing take turns: always the same lane (three variants), one play after another, random, and a player who reads the board correctly.

Problems found by the checks: **0**

What is checked on every call: the crowd screen shows the same verdict as the game, an extra tap after the choice changes nothing, and the posted guards stand in the lane that was tapped. After every finished match: the crowd's top 10 and the saved scores equal the list the test keeps itself.

## The last player's guards

39 of the finished matches were played against guards posted by the match before. In 20 of them the guards cost the next player points, either because they ran into them or because they had to go around. Whenever the player who posted them was in the top 10, the test checked that their saved "stop" count went up by one after a stop (15 times) and stayed the same otherwise.

## Broken on purpose

| What happened | Times |
|---|---|
| Crowd window shrunk to nothing and restored mid-match | 6 |
| Game window reloaded mid-match | 6 |
| Crowd window closed and reopened mid-match | 6 |
| Both windows frozen for 6 s, as when the computer sleeps | 6 |
| Nobody posted guards before the clock ran out | 7 |
| Clock allowed to run out | 3 |
| Saved scores overwritten with garbage | 1 |
| Network switched off from here to the end | 1 |
| Two damaged rows added to saved scores | 1 |
| Game window closed and reopened mid-match | 1 |

When the game disappears mid-match, the crowd screen has to drop the match and return to the top 10. When the crowd screen is reopened mid-match, it has to pick the match up again; it took 16, 18, 17, 65, 17, 11 ms after the page had loaded. Damaged saved scores are skipped: the undamaged rows stay, and new scores are still saved.

## Speed

| Measure | Calls | Middle value | Slowest |
|---|---|---|---|
| Key press until the lane is seen to react | 315 | 8 ms | 320 ms |
| Verdict in the game until the crowd screen shows it | 331 | 3 ms | 30 ms |

Left alone on the result screen, the game went back to the start screen by itself after 9.5 to 10.1 seconds (10 times).

## Memory and timers

Memory in use after a forced clean-up, at the end of a match:

| Match | Minute | Game | Crowd screen |
|---|---|---|---|
| 1 | 0.4 | 3.1 MB | 2.4 MB |
| 10 | 3.7 | 3.3 MB | 2.7 MB |
| 20 | 7.7 | 3.3 MB | 2.6 MB |
| 30 | 11.6 | 3.3 MB | 2.6 MB |
| 40 | 15.6 | 3.3 MB | 2.8 MB |
| 50 | 19.2 | 2.6 MB | 2.8 MB |
| 60 | 23.1 | 3.3 MB | 2.8 MB |

Average of matches 1 to 10: game 3223 KB, crowd 2604 KB. Matches 51 to 60: game 3186 KB, crowd 2793 KB.

| At the end of each match, lowest to highest | Game | Crowd screen |
|---|---|---|
| Repeating timers | 1 to 1 | 0 to 0 |
| One-shot timers waiting | 0 to 0 | 0 to 0 |
| Event listeners | 50 to 50 | 16 to 16 |
| Page elements | 442 to 600 | 274 to 354 |

## What this does not show

- The browser ran without a visible window on one Windows PC. A booth PC with two real monitors and a touch screen has not been tried.
- Some of the reloads give the page a fresh start, so the longest unbroken stretch of one game page is 9 matches, and of one crowd page 10.
- Sleep was imitated by freezing both pages, not by putting the computer to sleep.
- No people played.

## Run it again

```
npm install playwright
node e2e/soak.mjs build/dist/js/productionExecutable soak-output 60
```
