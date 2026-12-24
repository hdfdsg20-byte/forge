package forge.ai.simulation;

import forge.ai.AITest;
import forge.ai.ComputerUtil;
import forge.game.spellability.SpellAbility;
import java.util.List;
import java.util.concurrent.TimeUnit;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

public class FlashProtectionHoldTest extends AITest {
    private Game setup() {
        final Game g = initAndCreateGame();
        g.getPlayers().get(1).setTeam(0);
        g.getPlayers().get(0).setTeam(1);
        return g;
    }

    private static int hold(Player ai) {
        return FlatMonteCarloPicker.holdUpBonus(ai, new FlatMonteCarloPicker.Config());
    }

    @Test
    public void recognizesProtectiveAuraMetadataNotCardName() {
        Game g = setup(); Player ai = g.getPlayers().get(1);
        for (String name : new String[]{"Shardmage's Rescue", "Brilliant Wings", "Alexi's Cloak", "Benevolent Blessing", "Cho-Manno's Blessing"}) {
            Card c = addCardToZone(name, ai, ZoneType.Hand);
            AssertJUnit.assertEquals(name, "FLASH_PROTECTION_AURA", FlatMonteCarloPicker.holdKind(c).name());
        }
        for (String name : new String[]{"Feather of Flight", "Sheltered by Ghosts", "Aspect of Mongoose"}) {
            Card c = addCardToZone(name, ai, ZoneType.Hand);
            AssertJUnit.assertEquals(name, "OTHER", FlatMonteCarloPicker.holdKind(c).name());
        }
    }

    @Test
    public void holdRequiresOwnEligibleCreatureAndOpponentResources() {
        Game g = setup(); Player ai = g.getPlayers().get(1); Player opp = g.getPlayers().get(0);
        addCard("Plains", ai); addCardToZone("Shardmage's Rescue", ai, ZoneType.Hand);
        addCardToZone("Runeclaw Bear", opp, ZoneType.Hand);
        addCard("Runeclaw Bear", opp); // an enemy body is not a legal protective Aura target
        int empty = hold(ai);
        addCard("Optimistic Scavenger", ai);
        int live = hold(ai);
        System.out.println("Rescue own creature: no eligible=" + empty + ", eligible=" + live);
        AssertJUnit.assertEquals("cannot protect without own creature", 0, empty);
        AssertJUnit.assertTrue("valuable protection opportunity exceeds its old OTHER score", live > 7 && live <= 22);
        opp.getZone(ZoneType.Hand).removeAllCards(true);
        AssertJUnit.assertEquals("no opposing cards to answer", 0, hold(ai));
    }

    @Test
    public void heldRescueRequiresCorrectManaAndNewProtection() {
        Game g = setup(); Player ai = g.getPlayers().get(1); Player opp = g.getPlayers().get(0);
        addCard("Island", ai); addCard("Slippery Bogle", ai);
        addCardToZone("Shardmage's Rescue", ai, ZoneType.Hand);
        addCardToZone("Runeclaw Bear", opp, ZoneType.Hand);
        AssertJUnit.assertEquals("wrong color and all recipients already have hexproof", 0, hold(ai));
        addCard("Plains", ai);
        AssertJUnit.assertEquals("all recipients already have hexproof", 0, hold(ai));
        addCard("Optimistic Scavenger", ai);
        AssertJUnit.assertTrue("an additional unprotected recipient makes the Aura useful", hold(ai) > 0);
        ai.getLandsInPlay().stream().filter(c -> c.getName().equals("Plains")).forEach(c -> c.setTapped(true));
        AssertJUnit.assertEquals("a generic untapped Island cannot pay the white spell", 0, hold(ai));
    }

