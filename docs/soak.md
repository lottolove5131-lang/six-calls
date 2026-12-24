# Soak test: 60 matches in a row

One browser, the game and the crowd screen open side by side at 1920 x 1080, 23.2 minutes without a pause. Six ways of playing take turns: always the same lane (three variants), one play after another, random, and a player who reads the board correctly. Every fourth match ends with a call straight into the guards posted by the match before, to exercise the stop count.

Problems found by the checks: **0**

What is checked on every call: the crowd screen shows the same verdict as the game, an extra tap after the choice changes nothing, and the posted guards stand in the lane that was tapped. After every finished match: the crowd's top 10 and the saved scores equal the list the test keeps itself.

## The last player's guards

39 of the finished matches were played against guards posted by the match before. In 12 of them the next player ran into the guards and lost only because of them (a stop). In 10 they took the best lane left and it paid less (a detour). 21 of these results belonged to a player in the top 10; each time the test checked that the right one of the two counts went up by one. When neither had happened, it checked that both stayed the same.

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

When the game disappears mid-match, the crowd screen has to drop the match and return to the top 10. When the crowd screen is reopened mid-match, it has to pick the match up again; it took 39, 55, 48, 17, 16, 17 ms after the page had loaded. Damaged saved scores are skipped: the undamaged rows stay, and new scores are still saved.

## Speed

| Measure | Calls | Middle value | Slowest |
|---|---|---|---|
| Key press until the lane is seen to react | 315 | 8 ms | 407 ms |
| Verdict in the game until the crowd screen shows it | 331 | 3 ms | 94 ms |

Left alone on the result screen, the game went back to the start screen by itself after 9.5 to 10.1 seconds (10 times).

## Memory and timers

Memory in use after a forced clean-up, at the end of a match:

| Match | Minute | Game | Crowd screen |
|---|---|---|---|
| 1 | 0.4 | 3.0 MB | 2.4 MB |
| 10 | 3.8 | 3.3 MB | 2.7 MB |
| 20 | 7.8 | 3.3 MB | 2.7 MB |
| 30 | 11.7 | 3.3 MB | 2.7 MB |
| 40 | 15.7 | 3.3 MB | 2.7 MB |
| 50 | 19.3 | 2.6 MB | 2.8 MB |
| 60 | 23.2 | 3.3 MB | 2.7 MB |

Average of matches 1 to 10: game 3192 KB, crowd 2623 KB. Matches 51 to 60: game 3177 KB, crowd 2780 KB.

| At the end of each match, lowest to highest | Game | Crowd screen |
|---|---|---|
| Repeating timers | 1 to 1 | 0 to 0 |
| One-shot timers waiting | 0 to 0 | 0 to 0 |
| Event listeners | 50 to 50 | 16 to 16 |
| Page elements | 445 to 614 | 270 to 356 |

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
