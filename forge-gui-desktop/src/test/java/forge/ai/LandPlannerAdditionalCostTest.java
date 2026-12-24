package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.card.mana.ManaAtom;
import forge.game.zone.ZoneType;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;

/** An additional mana alternative is not free when the available battlefield cannot pay the sacrifice option. */
public class LandPlannerAdditionalCostTest extends FlatMcTestBase {
    @Test
    public void noSacrificeMeansPayTheFullManaAlternative() {
        setUpGame();
        put("Eaten Alive", ai, ZoneType.Hand);
        final LandPlanner.Spell s = LandPlanner.spellsWanted(ai).get(0);
        assertEquals(s.generic, 3);
        assertEquals(s.coloured.length, 2);
        assertEquals(s.coloured[0], ManaAtom.BLACK);
        assertEquals(s.coloured[1], ManaAtom.BLACK);
        assertEquals(s.weight, 90.0, 1e-9, "price changes, not intrinsic spell weight");
    }

    @Test
    public void availableSacrificePreservesCheapSpell() {
        setUpGame();
        put("Grizzly Bears", ai, ZoneType.Battlefield);
        put("Eaten Alive", ai, ZoneType.Hand);
        final LandPlanner.Spell s = LandPlanner.spellsWanted(ai).get(0);
        assertEquals(s.generic, 0);
        assertEquals(s.coloured.length, 1);
    }

    @Test
    public void differentSacrificeTypeKeepsActualAlternative() {
        setUpGame();
        put("Sol Ring", ai, ZoneType.Battlefield);
        put("Annihilating Glare", ai, ZoneType.Hand);
        LandPlanner.Spell s = LandPlanner.spellsWanted(ai).get(0);
        assertEquals(s.generic, 0, "an artifact pays the alternative");
        setUpGame();
        put("Annihilating Glare", ai, ZoneType.Hand);
        s = LandPlanner.spellsWanted(ai).get(0);
        assertEquals(s.generic, 4, "no artifact or creature: four extra generic mana");
    }

    @Test
    public void unrelatedLifeOrDiscardAlternativeIsUnchanged() {
        setUpGame();
        put("Bitter Triumph", ai, ZoneType.Hand);
        final LandPlanner.Spell s = LandPlanner.spellsWanted(ai).get(0);
        assertEquals(s.generic, 1);
        assertEquals(s.coloured.length, 1);
    }
}
