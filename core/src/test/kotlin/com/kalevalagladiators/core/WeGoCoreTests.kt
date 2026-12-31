package com.kalevalagladiators.core

import com.kalevalagladiators.core.ai.TacticalWeGoAi
import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.combat.WeGoResolver
import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.meta.DynastyManager
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.ArmorWeight
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.EquipmentLoadout
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.InjurySeverity
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.core.model.ItemTier
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.RosterGladiator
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
        // Clear line in open center (20x20 => 60x60 sub-grid)
        val clear = LineOfSight.evaluate(SubCell(30, 48), SubCell(30, 38), arena, config)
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
        // Verify all 12 classes (each with 4 skills), 6 races, and 5 20x20 arenas exist
        assertEquals(12, DefaultContentRegistry.classes.size)
        assertTrue("All 12 classes should have 4 abilities", DefaultContentRegistry.classes.values.all { it.abilityIds.size == 4 })
        assertEquals(6, DefaultContentRegistry.races.size)
        assertEquals(5, DefaultContentRegistry.arenas.size)
        assertEquals(20, arena.majorGridWidth)
        assertEquals(60, config.subGridWidth)
    }

    @Test
    fun `ItemCatalog provides 4 clothing slots x 3 weights x 5 Kalevala tiers and applies loadout stats`() {
        val clothingSlots = listOf(EquipSlot.HELMET, EquipSlot.CHEST, EquipSlot.LEGS, EquipSlot.BOOTS)
        val armors = ItemCatalog.allItems.filter { it.slot.isClothingArmor }
        assertEquals("Should have 4 clothing slots x 3 weights x 5 tiers = 60 armor items", 60, armors.size)
        for (slot in clothingSlots) {
            for (w in ArmorWeight.entries) {
                for (t in ItemTier.entries) {
                    assertTrue("Missing armor for $slot $w $t", armors.any { it.slot == slot && it.armorWeight == w && it.tier == t })
                }
            }
        }

        val loadout = EquipmentLoadout(
            weaponId = "wpn_birch_rune_staff",  // +10% magic dmg, +4 Väkijuoma
            offhandId = "off_kantele_focus",    // +12% magic dmg, +6 Väkijuoma
            helmetId = "helm_light_t5",         // Light Mahti Helm
            chestId = "chest_heavy_t5",         // Heavy Mahti Chest (+10 Armor)
            legsId = "legs_medium_t3",
            bootsId = "boots_light_t4",         // +1 Move
            scrollId = "scr_frost_nova"         // Grants Frost Nova AoE
        )
        val bare = GladiatorFactory.create("b1", "Väinö", RaceId.WATER_KIN, ClassId.RUNE_SINGER, TeamSide.PLAYER, SubCell(30, 50))
        val geared = GladiatorFactory.create("g1", "Väinö", RaceId.WATER_KIN, ClassId.RUNE_SINGER, TeamSide.PLAYER, SubCell(30, 50), loadout = loadout)

        assertTrue("Full 4-piece clothing armor should boost armor significantly", geared.baseArmor >= bare.baseArmor + 15)
        assertTrue("Magic damage multiplier should reflect staff + kantele + mythic light helmet", geared.magicDamageMultiplier >= 1.30f)
        assertTrue("Equipped scroll should grant Frost Nova ability", AbilityId.FROST_SHARD_AOE in geared.abilityIds)
        assertTrue("Light T4 boots should add movement", geared.moveRangeSubCells > bare.moveRangeSubCells)

        // Verify Long-Press Ability Inspector lists active modifiers
        val frostDef = DefaultContentRegistry.abilities.getValue(AbilityId.FROST_SHARD_AOE)
        val breakdown = resolver.inspectAbility(geared, frostDef, config)
        assertTrue("Breakdown should report Magic Power modifier", breakdown.activeModifiers.any { it.contains("Magic Power") })
    }

    @Test
    fun `fatal blow records negative overkill HP and knockout injury severity`() {
        val crusher = GladiatorFactory.create(
            "p1", "Kullervo", RaceId.NORTHBORN, ClassId.BEAR_BERSERKER, TeamSide.PLAYER, SubCell(24, 24),
            loadout = EquipmentLoadout(weaponId = "wpn_mahti_greataxe")
        )
        val victim = GladiatorFactory.create("e1", "Target", RaceId.KALEVA_HUMAN, ClassId.RUNE_SINGER, TeamSide.ENEMY, SubCell(24, 22))
            .copy(hp = 4)
        val state = BattleState(arena = arena, gladiators = listOf(crusher, victim))

        val res = resolver.resolve(
            state = state,
            playerOrders = TurnOrders(1, mapOf("p1" to GladiatorOrder("p1", AbilityId.LONG_SPEAR_THRUST, targetUnitId = "e1"))),
            enemyOrders = TurnOrders(1, mapOf("e1" to GladiatorOrder("e1"))),
            rng = SeededRng(3L)
        )

        val fallen = res.nextState.gladiatorById("e1")!!
        assertFalse("Victim should be defeated", fallen.isAlive)
        assertTrue("Finishing blow should push HP below 0 to show overkill (${fallen.hp})", fallen.hp < 0)
        assertNotNull("Fatal blow summary should be recorded", fallen.lastFatalBlowEn)
        assertTrue("Injury severity should be assigned on knockout", fallen.battleInjurySeverity != InjurySeverity.NONE)
    }

    @Test
    fun `DynastyManager handles 24-cycle year end aging, retirement with 50 pct gear gold + Legacy, and division promotion`() {
        val mgr = DynastyManager(config)
        val rng = SeededRng(99L)
        var dyn = mgr.createNewDynasty(rng)
        assertEquals(1000, dyn.gold)
        assertEquals(10, dyn.division)

        // Put a 39-year-old Kaleva Human (retires at 40) with valuable gear into the roster, and jump to Cycle 24!
        val veteran = RosterGladiator(
            id = "vet_1",
            name = "Old Väinö",
            raceId = RaceId.KALEVA_HUMAN,
            classId = ClassId.RUNE_SINGER,
            age = 39,
            activeInSquad = false,
            loadout = EquipmentLoadout(weaponId = "wpn_sampo_scepter", chestId = "chest_heavy_t5")
        )
        // Give player top points in Division 10 to trigger promotion to Division 9
        val boostedTable = dyn.leagueTable.map { if (it.isPlayer) it.copy(wins = 10, points = 30) else it.copy(points = 6) }
        dyn = dyn.copy(
            cycle = 24,
            roster = dyn.roster + veteran,
            leagueTable = boostedTable
        )

        val goldBefore = dyn.gold
        val (nextYearDyn, notes) = mgr.advanceCycle(dyn, rng)

        assertEquals(2, nextYearDyn.year)
        assertEquals(1, nextYearDyn.cycle)
        assertEquals("Top team in Div 10 should promote to Div 9", 9, nextYearDyn.division)
        assertFalse("Retired veteran should leave active roster", nextYearDyn.roster.any { it.id == "vet_1" })
        assertEquals("Retiring veteran should leave 1 permanent Guild Legacy", 1, nextYearDyn.legacies.size)
        assertTrue("Gold should increase from 50% gear payout + promotion prize", nextYearDyn.gold > goldBefore + 700)
        assertTrue("Chronicle notes should announce retirement & promotion", notes.any { it.contains("RETIREMENT") } && notes.any { it.contains("PROMOTED") })
    }

    @Test
    fun `AoE fire spell shatters destructible timber cover and frees sub-cells`() {
        // log_center in Village Ring is at major tile (9,9) => center sub-cell (28,28), destructible with 30 HP
        val mage = GladiatorFactory.create(
            "p1", "Ilma", RaceId.WATER_KIN, ClassId.FROST_FIRE_SORCERER, TeamSide.PLAYER, SubCell(28, 36),
            loadout = EquipmentLoadout(weaponId = "wpn_sampo_scepter")
        )
        val foe = GladiatorFactory.create("e1", "Foe", RaceId.KALEVA_HUMAN, ClassId.SHIELDBEARER, TeamSide.ENEMY, SubCell(28, 10))
        var state = BattleState(arena = arena, gladiators = listOf(mage, foe))
        val logCenter = SubCell(28, 28)
        assertTrue("Log center should initially be blocked", logCenter in state.obstacleSubCells())

        // Cast Ilmarinen's Spark twice at the timber log to shatter it
        var destroyed = false
        for (turn in 1..2) {
            val res = resolver.resolve(
                state = state,
                playerOrders = TurnOrders(turn, mapOf("p1" to GladiatorOrder("p1", AbilityId.FORGE_FLAME_AOE, targetCell = logCenter))),
                enemyOrders = TurnOrders(turn, mapOf("e1" to GladiatorOrder("e1"))),
                rng = SeededRng(turn.toLong() + 50L)
            )
            if (res.events.any { it is BattleEvent.ObstacleDestroyed }) destroyed = true
            state = res.nextState
        }
        assertTrue("Destructible timber log should shatter after AoE fire hits", destroyed)
        assertFalse("Shattered log sub-cells should become walkable", logCenter in state.obstacleSubCells())
    }
}
