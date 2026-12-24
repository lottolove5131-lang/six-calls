# Six Calls

**In Six Calls your last tap is against the next person in line: after six quick decisions of your own, you choose where two guards will stand on theirs.**

It is a 90-second shotcalling game for an event booth. Send your squad of 5 to the lane where it will outnumber the rivals on arrival. A second monitor shows the queue the same call as a fight, and it all runs on one computer with no network.

| The seventh tap | One match later, on the crowd's screen |
|---|---|
| ![Player's screen after the seventh tap: two guards posted on the next player's last call](docs/screens/seventh-tap.png) | ![Crowd's screen: the next player ran into the guards that ACE posted](docs/screens/guards-held.png) |

## Run it

You need a JDK (17 or newer) and Python for the web server; any static server will do. The first build downloads the Kotlin toolchain and needs a network connection. After that, nothing does.

```
./gradlew jsBrowserDistribution
python -m http.server 8080 -d build/dist/js/productionExecutable
```

Then open `http://localhost:8080/`.

### Put the crowd screen on a second monitor

1. Open `http://localhost:8080/?view=board` in a **second window of the same browser** on the same computer.
2. Drag that window to the second monitor and press `F11`.
3. Press `F11` in the player's window too. The two find each other by themselves, in any order. Either one can be closed and reopened during a match.

| Address | What it is for |
|---|---|
| `/` | The game: touch, mouse or keyboard, from a phone to 1080p |
| `/?view=board` | The crowd: the match in progress, and between matches today's top 10 and a call to solve |
| `/?idle=30` | Seconds without a touch before the result screen gives way to the next player (10 by default) |
| `/?seed=2027` | Always the same match, for demos and bug reports |

## Rules

1. Tap a lane. You take it if you arrive with **more** players than the rivals have there. Ties go to red.
2. Red backup counts if it arrives before you or at the same time.
3. Red adds 1 guard in the lane you just called.
4. Three plays, one use each: Sprint (arrive 2s sooner), Feint (2 guards leave), Double (points ×2).
5. After your sixth call you see the next player's last board and post 2 guards in one lane. If your guards cost them points, today's top 10 shows a "stop" next to your initials. It counts whether they ran into the guards or had to take a cheaper lane to go around them. If nobody taps within 8 seconds, no guards are posted and rule 3 applies.

There are no dice in a call. The same calls on the same boards always give the same result, and the line under the board explains it with numbers that were on the screen.

Keys: `1` `2` `3` call a lane, `Q` `W` `E` choose a play, arrows move between lanes, `Enter` confirms.

## Where to look, by judging criterion

Every link goes to an exact line. [A test](src/jvmTest/kotlin/sixcalls/ReadmeTest.kt) fails if the code moves and this table does not.

| Criterion | On screen | In the code |
|---|---|---|
| **Technological Implementation**: skilled use of JetBrains tools, a non-trivial build | The result line always matches the figures left standing | [`fun remaining(state: MatchState)`](src/commonMain/kotlin/sixcalls/Solver.kt#L10) exact best score of a match. [`private fun isFair(`](src/commonMain/kotlin/sixcalls/Generator.kt#L49) throws away boards that reward lazy habits, for every place the guards could stand. [`fun stage(outcome: Outcome, ms: Double)`](src/commonMain/kotlin/sixcalls/Stage.kt#L37) turns a result into a fight. [`fun replay()`](src/commonMain/kotlin/sixcalls/Feed.kt#L37) rebuilds the crowd's picture from one short line. JetBrains tools: [below](#how-jetbrains-tools-were-used) |
| **Design**: a complete, coherent product | Start, six calls, seventh tap, score, clean start. A win in the wrong lane is not celebrated like the best one | [`private fun askForTrap()`](src/jsMain/kotlin/sixcalls/Main.kt#L226) [`enum class Moment`](src/commonMain/kotlin/sixcalls/Moment.kt#L4) [`fun judgement(`](src/commonMain/kotlin/sixcalls/Moment.kt#L105) |
| **Potential Impact**: a real problem for a real audience | A booth queue: at most 90 seconds each, something to argue about while waiting, and a reason to stay after playing | [`fun slowestMatchFitsInNinetySeconds()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L139) [`fun creditStop(`](src/jsMain/kotlin/sixcalls/Store.kt#L53) [60 matches in a row](docs/soak.md) |
| **Quality of the Idea**: creative and novel | The player who leaves plays one move against the player who arrives, with the skill they just practised | [`data class Trap(`](src/commonMain/kotlin/sixcalls/Rules.kt#L30) [`fun trapCost(`](src/commonMain/kotlin/sixcalls/Generator.kt#L100) [`fun whereTheGuardsGoAlwaysMattersAndNeverShutsEverything()`](src/commonTest/kotlin/sixcalls/TrapTest.kt#L41) |
| **Presentation**: the video shows it working end to end | One whole match on both screens, then the next player | [Video script and captions](docs/devpost.md) |

## Event Mini Game checklist

| The category asks for | Where it is | Checked by |
|---|---|---|
| "complete playable loop (start → play → clear ending/score screen)" | [`enum class Phase`](src/commonMain/kotlin/sixcalls/Feed.kt#L3) [`private fun finish()`](src/jsMain/kotlin/sixcalls/Main.kt#L360) | [`fun everyPathReachesTheEndInSixCalls()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L42) |
| "resetting cleanly between players" | [`if (elapsed >= idleMs) attract()`](src/jsMain/kotlin/sixcalls/Main.kt#L136) | [Soak test](docs/soak.md): the screen reset itself every time it was left alone |
| "remaining responsive during sustained use" | one repeating timer, no growing lists | [Soak test](docs/soak.md): 60 matches, memory, timers and response times |
| "ideally under 3 minutes" | [`val LONGEST_MATCH_MS`](src/commonMain/kotlin/sixcalls/Report.kt#L20) | [`fun slowestMatchFitsInNinetySeconds()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L139) |
| "high replayability" | [`fun generateMatch(seed: Int)`](src/commonMain/kotlin/sixcalls/Generator.kt#L40) new boards every match, and the last player's guards | [`fun laterCallsAreMostlyTrapsButNotAlways()`](src/commonTest/kotlin/sixcalls/CurveTest.kt#L30) |
| "simple controls" | [`private fun pick(lane: Int)`](src/jsMain/kotlin/sixcalls/Main.kt#L270) one tap on a lane | [Limits](#limits): not yet watched with real visitors |
| "Showcase a Useful Gamer Skill" | [`val backupInTime get()`](src/commonMain/kotlin/sixcalls/Rules.kt#L62) counting who gets there first | the balance report below |
| "Local Live Leaderboard ... displayed on a separate monitor ... without Wi-Fi" | [`class Board`](src/jsMain/kotlin/sixcalls/Board.kt#L16) [`object Link`](src/jsMain/kotlin/sixcalls/Store.kt#L11) | [Soak test](docs/soak.md): the crowd's top 10 compared after every finished match, network off from match 30 |

## Does reading the board pay off?

`./gradlew balanceReport` plays 5,000 generated matches with simple habits:

| Habit | Share of a perfect score |
|---|---|
| Always the lane with the fewest guards | 37% |
| Always the 300 lane | 32% |
| Always the 100 lane | 19% |
| Random taps | 38% |
| Best lane every time, plays never used | 68% |

The seventh tap asks for the same skill from the other side. How often a habit finds the lane where 2 guards cost the next player most:

| Habit | Finds it |
|---|---|
| The lane you would call yourself | 100% |
| The 300 lane | 53% |
| Any lane at random | 34% |
| The lane with the fewest guards | 21% |

The guards are visible, so the next player can go around them. That still costs points, and the screen says how many. How often guards in the right lane earn a stop:

| The next player | Earns a stop | Ran into them | Went around for less |
|---|---|---|---|
| Finds the best lane left | 100% | 0% | 100% |
| Always calls the 300 lane | 53% | 53% | 0% |
| Taps at random | 67% | 34% | 34% |

And the match gets harder by design. How often two simple ways of reading find the best lane:

| Call | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|
| Emptiest lane right now | 100% | 100% | 18% | 19% | 17% | 21% |
| Avoid every lane whose backup could matter | 100% | 86% | 74% | 74% | 27% | 32% |

These numbers describe the generator. They do not show that people enjoy the game.

## How JetBrains tools were used

| Tool | What it did |
|---|---|
| IntelliJ IDEA 2026.3.2 | Opened and synced the Gradle project, and ran the tests on both targets from the shared run configurations in `.run/` |
| IntelliJ IDEA's command-line formatter | Formatted all 24 Kotlin files to the project's code style: [log](docs/jetbrains/04-idea-formatter.txt). The compiled game was byte-for-byte the same before and after |
| JetBrains Air (in IntelliJ IDEA, with Claude) | Replaced the end-screen advice. The first version judged players against rounds they had not seen yet; the Air session rewrote it to use only what was on the board ([`data class VisibleMiss(`](src/commonMain/kotlin/sixcalls/Report.kt#L51)) and added two tests |
| Kotlin Multiplatform and its Gradle plugin | One rules engine for the browser game, the tests and the balance report. Every rule test runs on the JVM and in JavaScript: [log](docs/jetbrains/03-gradle-tests-and-build.txt) |

The first version was mostly written with Claude Code outside the IDE, then opened, run and tested in IntelliJ IDEA. The crowd screen, the difficulty curve and the seventh tap were written with Claude Code and tested through Gradle.

![An early Air session, 20 tests on two targets, in IntelliJ IDEA](docs/jetbrains/01-air-session-and-40-tests.png)

## Limits

- No visitor has played it at an event yet, so "understood at a glance" is a design goal and not a result.
- The crowd screen has been tested as a second window. It has not been tried on a booth PC with two physical monitors and a touch screen.
- Scores and posted guards stay in one browser on one computer. Reloading the player's window drops the posted guards; the next match then uses the ordinary rule.
- The soak test ran in a browser without a visible window.

## Code map

```
src/commonMain   rules, solver, match generator, coach report, fight choreography, crowd feed
src/commonTest   43 tests, run on the JVM and on Node.js
src/jsMain       browser game, crowd screen, leaderboard, sound, result card
src/jvmMain      balance report
src/jvmTest      checks the line links in this file
e2e              the 60-match soak test
```

## License

Code: MIT, see [LICENSE](LICENSE). Fonts: Barlow, SIL Open Font License, see [OFL.txt](src/jsMain/resources/fonts/OFL.txt). All names, art and sounds are original.