    @Test
    public void publicState155HoldOpportunityIsModest() {
        Game g = setup(); Player ai = g.getPlayers().get(1); Player opp = g.getPlayers().get(0);
        ai.setLife(23, null); opp.setLife(12, null);
        java.util.List<Card> lands = addCards("Plains", 4, ai); lands.get(0).setTapped(true); lands.get(1).setTapped(true);
        Card veteran = addCard("Veteran Survivor", ai);
        Card sheltered = addCard("Sheltered by Ghosts", ai);
        sheltered.setEntityAttachedTo(veteran); veteran.addAttachedCard(sheltered);
        addCard("Voice of Victory", ai); addToken("g_2_1_spider_reach", ai);
        Card origin = addCard("Origin of Spider-Man", ai); origin.setCounters(CounterEnumType.LORE, 1);
        addCardToZone("Shardmage's Rescue", ai, ZoneType.Hand); addCardToZone("Enduring Innocence", ai, ZoneType.Hand);
        addCards("Island", 3, opp).forEach(c -> c.setTapped(true)); addCard("Warden of Evos Isle", opp);
        // Only the observed opposing hand size is used; identities are deliberately neutral fixtures.
        for (int i = 0; i < 5; i++) addCardToZone("Island", opp, ZoneType.Hand);
        g.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals(3, veteran.getNetPower());
        int live = hold(ai);
        FlatMonteCarloPicker.Config control = new FlatMonteCarloPicker.Config(); control.controlFactor = 1.5;
        FlatMonteCarloPicker.Config aggro = new FlatMonteCarloPicker.Config(); aggro.controlFactor = 0.5;
        int c = FlatMonteCarloPicker.holdUpBonus(ai, control), a = FlatMonteCarloPicker.holdUpBonus(ai, aggro);
        System.out.println("public state155 hold: raw=" + live + ", control=" + c + ", aggro=" + a);
        AssertJUnit.assertTrue(live > 7 && live <= 22);
        AssertJUnit.assertTrue("profile still affects hold, not a forced pass", c > live && live > a && c < FlatMonteCarloPicker.WIN_VALUE);
        opp.setLife(1, null);
        AssertJUnit.assertTrue("a proven terminal winning score still dominates hold", hold(ai) < FlatMonteCarloPicker.WIN_VALUE);
    }

    @Test
    public void actualHostileTargetOnStackStillIsAnOpportunityWithEmptyOpposingHand() {
        final Game g = setup(); final Player ai = g.getPlayers().get(1); final Player opp = g.getPlayers().get(0);
        addCard("Plains", ai); addCards("Swamp", 2, opp);
        final Card body = addCard("Grizzly Bears", ai);
        addCardToZone("Shardmage's Rescue", ai, ZoneType.Hand);
        final SpellAbility doom = addCardToZone("Doom Blade", opp, ZoneType.Hand).getFirstSpellAbility();
        doom.setActivatingPlayer(opp); doom.getTargets().add(body);
        g.getPhaseHandler().setPriority(opp);
        AssertJUnit.assertTrue("opponent actually casts the last card", ComputerUtil.playStack(doom, opp, g));
        g.getPhaseHandler().setPriority(ai);
        AssertJUnit.assertTrue(opp.getCardsIn(ZoneType.Hand).isEmpty());
        AssertJUnit.assertTrue("public target makes protection relevant without hidden cards", hold(ai) > 0);
    }

    @Test(timeOut = 120000)
    public void immediateLethalOutweighsHoldingProtection() {
        final Game g = setup(); final Player ai = g.getPlayers().get(1); final Player opp = g.getPlayers().get(0);
        addCard("Sacred Foundry", ai); final Card body = addCard("Grizzly Bears", ai); body.setSickness(true);
        final SpellAbility bolt = addCardToZone("Lightning Bolt", ai, ZoneType.Hand).getFirstSpellAbility();
        final SpellAbility rescue = addCardToZone("Shardmage's Rescue", ai, ZoneType.Hand).getFirstSpellAbility();
        addCardToZone("Runeclaw Bear", opp, ZoneType.Hand); opp.setLife(3, null);
        for (int i=0; i<10; i++) { addCardToZone("Plains", ai, ZoneType.Library); addCardToZone("Forest", opp, ZoneType.Library); }
        g.getAction().checkStateEffects(true);
        bolt.setActivatingPlayer(ai); rescue.setActivatingPlayer(ai);
        FlatMonteCarloPicker.applyTarget(bolt, opp); FlatMonteCarloPicker.applyTarget(rescue, body);
        final FlatMonteCarloPicker.Config cfg = new FlatMonteCarloPicker.Config();
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(10); cfg.targetVariants=0; cfg.discovery=false;
        cfg.extraCandidates=0; cfg.considerHolding=true;
        final FlatMonteCarloPicker.Result r = FlatMonteCarloPicker.choose(ai, List.of(bolt,rescue), cfg, null);
        AssertJUnit.assertFalse("do not merely hold protection against certain lethal", r.hold);
        AssertJUnit.assertNotNull(r.choice);
        AssertJUnit.assertEquals("Lightning Bolt", r.choice.getHostCard().getName());
        AssertJUnit.assertEquals("wins", r.reason);
    }
}
