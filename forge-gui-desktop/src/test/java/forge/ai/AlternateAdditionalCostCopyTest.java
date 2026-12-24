package forge.ai;

import forge.ai.simulation.GameSimulator;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.cost.CostDiscard;
import forge.game.cost.CostPayLife;
import forge.game.cost.CostSacrifice;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;
import java.util.function.Predicate;

public class AlternateAdditionalCostCopyTest extends AITest {
    private record Position(Game game, Player us, Player enemy, Card spell, Card target, Card fodder, Card discard) {}
    private Position game(String name,int swamps,boolean fodder,boolean discard) {
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);us.setLife(10,null);
        Card payment=fodder?addCard("Llanowar Elves",us):null;
        Card discardCard=discard?addCardToZone("Forest",us,ZoneType.Hand):null;
        Card spell=addCardToZone(name,us,ZoneType.Hand);Card target=addCard("Runeclaw Bear",enemy);
        addCards("Swamp",swamps,us);g.getPhaseHandler().devModeSet(PhaseType.MAIN1,us);g.getAction().checkStateEffects(true);return new Position(g,us,enemy,spell,target,payment,discardCard);
    }
    private SpellAbility option(Position p,Predicate<SpellAbility> pred) {
        var all=ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(p.spell().getFirstSpellAbility()),p.us());
        SpellAbility sa=all.stream().filter(pred).findFirst().orElseThrow(()->new AssertionError("no native cost variant from "+all));
        sa.setActivatingPlayer(p.us());Assert.assertTrue(sa.canTarget(p.target()));sa.getTargets().add(p.target());System.out.println("ALT_COST source="+sa.getDescription()+" complete="+sa.getPayCosts().toSimpleString());return sa;
    }
    private Game apply(Position p,SpellAbility sa,boolean expected) {
        GameSimulator sim=new GameSimulator(p.game(),p.us());boolean result=sim.applySpellAbility(sa);Game copied=sim.getSimulatedGameState();
        System.out.println("ALT_COST success="+result+" expected="+expected+" life="+copied.getPlayer(p.us().getId()).getLife()+" grave="+copied.getPlayer(p.us().getId()).getCardsIn(ZoneType.Graveyard)+" tapped="+copied.getPlayer(p.us().getId()).getCardsIn(ZoneType.Battlefield).stream().filter(Card::isTapped).count());
        Assert.assertEquals(result,expected);Assert.assertTrue(p.spell().isInZone(ZoneType.Hand),"original is untouched");return copied;
    }
    private boolean stays(Game g,Position p,Card c,ZoneType zone){return g.getPlayer(c.getOwner().getId()).getCardsIn(zone).stream().anyMatch(x->x.getId()==c.getId());}
    @Test public void eatenAliveSacrificeActuallyPaid(){
        Position p=game("Eaten Alive",2,true,false);SpellAbility sa=option(p,a->a.getPayCosts().hasSpecificCostType(CostSacrifice.class));Game g=apply(p,sa,true);
        Assert.assertTrue(stays(g,p,p.fodder(),ZoneType.Graveyard),"selected sacrifice must occur");Assert.assertTrue(stays(g,p,p.target(),ZoneType.Exile));
    }
    @Test public void eatenAliveExtraManaActuallyPaid(){
        Position p=game("Eaten Alive",5,true,false);SpellAbility sa=option(p,a->!a.getPayCosts().hasSpecificCostType(CostSacrifice.class));Game g=apply(p,sa,true);
        Assert.assertTrue(stays(g,p,p.fodder(),ZoneType.Battlefield));Assert.assertEquals(g.getPlayer(p.us().getId()).getCardsIn(ZoneType.Battlefield).stream().filter(c->c.isLand()&&c.isTapped()).count(),5L);Assert.assertTrue(stays(g,p,p.target(),ZoneType.Exile));
    }
    @Test public void eatenAliveUnderfundedManaBranchRefused(){
        Position p=game("Eaten Alive",5,true,false);SpellAbility sa=option(p,a->!a.getPayCosts().hasSpecificCostType(CostSacrifice.class));p.us().getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).limit(3).forEach(c->c.setTapped(true));apply(p,sa,false);
    }
    @Test public void rawMandatoryExtraCostNeverCastForPrintedMana(){
        Position p=game("Eaten Alive",2,true,false);SpellAbility sa=p.spell().getFirstSpellAbility();sa.setActivatingPlayer(p.us());sa.getTargets().add(p.target());apply(p,sa,false);
    }
    @Test public void bitterTriumphLifePaid(){
        Position p=game("Bitter Triumph",2,false,true);SpellAbility sa=option(p,a->a.getPayCosts().hasSpecificCostType(CostPayLife.class));Game g=apply(p,sa,true);
        Assert.assertEquals(g.getPlayer(p.us().getId()).getLife(),7);Assert.assertTrue(stays(g,p,p.discard(),ZoneType.Hand));Assert.assertTrue(stays(g,p,p.target(),ZoneType.Graveyard));
    }
    @Test public void bitterTriumphDiscardPaid(){
        Position p=game("Bitter Triumph",2,false,true);SpellAbility sa=option(p,a->a.getPayCosts().hasSpecificCostType(CostDiscard.class));Game g=apply(p,sa,true);
        Assert.assertEquals(g.getPlayer(p.us().getId()).getLife(),10);Assert.assertTrue(stays(g,p,p.discard(),ZoneType.Graveyard));Assert.assertTrue(stays(g,p,p.target(),ZoneType.Graveyard));
    }
    @Test public void silenceEchoSacrificePaid(){
        Position p=game("Silence the Echo",2,true,false);SpellAbility sa=option(p,a->a.getPayCosts().hasSpecificCostType(CostSacrifice.class));Game g=apply(p,sa,true);
        Assert.assertTrue(stays(g,p,p.fodder(),ZoneType.Graveyard));Assert.assertTrue(stays(g,p,p.target(),ZoneType.Graveyard));
    }
    @Test public void alreadyCopiedRawCandidateIsAlsoRejected(){
        Position p=game("Eaten Alive",2,true,false);GameSimulator sim=new GameSimulator(p.game(),p.us());Game copy=sim.getSimulatedGameState();Player payer=copy.getPlayer(p.us().getId());Card host=copy.findById(p.spell().getId());SpellAbility sa=host.getFirstSpellAbility();sa.setActivatingPlayer(payer);sa.getTargets().add(copy.findById(p.target().getId()));Assert.assertFalse(sim.applySpellAbility(sa));
    }
    @Test public void normalUnmodifiedCostRemainsPlayable(){
        Position p=game("Murder",3,false,false);SpellAbility sa=option(p,a->true);Game g=apply(p,sa,true);Assert.assertTrue(stays(g,p,p.target(),ZoneType.Graveyard));Assert.assertEquals(g.getPlayer(p.us().getId()).getCardsIn(ZoneType.Battlefield).stream().filter(c->c.isLand()&&c.isTapped()).count(),3L);
    }
}
