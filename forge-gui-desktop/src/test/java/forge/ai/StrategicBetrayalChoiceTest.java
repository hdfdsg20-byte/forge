package forge.ai;

import forge.StaticData;
import forge.card.CardRules;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardFactory;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.item.PaperCard;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.nio.file.Files;
import java.nio.file.Path;

public class StrategicBetrayalChoiceTest extends AITest {
    private record Position(Game game, Player us, Player enemy) {}
    private Position game() {
        Game g=initAndCreateGame();Player us=g.getPlayers().get(1),enemy=g.getPlayers().get(0);us.setTeam(0);enemy.setTeam(1);fillLibrary(us,3);fillLibrary(enemy,3);return new Position(g,us,enemy);
    }
    private Card betrayal(Position p) throws Exception {
        String path=System.getProperty("betrayal.script");
        if(path==null)return addCardToZone("Strategic Betrayal",p.us(),ZoneType.Hand);
        PaperCard base=StaticData.instance().getCommonCards().getCard("Strategic Betrayal");
        CardRules rules=CardRules.fromScript(Files.readAllLines(Path.of(path)));
        PaperCard paper=new PaperCard(rules,base.getEdition(),base.getRarity());
        Card c=CardFactory.getCard(paper,p.us(),p.game());c.setGameTimestamp(p.game().getNextTimestamp());p.us().getZone(ZoneType.Hand).add(c);return c;
    }
    private void cast(Position p, Card card, int swamps, boolean target) {
        addCards("Swamp",swamps,p.us());p.game().getPhaseHandler().devModeSet(PhaseType.MAIN1,p.us());p.game().getAction().checkStateEffects(true);
        SpellAbility sa=card.getFirstSpellAbility();sa.setActivatingPlayer(p.us());if(target){Assert.assertTrue(sa.canTarget(p.enemy()));sa.getTargets().add(p.enemy());}
        System.out.println("CHOICE_LOGIC "+card.getName()+"="+sa.getParamOrDefault("AILogic", "default"));
        Assert.assertTrue(ComputerUtil.playStack(sa,p.us(),p.game()),"paid native spell");p.game().getStack().resolveStack();p.game().getAction().checkStateEffects(true);
    }
    @Test public void opponentExilesWeakestAndWholeGraveyard() throws Exception {
        Position p=game();Card strong=addCard("Mightform Harmonizer",p.enemy()),weak=addCard("Sazh's Chocobo",p.enemy());
        addCardToZone("Runeclaw Bear",p.enemy(),ZoneType.Graveyard);addCardToZone("Swamp",p.enemy(),ZoneType.Graveyard);
        int a=ComputerUtilCard.evaluateCreature(strong),b=ComputerUtilCard.evaluateCreature(weak);Assert.assertTrue(a>b,"strong engine scores higher");
        cast(p,betrayal(p),2,true);
        boolean strongSurvives=p.enemy().getCreaturesInPlay().stream().anyMatch(c->c.getId()==strong.getId()), weakExiled=p.enemy().getCardsIn(ZoneType.Exile).stream().anyMatch(c->c.getId()==weak.getId());
        System.out.println("BETRAYAL exact pair value strong="+a+" weak="+b+" strongSurvives="+strongSurvives+" weakExiled="+weakExiled);
        Assert.assertTrue(p.enemy().getCardsIn(ZoneType.Graveyard).isEmpty());Assert.assertEquals(p.enemy().getCardsIn(ZoneType.Exile).size(),3);Assert.assertTrue(strongSurvives);Assert.assertTrue(weakExiled);
    }
    @Test public void mandatorySoleCreatureExiled() throws Exception {
        Position p=game();Card strong=addCard("Mightform Harmonizer",p.enemy());cast(p,betrayal(p),2,true);
        Assert.assertTrue(p.enemy().getCardsIn(ZoneType.Exile).stream().anyMatch(c->c.getId()==strong.getId()));
    }
    @Test public void noCreatureStillExilesGraveyard() throws Exception {
        Position p=game();addCardToZone("Runeclaw Bear",p.enemy(),ZoneType.Graveyard);cast(p,betrayal(p),2,true);
        Assert.assertEquals(p.enemy().getCardsIn(ZoneType.Exile).size(),1);Assert.assertTrue(p.enemy().getCardsIn(ZoneType.Graveyard).isEmpty());
    }
    @Test public void beneficialChoiceRemainsBest() {
        Position p=game();Card strong=addCardToZone("Goblin Guide",p.us(),ZoneType.Graveyard),weak=addCardToZone("Sazh's Chocobo",p.us(),ZoneType.Graveyard);
        Card spell=addCardToZone("Gruesome Menagerie",p.us(),ZoneType.Hand);cast(p,spell,5,false);
        System.out.println("BENEFICIAL strongRaised="+p.us().getCreaturesInPlay().stream().anyMatch(c->c.getId()==strong.getId()));
        Assert.assertTrue(p.us().getCreaturesInPlay().stream().anyMatch(c->c.getId()==strong.getId()));Assert.assertTrue(p.us().getCardsIn(ZoneType.Graveyard).stream().anyMatch(c->c.getId()==weak.getId()));
    }
}
