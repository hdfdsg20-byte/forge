package forge.ai.simulation;

import java.lang.reflect.Method;
import java.util.List;

import forge.ai.ComputerUtilAbility;
import forge.ai.ComputerUtilCost;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/** Exercise the actual opponent-turn lookahead rather than a manually constructed response stack. */
public class FlatMonteCarloNextTurnPriorityTest extends FlatMcTestBase {
    private void runLookahead(boolean enabled) throws Exception {
        runLookahead(enabled, false);
    }

    private void runLookahead(boolean enabled, boolean castLegalAura) throws Exception {
        final FlatMonteCarloPicker.Config cfg = new FlatMonteCarloPicker.Config();
        cfg.opponentResponses = enabled;
        final Class<?> candidate = Class.forName("forge.ai.simulation.FlatMonteCarloPicker$Candidate");
        final Method method = FlatMonteCarloPicker.class.getDeclaredMethod("withOpponentTurn",
                Game.class, Player.class, candidate, FlatMonteCarloPicker.Config.class, int.class, long.class);
        method.setAccessible(true);
        final PlayerControllerAi actor = new PlayerControllerAi(game, opp, opp.getLobbyPlayer()) {
            @Override
            public List<SpellAbility> chooseSpellAbilityToPlay() {
                if (removal != null && hasCard(opp, ZoneType.Hand, removal) && game.getStack().isEmpty()) {
                    final SpellAbility sa = removal.getFirstSpellAbility();
                    sa.setActivatingPlayer(opp);
                    sa.resetTargets();
                    sa.getTargets().add(bears);
                    if (sa.canPlay()) {
                        return List.of(sa);
                    }
                }
                return null;
            }
        };
        final PlayerControllerAi responder = new PlayerControllerAi(game, ai, ai.getLobbyPlayer()) {
            @Override
            public List<SpellAbility> chooseSpellAbilityToPlay() {
                if (!game.getStack().isEmpty() && game.getStack().peekAbility().getHostCard().getName().equals("Murder")) {
                    offered++;
                    if (hasCard(ai, ZoneType.Hand, protection)) {
                        final SpellAbility sa = protection.getFirstSpellAbility();
                        sa.setActivatingPlayer(ai);
                        sa.resetTargets();
                        sa.getTargets().add(bears);
                        if (ComputerUtilAbility.checkRestrictions(sa, ai) && sa.canPlay()
                                && ComputerUtilCost.canPayCost(sa, ai, false)) {
                            legal++;
                            if (castLegalAura) {
                                return List.of(sa);
                            }
                        }
                    }
                }
                return super.chooseSpellAbilityToPlay();
            }
        };
        responder.getAi().setUseSimulation(null);
        final Exception[] failure = { null };
        opp.runWithController(() -> ai.runWithController(() -> {
            try {
                method.invoke(null, game, ai, null, cfg, 1, 0L);
            } catch (Exception e) {
                failure[0] = e;
            }
        }, responder), actor);
        if (failure[0] != null) {
            throw failure[0];
        }
        assertEquals(game.getPhaseHandler().getPlayerTurn(), opp, "opponent next turn");
        if (removal != null) {
            assertEquals(opp.getCardsIn(ZoneType.Graveyard).size(), 1, "Murder resolves or fizzles");
        }
    }

    private static boolean hasCard(final Player player, final ZoneType zone, final Card card) {
        return player.getCardsIn(zone).stream().anyMatch(c -> c.getId() == card.getId());
    }

    private int offered;
    private int legal;
    private Card bears;
    private Card protection;
    private Card removal;

