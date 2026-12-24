package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;
import java.util.Random;

public class AttachFlashProtectionTest extends AITest {
    private record Position(Game game, Player us, Player enemy, Card victim, Card other, Card aura,
                            SpellAbility response, SpellAbility threat, List<Card> mana) {}

    private Position position(String responseName, String threatName, boolean voice, boolean withMana) {
        MyRandom.setRandom(new Random(20261225055L));
        final Game game = initAndCreateGame();
        final Player us = game.getPlayers().get(1), enemy = game.getPlayers().get(0);
        us.setTeam(0); enemy.setTeam(1);
        final Card victim = addCard("Runeclaw Bear", us), other = addCard("Silvercoat Lion", us);
        final Card aura = addCardToZone(responseName, us, ZoneType.Hand);
        final List<Card> mana = withMana ? addCards("Plains", responseName.equals("Feather of Flight") ? 2 : 1, us) : List.of();
        addCards("Swamp", 3, enemy); addCard("Island", enemy); addCard("Forest", enemy); addCard("Mountain", enemy); addCards("Plains", 2, enemy);
        if (voice) addCard("Voice of Victory", enemy);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, enemy);
        game.getAction().checkStateEffects(true);
        SpellAbility hostile = null;
        if (threatName != null) {
            final Card spell = addCardToZone(threatName, enemy, ZoneType.Hand);
            hostile = spell.getFirstSpellAbility(); hostile.setActivatingPlayer(enemy);
            if (hostile.usesTargeting()) {
                Assert.assertTrue(hostile.canTarget(victim)); hostile.getTargets().add(victim);
            }
            Assert.assertTrue(ComputerUtil.playStack(hostile, enemy, game), "Enemy's actual spell could not be paid/cast");
            // Capture the existing unsafe-target marker used by ordinary pump selection.
            victim.setSVar("Targeting", "Dies");
        }
        SpellAbility response = aura.getFirstSpellAbility(); response.setActivatingPlayer(us);
        return new Position(game, us, enemy, victim, other, aura, response, hostile, mana);
    }

    private AiPlayDecision canPlay(Position p) {
        return ((PlayerControllerAi) p.us().getController()).getAi().canPlaySa(p.response());
    }

    private void saveFrom(String hostileName) {
        Position p = position("Shardmage's Rescue", hostileName, false, true);
        Assert.assertEquals(canPlay(p), AiPlayDecision.WillPlay, "Native attach AI declined response to " + hostileName);
        Assert.assertSame(p.response().getTargetCard(), p.victim(), "Choose actual threatened creature, not a different buff target");
        var choices = p.us().getController().chooseSpellAbilityToPlay();
        Assert.assertNotNull(choices, "Native choice declined verified response");
        SpellAbility actual = choices.stream().filter(a -> a.getHostCard().getName().equals("Shardmage's Rescue")).findFirst().orElseThrow();
        Assert.assertSame(actual.getTargetCard(), p.victim());
        Assert.assertTrue(ComputerUtil.playStack(actual, p.us(), p.game()), "Native payment/cast failed");
        Assert.assertTrue(p.mana().get(0).isTapped(), "Rescue must actually pay mana");
        p.game().getStack().resolveStack();
        Assert.assertTrue(p.victim().hasKeyword(Keyword.HEXPROOF));
        Assert.assertFalse(p.victim().canBeTargetedBy(p.game().getStack().peekAbility()));
        p.game().getStack().resolveStack();
        Assert.assertTrue(p.victim().isInPlay(), "Targeted hostile spell must fizzle without removing creature");
        Assert.assertTrue(p.other().isInPlay());
        System.out.println("ATTACH_PROTECTION_PASS " + hostileName + " -> exact victim survives");
    }

    @Test public void savesFromMurder() { saveFrom("Murder"); }
    @Test public void savesFromUnsummon() { saveFrom("Unsummon"); }
    @Test public void savesFromLethalShock() { saveFrom("Shock"); }
    @Test public void savesFromLethalPump() { saveFrom("Disfigure"); }

    private void notForcedOntoVictim(Position p) {
        final AiPlayDecision decision = canPlay(p);
        Assert.assertTrue(decision != AiPlayDecision.WillPlay || p.response().getTargetCard() != p.victim(),
                "No fabricated protection response");
        System.out.println("ATTACH_NEGATIVE_PASS " + p.aura().getName() + " vs " + (p.threat() == null ? "empty" : p.threat().getHostCard().getName()) + " decision=" + decision);
    }
    @Test public void featherDoesNotProtectFromMurder() { notForcedOntoVictim(position("Feather of Flight", "Murder", false, true)); }
    @Test public void doesNotProtectAgainstUntargetedWipe() { notForcedOntoVictim(position("Shardmage's Rescue", "Day of Judgment", false, true)); }
    @Test public void doesNotProtectAgainstBeneficialTarget() { notForcedOntoVictim(position("Shardmage's Rescue", "Giant Growth", false, true)); }
    @Test public void alreadyIllegalTargetNeedsNoFurtherProtection() {
        Position p = position("Shardmage's Rescue", "Murder", false, true);
        Card existing = addCard("Alpha Authority", p.us()); existing.attachToEntity(p.victim(), null);
        p.game().getAction().checkStateEffects(true);
        Assert.assertTrue(p.victim().hasKeyword(Keyword.HEXPROOF));
        Assert.assertFalse(p.victim().canBeTargetedBy(p.game().getStack().peekAbility()));
        notForcedOntoVictim(p);
    }
    @Test public void noHostileStackDoesNotForceEarlyCast() {
        Position p = position("Shardmage's Rescue", null, false, true);
        Assert.assertNotEquals(canPlay(p), AiPlayDecision.WillPlay);
    }
    @Test public void opponentVoicePreventsCasting() {
        Position p = position("Shardmage's Rescue", "Murder", true, true);
        Assert.assertFalse(p.response().checkRestrictions(p.us()));
        List<SpellAbility> choices = p.us().getController().chooseSpellAbilityToPlay();
        Assert.assertTrue(choices == null || choices.stream().noneMatch(a -> a.getHostCard() == p.aura()));
    }
    @Test public void insufficientManaPreventsCasting() {
        Position p = position("Shardmage's Rescue", "Murder", false, false);
        Assert.assertFalse(ComputerUtilCost.canPayCost(p.response(), p.us(), false));
        List<SpellAbility> choices = p.us().getController().chooseSpellAbilityToPlay();
        Assert.assertTrue(choices == null || choices.stream().noneMatch(a -> a.getHostCard() == p.aura()));
    }
}
