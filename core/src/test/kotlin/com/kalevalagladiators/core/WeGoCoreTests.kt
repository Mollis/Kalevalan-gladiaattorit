package com.kalevalagladiators.core

import com.kalevalagladiators.core.ai.TacticalWeGoAi
import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.combat.WeGoResolver
import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TurnOrders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeGoCoreTests {

    private val config = GameConfig()
    private val arena = DefaultContentRegistry.arenas.first() // Village Ring
    private val resolver = WeGoResolver()

    @Test
    fun `two characters can share same 3x3 major tile while keeping 1 empty sub-cell gap`() {
        val cornerA = SubCell(9, 9)   // Major tile (3,3), top-left sub-cell
        val cornerB = SubCell(11, 11) // Major tile (3,3), bottom-right sub-cell
        assertEquals(cornerA.toMajorTile(), cornerB.toMajorTile())
        assertTrue(GridMath.hasValidSeparation(cornerA, 1, cornerB, 1, config))

        val tooClose = SubCell(10, 10) // Adjacent sub-cell (0 empty cells between)
        assertFalse(GridMath.hasValidSeparation(cornerA, 1, tooClose, 1, config))
    }

    @Test
    fun `multi-ray LoS detects clear sight, partial pillar cover, and full block`() {
        // Clear line in open center
        val clear = LineOfSight.evaluate(SubCell(21, 30), SubCell(21, 15), arena, config)
        assertEquals(1.0f, clear.visibilityRatio, 0.01f)
        assertTrue(clear.hasLineOfSight)

        // Pillar at major tile (4,5) occupies sub-cells x=12..14, y=15..17
        val blocked = LineOfSight.evaluate(SubCell(13, 25), SubCell(13, 10), arena, config)
        assertFalse(blocked.hasLineOfSight)
        assertTrue(blocked.blockingObstacleIds.contains("pillar_nw"))
        assertTrue("Single pillar should still allow miraculous Needle-Eye Crit", blocked.allowsNeedleEyeCrit)

        // Grazing edge of pillar => partial cover!
        val partial = LineOfSight.evaluate(SubCell(15, 22), SubCell(14, 12), arena, config)
        assertTrue("Grazing pillar should produce partial visibility", partial.visibilityRatio in 0.05f..0.95f)
        assertTrue(partial.hitChanceMultiplier < 1.0f)
    }

    @Test
    fun `2H Spearwarden hits at 4 sub-cells while short melee misses at 4 sub-cells`() {
        val spear = GladiatorFactory.create("p1", "Ilmari", RaceId.KALEVA_HUMAN, ClassId.SPEARWARDEN, TeamSide.PLAYER, SubCell(24, 24))
        val short = GladiatorFactory.create("e1", "Turo", RaceId.KALEVA_HUMAN, ClassId.SHIELDBEARER, TeamSide.ENEMY, SubCell(24, 20))
        val state = BattleState(arena = arena, gladiators = listOf(spear, short))

        val res = resolver.resolve(
            state = state,
            playerOrders = TurnOrders(1, mapOf("p1" to GladiatorOrder("p1", AbilityId.LONG_SPEAR_THRUST, targetUnitId = "e1"))),
            enemyOrders = TurnOrders(1, mapOf("e1" to GladiatorOrder("e1", AbilityId.MELEE_STRIKE, targetUnitId = "p1"))),
            rng = SeededRng(42L)
        )

        val shortAttack = res.events.filterIsInstance<BattleEvent.AttackResolved>().first { it.attackerId == "e1" }
        assertFalse("Short 1H melee must be out of reach at 4 sub-cells", shortAttack.hit)
        assertTrue(shortAttack.summaryEn.contains("out of reach"))

        val spearAttack = res.events.filterIsInstance<BattleEvent.AttackResolved>().first { it.attackerId == "p1" }
        assertTrue("2H spear thrust should be within reach at 4 sub-cells", spearAttack.summaryEn.contains("hits") || !spearAttack.summaryEn.contains("out of reach"))
    }

    @Test
    fun `short-weapon Parry and Step-In closes inside 2H reach and shoves opponent`() {
        val skirmisher = GladiatorFactory.create("p1", "Ahti", RaceId.FOREST_KIN, ClassId.BLADE_SKIRMISHER, TeamSide.PLAYER, SubCell(24, 24))
        val spear = GladiatorFactory.create("e1", "Kullervo", RaceId.NORTHBORN, ClassId.SPEARWARDEN, TeamSide.ENEMY, SubCell(24, 20))
        val state = BattleState(arena = arena, gladiators = listOf(skirmisher, spear))

        val res = resolver.resolve(
            state = state,
            playerOrders = TurnOrders(1, mapOf("p1" to GladiatorOrder("p1", AbilityId.PARRY_STEP_IN_SHOVE, targetUnitId = "e1"))),
            enemyOrders = TurnOrders(1, mapOf("e1" to GladiatorOrder("e1", AbilityId.LONG_SPEAR_THRUST, targetUnitId = "p1"))),
            rng = SeededRng(7L)
        )

        val parryEvent = res.events.filterIsInstance<BattleEvent.ParryStepIn>().firstOrNull()
        assertNotNull("Parry+Step-In event should trigger", parryEvent)
        val updatedSkirmisher = res.nextState.gladiatorById("p1")!!
        assertTrue("Skirmisher should step closer toward target", updatedSkirmisher.position.y < 24)
    }

    @Test
    fun `Phase 2 simultaneous collision resolves heavy knockdown or agile dodge and crit trip`() {
        val heavyDwarf = GladiatorFactory.create("p1", "Seppo", RaceId.FORGE_DWARF, ClassId.SHIELDBEARER, TeamSide.PLAYER, SubCell(24, 26))
        val nimbleElf = GladiatorFactory.create("e1", "Mielikki", RaceId.FOREST_KIN, ClassId.BLADE_SKIRMISHER, TeamSide.ENEMY, SubCell(24, 20))
        val state = BattleState(arena = arena, gladiators = listOf(heavyDwarf, nimbleElf))

        val pPath = GridMath.plotDragPath(heavyDwarf.position, SubCell(24, 21), 6, 1, state.obstacleSubCells(), config)
        val ePath = GridMath.plotDragPath(nimbleElf.position, SubCell(24, 25), 8, 1, state.obstacleSubCells(), config)

        val res = resolver.resolve(
            state = state,
            playerOrders = TurnOrders(1, mapOf("p1" to GladiatorOrder("p1", movePath = pPath))),
            enemyOrders = TurnOrders(1, mapOf("e1" to GladiatorOrder("e1", movePath = ePath))),
            rng = SeededRng(100L)
        )

        val collision = res.events.filterIsInstance<BattleEvent.CollisionOccurred>().firstOrNull()
        assertNotNull("Crossing paths on same corridor must trigger a Phase 2 collision", collision)
        val u1 = res.nextState.gladiatorById("p1")!!
        val u2 = res.nextState.gladiatorById("e1")!!
        assertTrue("Post-collision spacing rule must still hold", GridMath.hasValidSeparation(u1.position, 1, u2.position, 1, config))
    }

    @Test
    fun `Runolaulu escalates to Mahtisae across turns and triggers INT telegraph warning`() {
        val singer = GladiatorFactory.create("p1", "Väinö", RaceId.WATER_KIN, ClassId.RUNE_SINGER, TeamSide.PLAYER, SubCell(24, 34))
        val priest = GladiatorFactory.create("e1", "Tapio Priest", RaceId.WATER_KIN, ClassId.BATTLE_PRIEST, TeamSide.ENEMY, SubCell(24, 14))
        val brute = GladiatorFactory.create("e2", "Hiisi Brute", RaceId.NORTHBORN, ClassId.BEAR_BERSERKER, TeamSide.ENEMY, SubCell(22, 18))
        var state = BattleState(arena = arena, gladiators = listOf(singer, priest, brute))

        var sawTelegraph = false
        for (turn in 1..3) {
            val res = resolver.resolve(
                state = state,
                playerOrders = TurnOrders(turn, mapOf("p1" to GladiatorOrder("p1", AbilityId.UKKO_VERSE))),
                enemyOrders = TurnOrders(turn, mapOf("e1" to GladiatorOrder("e1"), "e2" to GladiatorOrder("e2"))),
                rng = SeededRng(turn.toLong() + 1L)
            )
            if (res.events.any { it is BattleEvent.TelegraphWarning }) sawTelegraph = true
            state = res.nextState
        }

        val finalSinger = state.gladiatorById("p1")!!
        assertEquals("Sustained Runolaulu should escalate to Mahtisäe (Verse 3)", 3, finalSinger.activeVerse?.verseLevel)
        assertTrue("High-INT Battle-Priest should trigger at least one telegraph warning over 3 turns", sawTelegraph)
    }

    @Test
    fun `TacticalWeGoAi produces valid orders for 3v3 clash without crashing`() {
        val pUnits = listOf(
            GladiatorFactory.create("p1", "Aino", RaceId.KALEVA_HUMAN, ClassId.SHIELDBEARER, TeamSide.PLAYER, arena.playerSpawns[0]),
            GladiatorFactory.create("p2", "Lemmi", RaceId.FOREST_KIN, ClassId.LONGBOW_MARKSMAN, TeamSide.PLAYER, arena.playerSpawns[1]),
            GladiatorFactory.create("p3", "Ilma", RaceId.WATER_KIN, ClassId.RUNE_SINGER, TeamSide.PLAYER, arena.playerSpawns[2])
        )
        val eUnits = listOf(
            GladiatorFactory.create("e1", "Louhi Guard", RaceId.FORGE_DWARF, ClassId.BEAR_BERSERKER, TeamSide.ENEMY, arena.enemySpawns[0]),
            GladiatorFactory.create("e2", "Pohja Hunter", RaceId.HIISI_BLOODED, ClassId.WOODSMAN_HUNTER, TeamSide.ENEMY, arena.enemySpawns[1]),
            GladiatorFactory.create("e3", "North Priest", RaceId.WATER_KIN, ClassId.BATTLE_PRIEST, TeamSide.ENEMY, arena.enemySpawns[2])
        )

        var state = BattleState(arena = arena, gladiators = pUnits + eUnits)
        val ai = TacticalWeGoAi()
        val rng = SeededRng(2026L)

        // Simulate 6 full WeGo turns of 3v3 AI vs AI
        for (i in 1..6) {
            if (state.status != com.kalevalagladiators.core.model.BattleStatus.PLANNING) break
            val pOrders = ai.planTurn(state, TeamSide.PLAYER, rng)
            val eOrders = ai.planTurn(state, TeamSide.ENEMY, rng)
            state = resolver.resolve(state, pOrders, eOrders, rng).nextState
        }

        assertTrue("Battle should have progressed past Turn 1", state.turnNumber > 1 || state.status != com.kalevalagladiators.core.model.BattleStatus.PLANNING)
        // Verify all 12 classes and 6 races exist in registry
        assertEquals(12, DefaultContentRegistry.classes.size)
        assertEquals(6, DefaultContentRegistry.races.size)
    }
}