    private void prepare(String spell, boolean mana, boolean hasRemoval) {
        offered = legal = 0;
        removal = null;
        setUpGame();
        bears = put("Grizzly Bears", ai, ZoneType.Battlefield);
        protection = put(spell, ai, ZoneType.Hand);
        Card plains = put("Plains", ai, ZoneType.Battlefield);
        if (!mana) {
            plains.setTapped(true);
        }
        put("Swamp", 3, opp, ZoneType.Battlefield);
        if (hasRemoval) {
            removal = put("Murder", opp, ZoneType.Hand);
        }
        put("Swamp", 10, opp, ZoneType.Library);
        put("Plains", 10, ai, ZoneType.Library);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        ((PlayerControllerAi) opp.getController()).getAi().setUseSimulation(null);
    }

    @Test
    public void nextTurnRemovalCanBeAnswered() throws Exception {
        prepare("Gods Willing", true, true);
        runLookahead(true);
        assertTrue(opp.getCardsIn(ZoneType.Graveyard).stream().anyMatch(c -> c.getName().equals("Murder")), "opponent actually casts Murder");
        assertTrue(hasCard(ai, ZoneType.Battlefield, bears), "held protection can answer the opponent's cast");
        assertTrue(hasCard(ai, ZoneType.Graveyard, protection));
        assertTrue(offered > 0);
    }

    @Test
    public void optOutStillResolvesWithoutResponses() throws Exception {
        prepare("Gods Willing", true, true);
        runLookahead(false);
        assertTrue(opp.getCardsIn(ZoneType.Graveyard).stream().anyMatch(c -> c.getName().equals("Murder")));
        assertFalse(hasCard(ai, ZoneType.Battlefield, bears));
        assertTrue(hasCard(ai, ZoneType.Hand, protection));
        assertEquals(offered, 0);
    }

    @Test
    public void tappedManaCannotProtect() throws Exception {
        prepare("Gods Willing", false, true);
        runLookahead(true);
        assertTrue(opp.getCardsIn(ZoneType.Graveyard).stream().anyMatch(c -> c.getName().equals("Murder")));
        assertFalse(hasCard(ai, ZoneType.Battlefield, bears));
        assertTrue(hasCard(ai, ZoneType.Hand, protection));
    }

    @Test
    public void noRemovalDoesNotSpendProtectionPreemptively() throws Exception {
        prepare("Shardmage's Rescue", true, false);
        runLookahead(true);
        assertTrue(hasCard(ai, ZoneType.Battlefield, bears));
        assertTrue(hasCard(ai, ZoneType.Hand, protection));
    }

    @Test
    public void nativeHeuristicUsesFlashAuraToSaveCreatureOnNextTurn() throws Exception {
        prepare("Shardmage's Rescue", true, true);
        runLookahead(true);
        assertTrue(offered > 0);
        assertTrue(legal > 0);
        assertTrue(hasCard(ai, ZoneType.Battlefield, bears), "native AttachAi protects the victim");
        assertTrue(hasCard(ai, ZoneType.Battlefield, protection), "the flash aura was actually cast");
    }

    @Test
    public void flashAuraCanProtectAgainstNextTurnRemoval() throws Exception {
        prepare("Shardmage's Rescue", true, true);
        runLookahead(true, true);
        assertTrue(opp.getCardsIn(ZoneType.Graveyard).stream().anyMatch(c -> c.getName().equals("Murder")));
        assertTrue(hasCard(ai, ZoneType.Battlefield, bears));
        assertTrue(hasCard(ai, ZoneType.Battlefield, protection));
        assertTrue(legal > 0);
    }

    @Test
    public void enemyVoiceForbidsFlashResponse() throws Exception {
        prepare("Shardmage's Rescue", true, true);
        put("Voice of Victory", opp, ZoneType.Battlefield);
        game.getAction().checkStateEffects(true);
        runLookahead(true, true);
        assertTrue(offered > 0, "priority is still offered even if the spell is forbidden");
        assertEquals(legal, 0, "Voice stops casting on the opponent's turn");
        assertFalse(hasCard(ai, ZoneType.Battlefield, bears));
        assertTrue(hasCard(ai, ZoneType.Hand, protection));
    }
}
