# Devpost text

Category: Event Mini Game

**Elevator pitch:** A 90-second shotcalling game for event booths. Make six calls, then use your last tap to read the player before you.

## Inspiration

At a booth, one person plays and everybody else waits. The people waiting have no part in the game, and the person who has just played has no reason to stay. We wanted one small rule that ties them together, without a phone, an account or a network. It became: watch the player before you, because you will have to read them.

We also wanted a booth game that is not another aim test. Teams talk about shotcalling all the time: who gets there first, and with how many. That can be practised in seconds if everything else is taken away.

## What it does

Six Calls shows three lanes. Your squad of 5 takes a lane if it arrives with more players than red has there. Red backup is on its way too, and it counts if it arrives before you or with you. One tap on a lane is the whole control scheme. Three plays, one use each, bend the numbers: arrive sooner, send guards away, double the points.

After the sixth call the question changes from "what is the best lane?" to "what would *they* do?". You see a call that the player before you really made, with their lane hidden and the lanes in a new order. Next to it is their record: how often they went for the 300 lane, the emptiest lane and the best open lane in their other calls. One tap posts two guards where you think they went, and their real call plays at once. "You read ACE! +10. It was the 300 lane, as in 4 of 5 other calls."

A right read adds 10 to 50 points to your rating, more if the lane was worth more, so the likely lane and the valuable lane often pull apart. A wrong read counts for the other player: today's top 10 shows how many people they have fooled. While somebody plays, the crowd's screen lists their habits so far, because the next in line will need them. If nobody has played yet, a scripted player stands in, and the screen says so.

A second window is the crowd's screen. It shows the same call as a fight in which the figures left standing are the arithmetic, then what the other two lanes would have paid. Between matches it shows today's top 10 and a call to solve. Both windows run in one browser on one computer and keep working with the network off.

A match takes at most 90 seconds, including the seventh tap. Left alone, the result screen gives way to the next player after 10 seconds.

## How we built it

The rules, an exact solver, the match generator and the fight choreography are shared Kotlin Multiplatform code. The same 46 tests run on the JVM and in JavaScript.

The solver finds the best possible score of every match, and the generator uses it to throw away boards that reward lazy habits. For the seventh tap, the game looks through the last player's six calls for one worth asking about: the three habits must not all point at the same lane, the player must have followed one of them, and two guards there must have stopped them.

The player's window sends one short line: the match number, the calls so far and the question about the other player. The crowd's window rebuilds everything from that line, so it can be closed and reopened during a match.

**JetBrains tools.** IntelliJ IDEA opened and synced the Gradle project and ran the tests on both targets from shared run configurations. Its command-line formatter keeps all Kotlin files in one code style. In JetBrains Air, inside IntelliJ IDEA, we replaced the end-screen advice: the first version judged players against rounds they had not seen yet, and the Air session rewrote it to use only what was on the board and added two tests. Kotlin and its Gradle plugin build the game, the tests and the balance report. The rest of the code was written together with an AI coding agent outside the IDE.

## Challenges we ran into

- **Winning a fight is not the same as making the right call.** Early on, any lane taken was celebrated. Now the other two lanes open up after the fight, and only the best lane gets the gold headline.
- **The obvious answer was always wrong.** The first difficulty curve made the emptiest lane a trap from the third call on, so the call number gave it away. Now about one late call in five is as simple as it looks.
- **The seventh tap was a puzzle, not a read.** In the first version the best lane to guard was always the lane you would have called yourself. In the second you had to count in one more number, but whoever solved the board was still right every time. Now the answer is what a player really did. In about 15,000 simulated questions, always guarding the best open lane is right in 38%, close to guessing; going by the record is right in 63%.
- **The answer came too late.** Guards used to wait for the next player, who could simply walk around them, while the person who posted them had left the booth. Now the answer comes about a second after the tap.
- **Too many rules.** The new question replaced posted guards, stops, detours and a special play for the last call. The game has fewer rules than before.
- **Waiting.** One call used to take 2.7 to 3.7 seconds to play out. It now takes 1.8 to 2.2 seconds, and the verdict stays on the crowd's screen while the next call starts.

## Accomplishments that we're proud of

An unattended run of 60 matches in a row, with closed windows, damaged saves and the network switched off, found no problems. The details are in `docs/soak.md`.

## What we learned

The most useful question was not "who won?" but "what would the other lanes have paid?". It made the game easier to follow. For the seventh tap it was the wrong question, though: a player is free to take another lane, and that is what makes them worth reading.

## What's next for Six Calls

Watching real visitors play. No one has tried it at an event yet, and the first thing to learn is where a newcomer hesitates in the first 30 seconds. The second is how readable real people are: our numbers for the seventh tap come from scripted players. After that: a booth PC with two physical monitors and a touch screen.

## Built with

Kotlin Multiplatform, Kotlin/JS, Gradle, IntelliJ IDEA, JetBrains Air, Canvas, SVG, BroadcastChannel, Service Worker, Playwright (soak test)

## Video script and captions

English captions, the game's own sounds, no voice. The players are scripted; the screens are the real game at real speed, with parts cut out.

| Time | On screen | Caption |
|---|---|---|
| 0:00 | The seventh tap at full size | Last tap: which lane did ACE pick? |
| 0:02 | Lane 3 is tapped; ACE's real call runs into the guards | Lane 1 pays best. But ACE chases the 300. |
| 0:08 | Title | Then one tap to read the player before you. |
| 0:11 | Start screen and crowd screen side by side | One computer, two windows, no server. |
| 0:14 | Call 1, won | Arrive with more players than red. |
| 0:22 | Call 3, lost to a trap; the crowd's screen lists the player's habits; call 2 is cut | Few guards, but red backup is closer. A trap. |
| 0:28 | The seventh tap on both screens; calls 4 to 6 are cut | The seventh tap: read ACE. |
| 0:32 | The player taps the lane worth more and is wrong | Likely, or worth more? |
| 0:41 | Rating, initials, today's top 10 | Score, initials, today's top 10. |
| 0:44 | Reset; "fooled 1" beside ACE | Now BEE can be read. |
| 0:47 | The next player reads BEE and is right; their six calls are cut | The next player reads BEE. |
| 0:55 | Network off, both windows reloaded, one call played | Network off. Both windows reloaded. |
| 1:04 | An early JetBrains Air session in IntelliJ IDEA | JetBrains tools in this build |
| 1:11 | Numbers from the 60-match soak test | 60 matches in a row |
| 1:19 | End card | Six calls for you. One tap to read the player before you. |
