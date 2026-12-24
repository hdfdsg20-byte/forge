package forge.ai;

import forge.ai.simulation.ActivationGuard;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

public class EmptyEdictChoiceTest extends AITest {
    enum Board { EMPTY, CREATURE, GRAVE, BOTH, PROWESS }
    private record Position(Game game, Player us, Player enemy, Card spell) {}
    private Position game(Board board) {
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);
        addCard("Forest",us);addCard("Swamp",us);addCard("Steam Vents",enemy).setTapped(true);
        Card spell=addCardToZone("Strategic Betrayal",us,ZoneType.Hand);addCardToZone("Witherbloom Charm",us,ZoneType.Hand);addCardToZone("Forest",us,ZoneType.Hand);addCardToZone("Stab",us,ZoneType.Hand);
        if(board==Board.CREATURE||board==Board.BOTH)addCard("Runeclaw Bear",enemy);
        if(board==Board.GRAVE||board==Board.BOTH)addCardToZone("Shock",enemy,ZoneType.Graveyard);
        if(board==Board.PROWESS)addCard("Monastery Swiftspear",us);
        g.getPhaseHandler().devModeSet(PhaseType.MAIN1,us);g.getAction().checkStateEffects(true);return new Position(g,us,enemy,spell);
    }
    private void check(Board board,boolean useful) {
        Position p=game(board);SpellAbility sa=p.spell().getFirstSpellAbility();sa.setActivatingPlayer(p.us());
        Assert.assertTrue(sa.canPlay());Assert.assertTrue(sa.canTarget(p.enemy())); // legal even when both effects empty
        String problem=ActivationGuard.spellProblem(p.us(),sa);
        AiPlayDecision response=((PlayerControllerAi)p.us().getController()).getAi().canPlaySa(sa);
        System.out.println("EMPTY_EDICT "+board+" legal=true ai="+response+" guard="+problem);
        if(!useful){Assert.assertNotEquals(response,AiPlayDecision.WillPlay);Assert.assertEquals(problem,"nothing-to-affect");return;}
        Assert.assertNull(problem);
        if(board!=Board.PROWESS) Assert.assertEquals(response,AiPlayDecision.WillPlay);
        if(board==Board.CREATURE||board==Board.GRAVE||board==Board.BOTH){
            if(sa.getTargets().isEmpty())sa.getTargets().add(p.enemy());Assert.assertTrue(ComputerUtil.playStack(sa,p.us(),p.game()));p.game().getStack().resolveStack();p.game().getAction().checkStateEffects(true);
            Assert.assertTrue(p.enemy().getCreaturesInPlay().isEmpty());Assert.assertTrue(p.enemy().getCardsIn(ZoneType.Graveyard).isEmpty());Assert.assertEquals(p.enemy().getCardsIn(ZoneType.Exile).size(),board==Board.BOTH?2:1);
        }
    }
    @Test public void actualBlankChoiceIsRejectedByAIOnly(){check(Board.EMPTY,false);}
    @Test public void creatureOnlyStillUseful(){check(Board.CREATURE,true);}
    @Test public void graveOnlyStillUseful(){check(Board.GRAVE,true);}
    @Test public void bothStillUseful(){check(Board.BOTH,true);}
    @Test public void possibleCastBenefitNotBlankVeto(){check(Board.PROWESS,true);}
}
