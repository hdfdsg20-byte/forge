package forge.ai;

import com.google.common.collect.HashMultiset;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CounterType;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;

public class ChangeZoneWardTargetTest extends AITest {
    private record Position(Game game, Player us, Player enemy, Card spider, Card enemyAura,
                            Card inspector, Card auraTarget, List<Card> mana) {}

    private static void triggers(Game g) {
        g.getTriggerHandler().runWaitingTriggers();
        g.getStack().addAllTriggeredAbilitiesToStack();
    }
    private static void resolveAll(Game g) {
        for (int n=0; n<30; n++) {
            triggers(g);
            if (g.getStack().isEmpty()) return;
            g.getStack().resolveStack();
            g.getAction().checkStateEffects(true);
        }
        throw new AssertionError("stack did not drain");
    }
    private static Card find(Player p, ZoneType z, String name) {
        return p.getCardsIn(z).stream().filter(c->c.getName().equals(name)).findFirst().orElseThrow();
    }
    private void castSheltered(Game game, Player p, Card target) {
        Card aura=addCardToZone("Sheltered by Ghosts",p,ZoneType.Hand);
        SpellAbility spell=aura.getFirstSpellAbility(); spell.setActivatingPlayer(p);
        Assert.assertTrue(spell.canTarget(target));spell.getTargets().add(target);
        Assert.assertTrue(ComputerUtil.playStack(spell,p,game),"Aura cast must be paid");
        game.getStack().resolveStack();game.getAction().checkStateEffects(true);triggers(game);
    }
    private Position position(int availableAfterCast, boolean twoWard, boolean alternative) {
        Game game=initAndCreateGame();Player us=game.getPlayers().get(1),enemy=game.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);
        Card spider=addCard("Skyward Spider",enemy), inspector=null,enemyAura=null;
        var counters=HashMultiset.<CounterType>create();counters.add(CounterEnumType.P1P1,2);spider.setCounters(counters);
        if(twoWard) {
            // Genuine prior linked exile: opponent pays for Aura, native ETB targets our only nonland permanent,
            // and resolving it exiles Inspector until the Aura actually leaves the battlefield.
            inspector=addCard("Novice Inspector",us);addCards("Plains",2,enemy);
            game.getPhaseHandler().devModeSet(PhaseType.MAIN1,enemy);game.getAction().checkStateEffects(true);
            castSheltered(game,enemy,spider);resolveAll(game);
            Assert.assertTrue(us.getCardsIn(ZoneType.Exile).stream().anyMatch(c->c.getName().equals("Novice Inspector")));
            enemyAura=find(enemy,ZoneType.Battlefield,"Sheltered by Ghosts");
            Assert.assertEquals(spider.getAmountOfKeyword(Keyword.WARD),2);
        } else if(alternative) {
            addCard("Runeclaw Bear",enemy);
        }
        Card auraTarget=addCard("Enduring Innocence",us);List<Card> mana=addCards("Plains",2+availableAfterCast,us);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1,us);game.getAction().checkStateEffects(true);
        castSheltered(game,us,auraTarget);
        Assert.assertEquals((int)mana.stream().filter(c->!c.isTapped()).count(),availableAfterCast);
        return new Position(game,us,enemy,spider,enemyAura,inspector,auraTarget,mana);
    }
    private SpellAbility exileTrigger(Position p) {
        for(var item:p.game().getStack()) {SpellAbility sa=item.getSpellAbility();if(sa.getActivatingPlayer()==p.us()&&sa.getApi()==ApiType.ChangeZone&&sa.getHostCard().getName().equals("Sheltered by Ghosts"))return sa;}
        throw new AssertionError("mandatory exile trigger missing");
    }
    @Test public void twoWardOutOfReachPrefersLinkedAuraAndReturnsExiledCard() {
        Position p=position(1,true,true);SpellAbility exile=exileTrigger(p);
        Assert.assertEquals(exile.getTargetCard().getId(),p.enemyAura().getId(),"1W cannot pay two independent Ward {2}; target enemy Aura instead");
        resolveAll(p.game());
        Assert.assertTrue(p.enemy().getCardsIn(ZoneType.Exile).stream().anyMatch(c->c.getName().equals("Sheltered by Ghosts")));
        Assert.assertTrue(p.us().getCardsIn(ZoneType.Battlefield).stream().anyMatch(c->c.getName().equals("Novice Inspector")),"Linked Inspector must return");
        Assert.assertEquals(p.spider().getAmountOfKeyword(Keyword.WARD),1);Assert.assertFalse(p.spider().hasKeyword(Keyword.LIFELINK));
        System.out.println("WARD_PASS 1W, actual linked Aura exiled/Inspector returned/second Ward and lifelink gone");
    }
    @Test public void twoWardCanStillChooseBigCreatureWhenAffordable() {
        Position p=position(4,true,true);SpellAbility exile=exileTrigger(p);
        Assert.assertEquals(exile.getTargetCard().getId(),p.spider().getId());
        System.out.println("WARD_PASS 4W, both Ward {2} payable, larger Spider still preferred");
    }
    @Test public void singleWardAffordableRemainsPreferred() {
        Position p=position(2,false,true);Assert.assertEquals(exileTrigger(p).getTargetCard().getId(),p.spider().getId());
    }
    @Test public void singleWardUnaffordableChoosesOtherCreature() {
        Position p=position(0,false,true);Assert.assertEquals(exileTrigger(p).getTargetCard().getName(),"Runeclaw Bear");
    }
    @Test public void mandatoryOnlyWardTargetIsStillLegalAndChosen() {
        Position p=position(0,false,false);Assert.assertEquals(exileTrigger(p).getTargetCard().getId(),p.spider().getId());
        resolveAll(p.game());Assert.assertTrue(p.enemy().getCreaturesInPlay().stream().anyMatch(c->c.getId()==p.spider().getId()),"Ward may counter, but mandatory ability was targeted legally");
    }
}
