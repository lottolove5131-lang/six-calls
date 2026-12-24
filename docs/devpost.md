# Devpost text

Category: Event Mini Game

**Elevator pitch:** A 90-second shotcalling game for event booths. Make six calls, then use your last tap against the next person in line.

## Inspiration

At a booth, one person plays and everybody else waits. The people waiting have no part in the game, and the person who has just played has no reason to stay. We wanted one small rule that ties the two together, without a phone, an account or a network.

We also wanted a booth game that is not another aim test. Teams talk about shotcalling all the time: who gets there first, and with how many. That can be practised in seconds if everything else is taken away.

## What it does

Six Calls shows three lanes. Your squad of 5 takes a lane if it arrives with more players than red has there. Red backup is on its way too, and it counts if it arrives before you or with you. One tap on a lane is the whole control scheme. Three plays, one use each, bend the numbers: arrive sooner, send guards away, double the points. The last call comes with a play of its own.

After the sixth call you change sides. You see the last board of the next player, and the one play they will have on it. Where will they go? Post 2 guards there. The lane that looks best on the board is usually the wrong answer, because their play opens a better one. Everything you need for the read is on the screen.

One match later the crowd sees what the guards did, and the game keeps two results apart. A **stop**: the next player called that lane and lost only because of the guards ("ACE's guards held!"). A **detour**: they took the best lane left, and it paid less ("Without ACE's 2 guards, lane 1 paid 200 more."). Both appear next to ACE's initials in today's top 10.

A second window is the crowd's screen. It shows the same call as a fight in which the figures left standing are the arithmetic, then what the other two lanes would have paid. Between matches it shows today's top 10 and a call to solve. Both windows run in one browser on one computer and keep working with the network off.

A match takes at most 90 seconds, including the seventh tap. Left alone, the result screen gives way to the next player after 10 seconds.

## How we built it

The rules, an exact solver, the match generator and the fight choreography are shared Kotlin Multiplatform code. The same 46 tests run on the JVM and in JavaScript.

The solver finds the best possible score of every match. The generator uses it to throw away boards that reward lazy habits, and checks this for every place where the last player's guards could stand. It also makes sure that the seventh tap is a real choice: exactly one lane hurts the next player, that lane is not given away by its points, and there is always a lane left to win.

The player's window sends one short line: the match number, the calls so far and the posted guards. The crowd's window rebuilds everything from that line, so it can be closed and reopened during a match.

**JetBrains tools.** IntelliJ IDEA opened and synced the Gradle project and ran the tests on both targets from shared run configurations. Its command-line formatter keeps all Kotlin files in one code style. In JetBrains Air, inside IntelliJ IDEA, we replaced the end-screen advice: the first version judged players against rounds they had not seen yet, and the Air session rewrote it to use only what was on the board and added two tests. Kotlin and its Gradle plugin build the game, the tests and the balance report. The rest of the code was written together with an AI coding agent outside the IDE.

## Challenges we ran into

- **Winning a fight is not the same as making the right call.** Early on, any lane taken was celebrated. Now the other two lanes open up after the fight, and only the best lane gets the gold headline.
- **The obvious answer was always wrong.** The first difficulty curve made the emptiest lane a trap from the third call on, so the call number gave it away. Now about one late call in five is as simple as it looks.
- **Two extra guards could close the game.** Posted guards must hurt without making the last call impossible. The generator proves both for all three lanes before a match is used.
- **The seventh tap was the same puzzle again.** In an earlier version the best lane to guard was always the lane you would have called yourself: 100% of 5,000 matches. Now the next player's play is printed on the board and has to be counted in. The lane that looks best is right in 17% of matches.
- **What counts as stopping someone?** The guards are visible, so a careful player takes another lane. We first called that a stop as well, which claimed too much. Now it is a detour with its price, and only a call lost to the guards is a stop.
- **Waiting.** One call used to take 2.7 to 3.7 seconds to play out. It now takes 1.8 to 2.2 seconds (3.1 at most on the last call), and the verdict stays on the crowd's screen while the next call starts.

## Accomplishments that we're proud of

An unattended run of 60 matches in a row, with closed windows, damaged saves and the network switched off, found no problems. The details are in `docs/soak.md`.

## What we learned

The most useful question was not "who won?" but "what would the other lanes have paid?". It made the game easier to follow, and it is the question the seventh tap asks about somebody else.

## What's next for Six Calls

Watching real visitors play. No one has tried it at an event yet, and the first thing to learn is where a newcomer hesitates in the first 30 seconds. After that: a booth PC with two physical monitors and a touch screen.

## Built with

Kotlin Multiplatform, Kotlin/JS, Gradle, IntelliJ IDEA, JetBrains Air, Canvas, SVG, BroadcastChannel, Service Worker, Playwright (soak test)

## Video script and captions

English captions, the game's own sounds, no voice. Both players are scripted; the screens are the real game at real speed, with parts cut out.

| Time | On screen | Caption |
|---|---|---|
| 0:00 | Player's screen: ACE posts two guards in lane 3 | Your last tap is against the next person in line. |
| 0:03 | Crowd's screen, one match later: "ACE's guards held!" | The player before you just stopped you. |
| 0:08 | Title | A 90-second shotcalling game for an event booth. |
| 0:11 | Start screen and crowd screen side by side | One computer, two windows, no server. |
| 0:15 | ACE's match: calls 1, 3, 4 and 6, one of them lost to a trap; calls 2 and 5 are cut | One caption per call |
| 0:42 | The seventh tap | Where will they go? Not where it looks best. |
| 0:53 | Rating, initials, automatic reset | Nobody touches it: the screen resets itself. |
| 0:58 | BEE is next; calls 1 to 5 are cut | BEE is next. ACE's guards are already there. |
| 1:01 | BEE's last call | BEE ran into them. |
| 1:08 | Today's top 10 with "1 stop" beside ACE | ACE earned a stop on today's board. |
| 1:12 | Network off, both windows reloaded, one call played | Network off. Both windows reloaded. |
| 1:21 | An early JetBrains Air session in IntelliJ IDEA | JetBrains tools in this build |
| 1:28 | Numbers from the 60-match soak test | 60 matches in a row |
| 1:35 | End card | Six calls for you. One against the next person in line. |
