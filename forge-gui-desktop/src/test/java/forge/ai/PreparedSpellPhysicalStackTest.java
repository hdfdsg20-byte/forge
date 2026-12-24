package forge.ai;

import forge.ai.simulation.GameSimulator;
import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

/** A prepared card copy is a physical spell while on the stack, not a battlefield token that must cease to exist. */
public class PreparedSpellPhysicalStackTest extends AITest {
    @Test public void preparedRecallStaysOnPhysicalStackUntilResolution() {
        Game game = initAndCreateGame();
        Player us = game.getPlayers().get(1), other = game.getPlayers().get(0);
        us.setTeam(0); other.setTeam(1); fillLibrary(us, 10); fillLibrary(other, 10); addCards("Island", 2, us);
        Card wizard = addCard("Emeritus of Ideation", us);
        SpellAbility prepare = AbilityFactory.getAbility(wizard.getSVar("DBPrepare"), wizard);
        prepare.setActivatingPlayer(us); prepare.resolve(); game.getAction().checkStateEffects(true);
        Card prepared = wizard.getPreparedSpell(); Assert.assertNotNull(prepared);
        Assert.assertTrue(game.getCardsIn(ZoneType.Exile).contains(prepared));
        SpellAbility recall = prepared.getFirstSpellAbility(); recall.setActivatingPlayer(us); recall.getTargets().add(us);
        Assert.assertTrue(ComputerUtil.playStack(recall, us, game));
        game.getTriggerHandler().runWaitingTriggers(); game.getStack().addAllTriggeredAbilitiesToStack();
        game.getAction().checkStateEffects(true);
        SpellAbility paid = game.getStack().peekAbility();
        Assert.assertEquals(paid.getHostCard().getName(), "Ancestral Recall");
        Assert.assertTrue(game.getCardsIn(ZoneType.Stack).contains(paid.getHostCard()));
        int before = us.getCardsIn(ZoneType.Hand).size(); GameSimulator.resolveStack(game, us);
        Assert.assertEquals(us.getCardsIn(ZoneType.Hand).size(), before + 3);
        Assert.assertFalse(game.getCardsIn(ZoneType.Stack).contains(paid.getHostCard()));
    }

    @Test public void ordinaryBattlefieldTokenStillCeasesOutsideBattlefield() {
        Game game = initAndCreateGame(); Player us = game.getPlayers().get(1);
        Card monk = addToken("w_1_1_monk_prowess", us); Assert.assertTrue(monk.isInPlay());
        game.getAction().moveToGraveyard(monk, null); game.getAction().checkStateEffects(true);
        Assert.assertFalse(game.getCardsIn(ZoneType.Graveyard).contains(monk));
    }

    @Test public void ordinaryInstantStillStaysOnStackUntilResolution() {
        Game game = initAndCreateGame(); Player us = game.getPlayers().get(1), other = game.getPlayers().get(0);
        us.setTeam(0); other.setTeam(1); fillLibrary(us, 10); fillLibrary(other, 10); addCards("Swamp", 3, us);
        Card bear = addCard("Runeclaw Bear", other); Card murder = addCardToZone("Murder", us, ZoneType.Hand);
        SpellAbility sa = murder.getFirstSpellAbility(); sa.setActivatingPlayer(us); sa.getTargets().add(bear);
        Assert.assertTrue(ComputerUtil.playStack(sa, us, game)); game.getAction().checkStateEffects(true);
        Assert.assertTrue(game.getCardsIn(ZoneType.Stack).contains(game.getStack().peekAbility().getHostCard()));
        GameSimulator.resolveStack(game, us); Assert.assertTrue(other.getCardsIn(ZoneType.Graveyard).contains(bear));
    }
}
