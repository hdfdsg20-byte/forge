package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

/** A previously cast simple mana creature is a source from the following turn, not the turn it enters. */
public class LandPlannerRampForecastTest extends FlatMcTestBase {
    private static final double[] NO_DEMAND = new double[5];

    @Test
    public void castManaCreatureUnlocksNextTurnButNotSameTurn() {
        setUpGame();
        put("Forest", ai, ZoneType.Battlefield);
        final Card elves = put("Llanowar Elves", ai, ZoneType.Hand);
        final Card bears = put("Grizzly Bears", ai, ZoneType.Hand);
        final var sources = LandPlanner.battlefieldSources(ai);
        final var spells = LandPlanner.spellsWanted(ai);
        assertTrue(LandPlanner.before(sources, spells, 1).cast.contains(elves));
        assertFalse(LandPlanner.before(sources, spells, 1).cast.contains(bears), "no summoning-sick mana");
        assertTrue(LandPlanner.before(sources, spells, 2).cast.contains(bears), "the cast Elf untaps next turn");
        assertEquals(LandPlanner.score(sources, spells, NO_DEMAND), 174.0, 1e-9);
    }

    @Test
    public void conditionalAndPainfulManaAreNotInventedByForecast() {
        setUpGame();
        put("Forest", ai, ZoneType.Battlefield);
        put("Elves of Deep Shadow", ai, ZoneType.Hand);
        final Card bears = put("Grizzly Bears", ai, ZoneType.Hand);
        final var sources = LandPlanner.battlefieldSources(ai);
        final var spells = LandPlanner.spellsWanted(ai);
        assertFalse(LandPlanner.before(sources, spells, 3).cast.contains(bears),
                "the narrow forecast does not price this painful mana as free");
    }

    @Test
    public void castAnyColorManaCreatureUnlocksDifferentColoredSpell() {
        setUpGame();
        put("Forest", ai, ZoneType.Battlefield);
        put("Birds of Paradise", ai, ZoneType.Hand);
        final Card bolt = put("Lightning Bolt", ai, ZoneType.Hand);
        final var sources = LandPlanner.battlefieldSources(ai);
        final var spells = LandPlanner.spellsWanted(ai);
        assertFalse(LandPlanner.before(sources, spells, 1).cast.contains(bolt));
        assertTrue(LandPlanner.before(sources, spells, 2).cast.contains(bolt), "Birds can produce red next turn");
    }

    @Test
    public void existingManaCreatureIsNotCountedTwice() {
        setUpGame();
        put("Forest", ai, ZoneType.Battlefield);
        final Card elves = put("Llanowar Elves", ai, ZoneType.Battlefield);
        elves.setTapped(false);
        elves.setSickness(false);
        final Card bears = put("Grizzly Bears", ai, ZoneType.Hand);
        final Card courser = put("Centaur Courser", ai, ZoneType.Hand);
        final var sources = LandPlanner.battlefieldSources(ai);
        final var spells = LandPlanner.spellsWanted(ai);
        assertEquals(sources.size(), 2);
        assertTrue(LandPlanner.before(sources, spells, 1).cast.contains(bears));
        assertFalse(LandPlanner.before(sources, spells, 3).cast.contains(courser), "only two real sources");
    }

    @Test
    public void tappedLandDelaysCastAndProjectedMana() {
        setUpGame();
        put("Forest", ai, ZoneType.Battlefield).setTapped(true);
        final Card elves = put("Llanowar Elves", ai, ZoneType.Hand);
        final Card bears = put("Grizzly Bears", ai, ZoneType.Hand);
        final var sources = LandPlanner.battlefieldSources(ai);
        final var spells = LandPlanner.spellsWanted(ai);
        assertFalse(LandPlanner.before(sources, spells, 1).cast.contains(elves));
        assertTrue(LandPlanner.before(sources, spells, 2).cast.contains(elves));
        assertFalse(LandPlanner.before(sources, spells, 2).cast.contains(bears));
        assertTrue(LandPlanner.before(sources, spells, 3).cast.contains(bears));
    }

    @Test
    public void stillPlaysTappedLandFirstIfItUnlocksTheOnlySpellSooner() {
        setUpGame();
        put("Swamp", ai, ZoneType.Battlefield);
        final Card forest = put("Forest", ai, ZoneType.Hand);
        final Card gate = put("Izzet Guildgate", ai, ZoneType.Hand);
        put("Lightning Bolt", ai, ZoneType.Hand);
        assertSame(LandPlanner.choose(ai, collection(forest, gate), c -> c == gate), gate);
    }

    @Test
    public void secondTurnLandChoiceAccountsForKnownRamp() {
        // Public position from baseline-extended37 game 41, q35; only the AI's available hand and land.
        setUpGame();
        setTurn(4);
        at(PhaseType.MAIN1, ai);
        final Card existing = put("Jungle Hollow", ai, ZoneType.Battlefield);
        existing.setTapped(false);
        final Card forest = put("Forest", ai, ZoneType.Hand);
        put("Frog Butler", ai, ZoneType.Hand);
        put("Strategic Betrayal", ai, ZoneType.Hand);
        put("Stab", ai, ZoneType.Hand);
        put("Wardens of the Cycle", ai, ZoneType.Hand);
        put("Duress", ai, ZoneType.Hand);
        final Card hollow = put("Jungle Hollow", ai, ZoneType.Hand);
        put("Eaten Alive", ai, ZoneType.Hand);
        final Card planned = LandPlanner.choose(ai, collection(hollow, forest), c -> c == hollow);
        System.out.println("LAND-41 planner=" + planned);
        brain().setFlatMonteCarloOverride(false);
        final var actions = brain().chooseSpellAbilityToPlay();
        System.out.println("LAND-41 noMC=" + actions);
        assertSame(planned, forest, "Forest casts the mana creature one turn earlier");
        assertFalse(actions.isEmpty());
        assertSame(actions.get(0).getHostCard(), forest, "native land-selection entry point");
    }
}
