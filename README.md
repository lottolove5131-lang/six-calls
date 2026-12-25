# Six Calls

**In Six Calls your last tap is about another person: after six quick decisions of your own, you see a call that the player before you really made, and you bet on which lane they took.**

Play it now: <https://lottolove5131-lang.github.io/six-calls/> · Crowd screen: <https://lottolove5131-lang.github.io/six-calls/?view=board> (open both in the same browser) · [Demo video, 1 min 24 s](https://youtu.be/-RvQKwIn6t0)

It is a 90-second shotcalling game for an event booth. Send your squad of 5 to the lane where it will outnumber the rivals on arrival. A second monitor shows the queue the same call as a fight, and it all runs on one computer with no network.

| The seventh tap: which lane did ACE pick? | The answer, on the crowd's screen |
|---|---|
| ![Player's screen: one of ACE's calls with the lane hidden, and how often ACE went for the 300 lane, the emptiest lane and the best open lane](docs/screens/seventh-tap.png) | ![Crowd's screen: ACE's real call ran into the two guards](docs/screens/read-answer.png) |

## Run it

The two links above are the whole game. To run it at a booth or change it, you need a JDK (17 or newer) and Python for the web server; any static server will do. The first build downloads the Kotlin toolchain and needs a network connection. After that, nothing does.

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
5. After your sixth call you read the player before you. You see one of their six calls with their lane hidden and the lanes in a new order, and how often they went for the 300 lane, the emptiest lane and the best open lane in their other calls. Tap the lane you think they took: that posts 2 guards there, and their real call plays at once.
6. A right read adds 10 to 50 to your rating: 10, plus a tenth of the points you stopped. The likely lane and the valuable lane are often not the same. A wrong read adds nothing, and today's top 10 counts it for them: "fooled 1".

If nobody has played today, a scripted player stands in, and the screen says so. If the last match holds no call worth asking about, the game asks about the one before it.

There are no dice in a call of your own. The same calls on the same boards always give the same result, and the line under the board explains it with numbers that were on the screen.

Keys: `1` `2` `3` call a lane, `Q` `W` `E` choose a play, arrows move between lanes, `Enter` confirms.

## Where to look, by judging criterion

Every link goes to an exact line. [A test](src/jvmTest/kotlin/sixcalls/ReadmeTest.kt) fails if the code moves and this table does not.

