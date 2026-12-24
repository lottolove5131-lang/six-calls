# Six Calls

A 90-second shotcalling game for an event booth: pick the lane where your squad will outnumber the rivals when it arrives.

![The crowd screen after a Sprint: one second faster than the backup](docs/screens/crowd-right-call.png)

The player sees numbers. The crowd sees the same call fought out, and then what the other two lanes would have paid:

![A narrow win in the wrong lane](docs/screens/crowd-wrong-lane.png)

## Play it

You need a JDK (17 or newer) and a network connection for the first build.

```
./gradlew jsBrowserDistribution
```

Serve the folder `build/dist/js/productionExecutable` with any static web server and open it. After the first visit it also works with no network. During development, `./gradlew jsBrowserDevelopmentRun` builds and opens it in one step.

| Address | What it is for |
|---|---|
| `/` | The game: touch, mouse or keyboard, phone to 1080p |
| `/?view=board` | Second monitor, for the crowd: the match in progress, and between matches today's top 10 and a call to solve |
| `/?idle=30` | Seconds of inactivity before the result screen gives way to the next player (10 by default) |
| `/?seed=2027` | Always the same match, for demos and bug reports |

Open the game and the crowd screen in two windows of the same browser on the same computer. Scores stay in that browser.

## Rules

1. Tap a lane. You take it if you arrive with **more** players than the rivals have there.
2. Red backup counts if it arrives before you or at the same time.
3. The rivals post one extra guard in the lane you just called.
4. Three plays, one use each: Sprint (arrive 2s sooner), Feint (2 guards leave), Double (points ×2).

There are no dice. The same calls in the same match always give the same result, and the line under the board explains it with numbers that were on the screen.

Keys: `1` `2` `3` call a lane, `Q` `W` `E` choose a play, arrows move between lanes, `Enter` confirms.

## Where to look, by judging criterion

| Criterion | Look at |
|---|---|
| Technological implementation | `Solver.kt` finds the best possible score of every match. `Generator.kt` uses it to throw away matches that reward lazy habits. `Stage.kt` turns each result into a fight in which the figures left standing are the arithmetic. The crowd screen rebuilds everything from one short line (`Feed.kt`), so it can be closed and reopened mid-match. The same rules and tests run on the JVM and in JavaScript. |
| Design | Start, play, result and reset form one loop. Every ending has its own picture, and a win in the wrong lane is not celebrated like the right call. The waiting screen plays a demo of the real game. Lanes turn sideways on wide screens. |
| Potential impact | A queue at a booth: at most 90 seconds per player, a second monitor that gives the queue something to argue about, no accounts, no Wi-Fi. [60 matches in a row](docs/soak.md), with reloads, closed windows and damaged saves. |
| Quality of the idea | It trains a shotcaller's habit, counting who gets there first, instead of aim or reaction time. |
| Presentation | Video to be added. |

### Does reading the board pay off?

`./gradlew balanceReport` plays 5,000 generated matches with simple strategies:

| Strategy | Share of a perfect score |
|---|---|
| Always the lane with the fewest guards | 39% |
| Always the 300 lane | 32% |
| Always the 100 lane | 18% |
| Random taps | 38% |
| Best lane every time, plays never used | 68% |

The match gets harder by design. This is how often two simple ways of reading the board find the best lane:

| Call | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|
| Emptiest lane right now | 100% | 100% | 20% | 21% | 20% | 20% |
| Avoid every lane whose backup could matter | 100% | 87% | 75% | 75% | 31% | 31% |

From the third call on, the emptiest lane is usually a trap, but not always, so the call number gives nothing away.

These numbers describe the generator. They do not show that people enjoy the game; that needs players.

## How JetBrains tools were used

| Tool | What it did |
|---|---|
| IntelliJ IDEA 2026.3.2 | Opened and synced the Gradle project, and ran the tests on both targets from the shared run configurations in `.run/` |
| JetBrains Air (in IntelliJ IDEA, with Claude) | Replaced the end-screen advice. The first version judged players against rounds they had not seen yet; the Air session rewrote it to use only what was on the board, and added two tests |
| Gradle with the Kotlin plugin | Runs every rule test on the JVM and in JavaScript, the balance report and the browser build in one command: [log](docs/jetbrains/03-gradle-tests-and-build.txt) |
| Kotlin Multiplatform | One rules engine for the browser game, the tests and the balance report |

The first version was mostly written with Claude Code outside the IDE, then opened, run and tested in IntelliJ IDEA. The crowd screen and the difficulty curve were written with Claude Code and tested through Gradle.

![An early Air session, 20 tests on two targets, in IntelliJ IDEA](docs/jetbrains/01-air-session-and-40-tests.png)

## Code map

```
src/commonMain   rules, solver, match generator, coach report, fight choreography, crowd feed
src/commonTest   34 tests, run on the JVM and on Node.js
src/jsMain       browser game, crowd screen, leaderboard, sound, result card
src/jvmMain      balance report
e2e              the 60-match soak test
```

## License

Code: MIT, see [LICENSE](LICENSE). Fonts: Barlow, SIL Open Font License, see `src/jsMain/resources/fonts/OFL.txt`. All names, art and sounds are original.
