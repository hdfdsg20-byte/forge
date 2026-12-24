package forge.ai;
import forge.ai.simulation.GameCopier;
import forge.ai.simulation.GameSimulator;
import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;
public class WarpDelayedTriggerCopyTest extends AITest {
    private record WarpPosition(Game game, Player us, Player enemy, Card card, SpellAbility ability) {}
    private WarpPosition warp(String name,int lands,String land){
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,10);fillLibrary(enemy,10);addCards(land,lands,us);Card c=addCardToZone(name,us,ZoneType.Hand);g.getPhaseHandler().devModeSet(PhaseType.MAIN2,us,2);g.getAction().checkStateEffects(true);
        SpellAbility sa=c.getAllPossibleAbilities(us,true).stream().filter(SpellAbility::isWarp).findFirst().orElseThrow();sa.setActivatingPlayer(us);return new WarpPosition(g,us,enemy,c,sa);
    }
    @Test public void haliyaWarpAndDelayedExile(){warpAndEnd("Haliya, Guided by Light",1,"Plains");}
    @Test public void harmonizerWarpAndDelayedExile(){warpAndEnd("Mightform Harmonizer",3,"Forest");}
    private void warpAndEnd(String name,int lands,String land){
        WarpPosition p=warp(name,lands,land);GameSimulator sim=new GameSimulator(p.game(),p.us(),true);Assert.assertTrue(sim.applySpellAbility(p.ability(),true),"same-state Warp cast should apply");Game g=sim.getSimulatedGameState();Player us=g.getPlayer(p.us().getId());Card c=g.findById(p.card().getId());Assert.assertTrue(c.isInPlay());System.out.println("WARP_ROOT "+name+" castSA="+c.getCastSA()+" delayed="+c.getSVar("EndOfTurnLeavePlay"));
        GameCopier copier=new GameCopier(g).withStack(true);Game fork=copier.makeCopy();Player f=fork.getPlayer(us.getId());g.getPhaseHandler().devAdvanceToPhase(PhaseType.END_OF_TURN,()->GameSimulator.resolveStack(g,us));GameSimulator.resolveStack(g,us);Assert.assertTrue(g.findById(c.getId()).isInZone(ZoneType.Exile));fork.getPhaseHandler().devAdvanceToPhase(PhaseType.END_OF_TURN,()->GameSimulator.resolveStack(fork,f));GameSimulator.resolveStack(fork,f);Card copied=fork.findById(c.getId());System.out.println("WARP_FORK "+name+" nativeExile=true forkExile="+copied.isInZone(ZoneType.Exile));Assert.assertTrue(copied.isInZone(ZoneType.Exile),"copy after Warp resolution must preserve delayed exile");
    }
    @Test public void ordinaryUnwarpedCreatureStaysAtEndStep(){
        WarpPosition p=warp("Haliya, Guided by Light",3,"Plains");SpellAbility normal=p.card().getFirstSpellAbility();normal.setActivatingPlayer(p.us());GameSimulator sim=new GameSimulator(p.game(),p.us(),true);Assert.assertTrue(sim.applySpellAbility(normal,true));Game g=sim.getSimulatedGameState();GameCopier copier=new GameCopier(g).withStack(true);Game fork=copier.makeCopy();Player f=fork.getPlayer(p.us().getId());fork.getPhaseHandler().devAdvanceToPhase(PhaseType.END_OF_TURN,()->GameSimulator.resolveStack(fork,f));GameSimulator.resolveStack(fork,f);Assert.assertTrue(fork.findById(p.card().getId()).isInPlay());
    }
    @Test public void delayedWarpDoesNotExileReenteredNewObject(){
        WarpPosition p=warp("Haliya, Guided by Light",1,"Plains");GameSimulator sim=new GameSimulator(p.game(),p.us(),true);Assert.assertTrue(sim.applySpellAbility(p.ability(),true));Game g=sim.getSimulatedGameState();Player u=g.getPlayer(p.us().getId());Card first=g.findById(p.card().getId());long old=first.getGameTimestamp();Card grave=g.getAction().moveToGraveyard(first,null);Card again=g.getAction().moveToPlay(grave,u,null,forge.game.ability.AbilityKey.newMap());Assert.assertNotEquals(again.getGameTimestamp(),old);g.getAction().checkStateEffects(true);
        GameCopier copier=new GameCopier(g).withStack(true);Game fork=copier.makeCopy();Player f=fork.getPlayer(u.getId());fork.getPhaseHandler().devAdvanceToPhase(PhaseType.END_OF_TURN,()->GameSimulator.resolveStack(fork,f));GameSimulator.resolveStack(fork,f);g.getPhaseHandler().devAdvanceToPhase(PhaseType.END_OF_TURN,()->GameSimulator.resolveStack(g,u));GameSimulator.resolveStack(g,u);Assert.assertTrue(g.findById(again.getId()).isInPlay());Assert.assertTrue(fork.findById(again.getId()).isInPlay());
    }
}