| Criterion | On screen | In the code |
|---|---|---|
| **Technological Implementation**: skilled use of JetBrains tools, a non-trivial build | The result line always matches the figures left standing | [`fun remaining(state: MatchState)`](src/commonMain/kotlin/sixcalls/Solver.kt#L10) exact best score of a match. [`private fun isFair(`](src/commonMain/kotlin/sixcalls/Generator.kt#L43) throws away boards that reward lazy habits. [`fun study(`](src/commonMain/kotlin/sixcalls/Read.kt#L63) picks the call worth asking about. [`fun stage(outcome: Outcome, ms: Double)`](src/commonMain/kotlin/sixcalls/Stage.kt#L37) turns a result into a fight. [`fun replay()`](src/commonMain/kotlin/sixcalls/Feed.kt#L59) rebuilds the crowd's picture from one short line. JetBrains tools: [below](#how-jetbrains-tools-were-used) |
| **Design**: a complete, coherent product | Start, six calls, seventh tap, score, clean start. A win in the wrong lane is not celebrated like the best one | [`private fun askForRead()`](src/jsMain/kotlin/sixcalls/Main.kt#L250) [`enum class Moment`](src/commonMain/kotlin/sixcalls/Moment.kt#L4) [`fun judgement(`](src/commonMain/kotlin/sixcalls/Moment.kt#L66) |
| **Potential Impact**: a real problem for a real audience | A booth queue: at most 90 seconds each, habits to watch while waiting, because you will be asked about them, and a reason to stay after playing | [`fun slowestMatchFitsInNinetySeconds()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L141) [`fun creditFooled(`](src/jsMain/kotlin/sixcalls/Store.kt#L75) [`fun habitsSoFar(`](src/commonMain/kotlin/sixcalls/Read.kt#L120) [60 matches in a row](docs/soak.md) |
| **Quality of the Idea**: creative and novel | The question is about a person, not about the board. The answer is a decision that somebody at the booth really made, and solving the board does not give it to you | [`data class Study(`](src/commonMain/kotlin/sixcalls/Read.kt#L32) [`fun theHiddenCallIsOneTheyReallyMade()`](src/commonTest/kotlin/sixcalls/ReadTest.kt#L17) [`fun knowingThePersonBeatsSolvingTheBoard()`](src/commonTest/kotlin/sixcalls/ReadTest.kt#L63) |
| **Presentation**: the video shows it working end to end | One match on both screens, the read, then the next player reads you | [Video script and captions](docs/devpost.md) |

## Event Mini Game checklist

| The category asks for | Where it is | Checked by |
|---|---|---|
| "complete playable loop (start → play → clear ending/score screen)" | [`enum class Phase`](src/commonMain/kotlin/sixcalls/Feed.kt#L3) [`private fun finish()`](src/jsMain/kotlin/sixcalls/Main.kt#L402) | [`fun everyPathReachesTheEndInSixCalls()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L42) |
| "resetting cleanly between players" | [`if (elapsed >= idleMs) attract()`](src/jsMain/kotlin/sixcalls/Main.kt#L145) | [Soak test](docs/soak.md): the screen reset itself every time it was left alone |
| "remaining responsive during sustained use" | one repeating timer, no growing lists | [Soak test](docs/soak.md): 60 matches, memory, timers and response times |
| "ideally under 3 minutes" | [`val LONGEST_MATCH_MS`](src/commonMain/kotlin/sixcalls/Report.kt#L24) | [`fun slowestMatchFitsInNinetySeconds()`](src/commonTest/kotlin/sixcalls/MatchTest.kt#L141) |
| "high replayability" | [`fun generateMatch(seed: Int)`](src/commonMain/kotlin/sixcalls/Generator.kt#L34) new boards every match, and a different person to read | [`fun laterCallsAreMostlyTrapsButNotAlways()`](src/commonTest/kotlin/sixcalls/CurveTest.kt#L30) |
| "simple controls" | [`private fun pick(lane: Int)`](src/jsMain/kotlin/sixcalls/Main.kt#L306) one tap on a lane | [Limits](#limits): not yet watched with real visitors |
| "Showcase a Useful Gamer Skill" | [`val backupInTime get()`](src/commonMain/kotlin/sixcalls/Rules.kt#L53) counting who gets there first | the balance report below |
| "Local Live Leaderboard ... displayed on a separate monitor ... without Wi-Fi" | [`class Board`](src/jsMain/kotlin/sixcalls/Board.kt#L16) [`object Link`](src/jsMain/kotlin/sixcalls/Store.kt#L14) | [Soak test](docs/soak.md): the crowd's top 10 compared after every finished match, network off from match 30 |

## Does reading the board pay off?

`./gradlew balanceReport` plays 5,000 generated matches with simple habits:

| Habit | Share of a perfect score |
|---|---|
| Always the lane with the fewest guards | 39% |
| Always the 300 lane | 32% |
| Always the 100 lane | 18% |
| Random taps | 38% |
| Best lane every time, plays never used | 68% |

The seventh tap is a different question, and the best answer to the board is not the answer to it. The report asks it about 15,000 matches of scripted players who follow one leaning 70% of the time. How often a way of choosing finds the lane they took:

| Way of choosing | They lean to the 300 lane | to the emptiest | to the best open lane | All |
|---|---|---|---|---|
| The habit with the longest record | 70% | 63% | 55% | 63% |
| Always the 300 lane | 80% | 38% | 33% | 50% |
| Always the emptiest lane | 30% | 76% | 29% | 45% |
| Always the best open lane | 21% | 24% | 70% | 38% |
| Any lane at random | 33% | 33% | 33% | 33% |

The columns of "always" rows add up to more than 100% because in about half of the questions two habits point to the same lane.

The most likely lane is not the most valuable one in 65% of these questions. Average rating points: 11.2 for the most likely lane, 11.8 for the most valuable one, 12.3 for weighing both, 6.1 at random. Scripted players are not people: how readable real visitors are is not known yet.

And the match gets harder by design. How often two simple ways of reading find the best lane when no play is used:

| Call | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|
| Emptiest lane right now | 100% | 100% | 20% | 21% | 20% | 20% |
| Avoid every lane whose backup could matter | 100% | 87% | 75% | 75% | 31% | 31% |

These numbers describe the generator. They do not show that people enjoy the game.

## How JetBrains tools were used

| Tool | What it did |
|---|---|
| IntelliJ IDEA 2026.3.2 | Opened and synced the Gradle project, and ran the tests on both targets from the shared run configurations in `.run/` |
| IntelliJ IDEA's command-line formatter | Formatted all 25 Kotlin files to the project's code style: [log](docs/jetbrains/04-idea-formatter.txt) |
| JetBrains Air (in IntelliJ IDEA, with Claude) | Replaced the end-screen advice. The first version judged players against rounds they had not seen yet; the Air session rewrote it to use only what was on the board ([`data class VisibleMiss(`](src/commonMain/kotlin/sixcalls/Report.kt#L57)) and added two tests |
| Kotlin Multiplatform and its Gradle plugin | One rules engine for the browser game, the tests and the balance report. Every rule test runs on the JVM and in JavaScript: [log](docs/jetbrains/03-gradle-tests-and-build.txt) |

The project was built, tested and formatted with IntelliJ IDEA, and a defect was fixed with the IDE's AI assistant. The rest of the code was written together with an AI coding agent outside the IDE.

![An early Air session, 20 tests on two targets, in IntelliJ IDEA](docs/jetbrains/01-air-session-and-40-tests.png)

## Limits

- No visitor has played it at an event yet, so "understood at a glance" is a design goal and not a result.
- The crowd screen has been tested as a second window. It has not been tried on a booth PC with two physical monitors and a touch screen.
- Scores and today's last 12 matches stay in one browser on one computer.
- The screen counts habits; it does not know why somebody chose a lane. Five other calls are a small record.
- The soak test ran in a browser without a visible window.

## Code map

```
src/commonMain   rules, solver, match generator, coach report, fight choreography, crowd feed
src/commonTest   46 tests, run on the JVM and on Node.js
src/jsMain       browser game, crowd screen, leaderboard, sound, result card
src/jvmMain      balance report
src/jvmTest      checks the line links in this file
e2e              the 60-match soak test
```

## License

Code: MIT, see [LICENSE](LICENSE). Fonts: Barlow, SIL Open Font License, see [OFL.txt](src/jsMain/resources/fonts/OFL.txt). All names, art and sounds are original.
