# Six Calls

A 90-second shotcalling game for an event booth: pick the lane where your squad will outnumber the rivals when it arrives.

![A decision on the big-screen layout](docs/screens/play-1920.png)

## Play it

You need a JDK (17 or newer) and a network connection for the first build.

```
./gradlew jsBrowserDistribution
```

Serve the folder `build/dist/js/productionExecutable` with any static web server and open it. After the first visit it also works with no network. During development, `./gradlew jsBrowserDevelopmentRun` builds and opens it in one step.

| Address | What it is for |
|---|---|
| `/` | The game: touch, mouse or keyboard, phone to 1080p |
| `/?view=board` | Second monitor: today's top 10 and the match in progress |
| `/?idle=20` | Seconds of inactivity before the result screen gives way to the next player (45 by default) |
| `/?seed=2027` | Always the same match, for demos and bug reports |

Open the game and the board in two windows of the same browser on the same computer. Scores stay in that browser.

## Rules

1. Tap a lane. You take it if you arrive with **more** players than the rivals have there.
2. Red backup counts if it arrives before you or at the same time.
3. The rivals post one extra guard in the lane you just called.
4. After a lost call you have four players instead of five, for one call.
5. Three plays, one use each: Sprint (arrive 2s sooner), Feint (2 guards leave), Double (points ×2).

There are no dice. The same calls in the same match always give the same result, and the line under the board explains it with numbers that were on the screen.

Keys: `1` `2` `3` call a lane, `Q` `W` `E` choose a play, arrows move between lanes, `Enter` confirms.

## Where to look, by judging criterion

| Criterion | Look at |
|---|---|
| Technological implementation | `Solver.kt` finds the best possible score of every match. `Generator.kt` uses it to throw away matches that reward lazy habits. The same rules and tests run on the JVM and in JavaScript. |
| Design | Start, play, result and reset form one loop. The waiting screen plays a demo of the real game. Lanes turn sideways on wide screens. |
| Potential impact | A queue at a booth: at most 90 seconds per player, scores on a second monitor, no accounts, no Wi-Fi. |
| Quality of the idea | It trains a shotcaller's habit, counting who gets there first, instead of aim or reaction time. |
| Presentation | Video to be added. |

### Does reading the board pay off?

`./gradlew balanceReport` plays 5,000 generated matches with simple strategies:

| Strategy | Share of a perfect score |
|---|---|
| Always the lane with the fewest guards | 46% |
| Always the 300 lane | 33% |
| Always the 100 lane | 20% |
| Random taps | 40% |
| Best lane every time, plays never used | 71% |

These numbers describe the generator. They do not show that people enjoy the game; that needs players.

## How JetBrains tools were used

| Tool | What it did |
|---|---|
| IntelliJ IDEA 2026.3.2 | Opened and synced the Gradle project, and ran the tests on both targets from the shared run configurations in `.run/` |
| JetBrains Air (in IntelliJ IDEA, with Claude) | Replaced the end-screen advice. The first version judged players against rounds they had not seen yet; the Air session rewrote it to use only what was on the board, and added two tests |
| Kotlin Multiplatform | One rules engine for the browser game, the tests and the balance report |

Most of the first version was written with Claude Code outside the IDE, then opened, run and tested in IntelliJ IDEA.

![An Air session with 40 passing tests in IntelliJ IDEA](docs/jetbrains/01-air-session-and-40-tests.png)

## Code map

```
src/commonMain   rules, solver, match generator, coach report
src/commonTest   20 tests, run on the JVM and on Node.js
src/jsMain       browser game, leaderboard, sound, result card
src/jvmMain      balance report
```

## License

Code: MIT, see [LICENSE](LICENSE). Fonts: Barlow, SIL Open Font License, see `src/jsMain/resources/fonts/OFL.txt`. All names, art and sounds are original.
