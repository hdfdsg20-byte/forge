package forge.ai;

import forge.ai.simulation.GameCopier;
import forge.ai.simulation.GameSimulator;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.cost.Cost;
import forge.game.cost.CostSacrifice;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;

public class PaidStackCostCopyTest extends AITest {
    private record Position(Game game, Player us, Player enemy, Card tom, Card monk, SpellAbility eaten, Card counter) {}
    private Position eatenOnStack() {
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);us.setLife(8,null);enemy.setLife(23,null);
        Card tom=addCard("Tom, Bert, and William",us);tom.setSickness(true);Card monk=addToken("w_1_1_monk_prowess",enemy);addToken("w_1_1_monk_prowess",enemy);
        addCard("Jungle Hollow",us).setTapped(false);addCard("Mirkwood",us).setTapped(false);addCard("Temple of Malady",us).setTapped(false);
        addCard("Plains",enemy);addCard("Island",enemy);Card counter=addCardToZone("No More Lies",enemy,ZoneType.Hand);
        Card spell=addCardToZone("Eaten Alive",us,ZoneType.Hand);addCardToZone("Stab",us,ZoneType.Hand);addCardToZone("Stab",us,ZoneType.Hand);
        g.getPhaseHandler().devModeSet(PhaseType.MAIN2,us);g.getAction().checkStateEffects(true);
        SpellAbility eaten=ComputerUtilAbility.getOriginalAndAltCostAbilities(List.of(spell.getFirstSpellAbility()),us).stream().filter(a->a.getPayCosts().hasSpecificCostType(CostSacrifice.class)).findFirst().orElseThrow();
        eaten.setActivatingPlayer(us);eaten.getTargets().add(monk);Assert.assertTrue(ComputerUtil.playStack(eaten,us,g));g.getTriggerHandler().runWaitingTriggers();g.getStack().addAllTriggeredAbilitiesToStack();
        // Actual native payment: Tom on graveyard, its return trigger may sit above Eaten Alive.
        Assert.assertTrue(us.getCardsIn(ZoneType.Graveyard).stream().anyMatch(c->c.getId()==tom.getId()));
        SpellAbility paid=null;for(var item:g.getStack())if(item.getSpellAbility().getHostCard().getName().equals("Eaten Alive"))paid=item.getSpellAbility();Assert.assertNotNull(paid);
        return new Position(g,us,enemy,tom,monk,paid,counter);
    }
    @Test public void copiedPaidSacrificeRetainsIdentityAndTargets(){
        Position p=eatenOnStack();GameCopier copier=new GameCopier(p.game()).withStack(true);Game g=copier.makeCopy();SpellAbility copy=copier.find(p.eaten());
        Assert.assertTrue(copy.getPayCosts().hasSpecificCostType(CostSacrifice.class));Assert.assertEquals(copy.getPayCosts().toSimpleString(),p.eaten().getPayCosts().toSimpleString());Assert.assertEquals(copy.getTargetCard().getId(),p.monk().getId());Assert.assertSame(copy.getTargetCard().getGame(),g);
        Assert.assertTrue(g.getPlayer(p.us().getId()).getCardsIn(ZoneType.Graveyard).stream().anyMatch(c->c.getId()==p.tom().getId()));
        int paidCount=0;for(Card c:copy.getPaidList("Sacrificed")){Assert.assertEquals(c.getId(),p.tom().getId());Assert.assertEquals(c.getNetPower(),5);Assert.assertSame(c.getGame(),g);paidCount++;}
        Assert.assertEquals(paidCount,1,"record of actual already-paid sacrifice retained");
        System.out.println("PAID_STACK token="+copy.getTargetCard()+" cost="+copy.getPayCosts().toSimpleString()+" sacrificed="+paidCount);
    }
    @Test public void responseCanTargetExactAlreadyPaidEatenAlive(){
        Position p=eatenOnStack();SpellAbility response=p.counter().getFirstSpellAbility();response.setActivatingPlayer(p.enemy());response.getTargets().add(p.eaten());Assert.assertTrue(response.canTarget(p.eaten()));
        GameSimulator sim=new GameSimulator(p.game(),p.enemy(),true);Assert.assertTrue(sim.applySpellAbility(response,false),"native response should map and play");Game g=sim.getSimulatedGameState();SpellAbility counter=g.getStack().peekAbility();SpellAbility target=counter.getTargets().getFirstTargetedSpell();Assert.assertNotNull(target);Assert.assertSame(target.getHostCard().getGame(),g);Assert.assertEquals(target.getHostCard().getId(),p.eaten().getHostCard().getId());Assert.assertTrue(target.getPayCosts().hasSpecificCostType(CostSacrifice.class));
        System.out.println("PAID_STACK response target="+target.getDescription()+" stack="+g.getStack().size());
    }
    @Test public void mismatchedCostDoesNotMapToCheaperStackSpell(){
        Position p=eatenOnStack();p.eaten().setPayCosts(new Cost("B",false));GameCopier copier=new GameCopier(p.game()).withStack(true);Game g=copier.makeCopy();for(var entry:g.getStack()) Assert.assertNotEquals(entry.getSpellAbility().getHostCard().getName(),"Eaten Alive");
    }
    @Test public void ordinaryPaidXSpellRetainsXAndTarget(){
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);Card victim=addCard("Runeclaw Bear",enemy);addCards("Mountain",3,us);Card spell=addCardToZone("Blaze",us,ZoneType.Hand);g.getPhaseHandler().devModeSet(PhaseType.MAIN1,us);g.getAction().checkStateEffects(true);
        SpellAbility sa=spell.getFirstSpellAbility();sa.setActivatingPlayer(us);sa.setXManaCostPaid(2);sa.getTargets().add(victim);Assert.assertTrue(ComputerUtil.playStack(sa,us,g));SpellAbility paid=g.getStack().peekAbility();Assert.assertEquals(paid.getXManaCostPaid(),2);
        GameCopier copier=new GameCopier(g).withStack(true);Game c=copier.makeCopy();SpellAbility cp=copier.find(paid);Assert.assertEquals(cp.getXManaCostPaid(),2);Assert.assertEquals(cp.getTargetCard().getId(),victim.getId());Assert.assertSame(cp.getTargetCard().getGame(),c);
    }
    @Test public void ordinaryMurderStackTargetMapped(){
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);Card victim=addCard("Runeclaw Bear",enemy);addCards("Swamp",3,us);Card spell=addCardToZone("Murder",us,ZoneType.Hand);g.getPhaseHandler().devModeSet(PhaseType.MAIN1,us);g.getAction().checkStateEffects(true);
        SpellAbility sa=spell.getFirstSpellAbility();sa.setActivatingPlayer(us);sa.getTargets().add(victim);Assert.assertTrue(ComputerUtil.playStack(sa,us,g));SpellAbility paid=g.getStack().peekAbility();GameCopier copier=new GameCopier(g).withStack(true);Game c=copier.makeCopy();SpellAbility cp=copier.find(paid);Assert.assertEquals(cp.getTargetCard().getId(),victim.getId());Assert.assertSame(cp.getTargetCard().getGame(),c);
    }
    @Test public void copiedPaidManaAlternateEatenAliveCanBeCountered(){
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);Card victim=addCard("Runeclaw Bear",enemy);addCards("Swamp",5,us);addCard("Plains",enemy);addCard("Island",enemy);Card spell=addCardToZone("Eaten Alive",us,ZoneType.Hand);Card counter=addCardToZone("No More Lies",enemy,ZoneType.Hand);g.getAction().checkStateEffects(true);
        SpellAbility sa=ComputerUtilAbility.getOriginalAndAltCostAbilities(java.util.List.of(spell.getFirstSpellAbility()),us).stream().filter(a->a.getPayCosts().isOnlyManaCost()&&a.getPayCosts().getTotalMana().getCMC()==5).findFirst().orElseThrow();sa.setActivatingPlayer(us);sa.getTargets().add(victim);Assert.assertTrue(ComputerUtil.playStack(sa,us,g));SpellAbility paid=g.getStack().peekAbility();Assert.assertEquals(paid.getPayCosts().getTotalMana().getCMC(),5);SpellAbility response=counter.getFirstSpellAbility();response.setActivatingPlayer(enemy);response.getTargets().add(paid);GameSimulator sim=new GameSimulator(g,enemy,true);Assert.assertTrue(sim.applySpellAbility(response,false));SpellAbility target=sim.getSimulatedGameState().getStack().peekAbility().getTargets().getFirstTargetedSpell();Assert.assertNotNull(target);Assert.assertEquals(target.getPayCosts().toSimpleString(),paid.getPayCosts().toSimpleString());Assert.assertEquals(target.getTargetCard().getId(),victim.getId());System.out.println("PAID_MANA_STACK cost="+target.getPayCosts().toSimpleString()+" target="+target.getTargetCard());
    }
    @Test public void copiedPaidLifeAlternateBitterTriumphCanBeCountered(){
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);us.setLife(10,null);Card victim=addCard("Runeclaw Bear",enemy);addCards("Swamp",2,us);addCard("Island",enemy);Card spell=addCardToZone("Bitter Triumph",us,ZoneType.Hand);Card counter=addCardToZone("Spell Snare",enemy,ZoneType.Hand);g.getAction().checkStateEffects(true);
        SpellAbility sa=ComputerUtilAbility.getOriginalAndAltCostAbilities(java.util.List.of(spell.getFirstSpellAbility()),us).stream().filter(a->a.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayLife.class)).findFirst().orElseThrow();sa.setActivatingPlayer(us);sa.getTargets().add(victim);Assert.assertTrue(ComputerUtil.playStack(sa,us,g));Assert.assertEquals(us.getLife(),7);SpellAbility paid=g.getStack().peekAbility();SpellAbility response=counter.getFirstSpellAbility();response.setActivatingPlayer(enemy);response.getTargets().add(paid);GameSimulator sim=new GameSimulator(g,enemy,true);Assert.assertTrue(sim.applySpellAbility(response,false));Game fork=sim.getSimulatedGameState();SpellAbility target=fork.getStack().peekAbility().getTargets().getFirstTargetedSpell();Assert.assertNotNull(target);Assert.assertEquals(target.getPayCosts().toSimpleString(),paid.getPayCosts().toSimpleString());Assert.assertEquals(target.getTargetCard().getId(),victim.getId());Assert.assertEquals(fork.getPlayer(us.getId()).getLife(),7,"must not pay 3 life again");System.out.println("PAID_LIFE_STACK cost="+target.getPayCosts().toSimpleString()+" life=7");
    }
}
