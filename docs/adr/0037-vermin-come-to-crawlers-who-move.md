# Vermin come to Crawlers who move, and are never saved

Between two **Factions** a **Floor** was empty: nothing to fight before the first **Grunt**, and nothing to gain a **Level** from. **Vermin** fill the corridors, the start and the cleared rooms with weak monsters of no **Faction**.

## Who decides what

The rules live in the engine package `vermin` and know nothing of Minecraft. Once a second the adapter reports for each **Crawler** on a **Floor** where they stand, whether something is fighting them and how many **Vermin** are near and on the **Floor** (`Lookout`). `Encounters` answers with a `Pack` or with nothing. `Walk` and `Haunts` say which places are possible, the adapter only knows which block can be stood on and who can see it.

## A budget, not a drizzle

Each **Crawler** has a budget that fills with time and with ground covered, up to six times as fast at a brisk walk. A full one brings a pack of one to three; the bigger the pack, the longer until the next. We did not spawn at a fixed rate, because that punishes those who stand still to read or to sort their bag and pays those who farm. Whoever has not come four blocks away from where they stood for 20 seconds earns nothing, so nobody is hunted before the first steps on a **Floor**, and a pack on its way gives up on somebody who has stood for ten.

A fight, a wound and a new pack each give a pause of eight seconds, an arrival (a new **Floor**, a respawn, any jump of more than 24 blocks) one of ten. During the choice of a **Calling** and in a village or a **Lair** nothing is earned: what may not come in would gather outside.

Company within 24 blocks shares: each further **Crawler** adds a quarter to what a lone one meets, so ten together meet about three times as much, not ten times. The pause after a pack holds for the whole company, only shorter, so mates who come due in the same second do not each get one. At most four are near one **Crawler**, one more for each companion up to eight; at most six are on a **Floor** for the first **Crawler** plus three for each further one, up to 24. The setting `vermin` scales budget and limits. **Crawlers** look on different ticks of a second, which spreads the work and lets each count what the one before let in.

## Where

They start 12 to 28 steps of real walking away, at least nine blocks as the crow flies, where no **Crawler** on the **Floor** can see them. In a long straight corridor there is often no such place, above all on the first two **Floors**; then they start at least 16 blocks away behind everybody's back. Then they walk towards the one they came for. Never in a village, a Stairwell room, a **Lair**, the cell of a taken **Arrival Slot**, within seven blocks before a **Safe Room Door**, or in a cell where a living monster of a **Faction** stands. They do not chase into villages and **Lairs** either. What lingers before a door after a chase vanishes once nobody is within nine blocks, and all of them do when nobody is left on the **Floor**.

## What they are worth

`kill.vermin` in `progression.txt`, times the **Floor**'s `experience` factor. It is paid in full on the first two **Levels** of a **Floor** and shrinks to nothing after four tenths of the **Levels** the **Floor** leads through, so **Vermin** close the gap before the first **Faction** and never replace one (`VerminPaceTest`). A kill is shared like any other, and more people nearby divide it by the same measure by which they meet more.

A **Vermin** wears no rank. So it gives no coins, no **Achievement**, no **Viewers** and no **Footage**, opens no gate and does not count as **Fallen**. Its bites are not reported to the engine as harm, so they earn no close call and steer no **Calling** either. **Spells**, weapons and the **Passives** that count kills take it for the monster it is; only `perform` weapons learn no role from it.

## Taking turns

A **Vermin** bites every two seconds, and all those around one **Crawler** wait one and a half seconds after any bite, so three hurt little more than one. In a playtest with a bot that hardly struck back, three of the sixth **Floor** killed a healthy **Crawler** in 15 seconds without this.

## Not saved

A restart puts everybody at the arrival of a newly built **Floor** (ADR 0021), so there is nothing a saved budget could protect: the next **Vermin** come as on any arrival, and nothing is gained since they are worth less the more were killed. `CompleteSaveTest` lists the fields with that reason. The monsters refuse to be saved with their chunk and vanish 56 blocks away from the last **Crawler**.

## Game tests

They run with `crawlmode.vermin` set to `none`, so nothing wanders into a test. `VerminGameTests` releases packs itself, and restarts the **Crawl** with the setting on for the tests that wait for them.
