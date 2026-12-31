package com.kalevalagladiators.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalevalagladiators.BattleController
import com.kalevalagladiators.CampTab
import com.kalevalagladiators.MatchSize
import com.kalevalagladiators.core.model.ArmorWeight
import com.kalevalagladiators.core.model.CalendarEventType
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.InjurySeverity
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.core.model.ItemDefinition
import com.kalevalagladiators.core.model.RosterGladiator
import com.kalevalagladiators.core.model.TrainableStat
import com.kalevalagladiators.ui.theme.KalevalaColors
import kotlin.math.roundToInt

@Composable
fun SkirmishSetupScreen(controller: BattleController) {
    val dyn = controller.dynasty
    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0A0F16), KalevalaColors.DeepNight, Color(0xFF14110E))
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Header: Title, Calendar (Year / Cycle / Division) & Gold Treasury
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GLADIATORS OF KALEVALA",
                        color = KalevalaColors.BrightGold,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "Y${dyn.year} • Cycle ${dyn.cycle}/24 (${dyn.monthNameEn().substringBefore(' ')}) • ${dyn.divisionLabelEn()}",
                        color = KalevalaColors.RuneCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.BurnishedGold.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, KalevalaColors.BrightGold)
                ) {
                    Text(
                        text = "${dyn.gold} Gold",
                        color = KalevalaColors.BrightGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Scrollable Dynasty Tabs: League | Roster | Armory | Shop | Tavern | Legacies
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CampTab.entries) { tab ->
                    val selected = controller.activeCampTab == tab
                    val label = when (tab) {
                        CampTab.ROSTER -> "Roster (${dyn.roster.size}/9)"
                        CampTab.ARMORY -> if (dyn.stashItemIds.isNotEmpty()) "Armory (${dyn.stashItemIds.size})" else "Armory"
                        CampTab.LEGACIES -> if (dyn.legacies.isNotEmpty()) "Legacies (${dyn.legacies.size})" else "Legacies"
                        else -> tab.labelEn
                    }
                    Surface(
                        modifier = Modifier.clickable { controller.activeCampTab = tab },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) KalevalaColors.BurnishedGold.copy(alpha = 0.24f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) KalevalaColors.BrightGold else KalevalaColors.SlatePanel
                        )
                    ) {
                        Text(
                            text = label,
                            color = if (selected) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            val toast = controller.campToast
            if (toast != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.SlatePanel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { controller.campToast = null }
                ) {
                    Text(
                        text = toast,
                        color = KalevalaColors.RuneCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Tab Content
            Box(modifier = Modifier.weight(1f)) {
                when (controller.activeCampTab) {
                    CampTab.LEAGUE -> LeagueCalendarTab(controller)
                    CampTab.ROSTER -> RosterTab(controller)
                    CampTab.ARMORY -> ArmoryTab(controller)
                    CampTab.SHOP -> ShopTab(controller)
                    CampTab.TAVERN -> TavernTab(controller)
                    CampTab.LEGACIES -> LegaciesTab(controller)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Action Bar: Advance 2 Weeks + Fight League/Arena CTA
            val isMatchCycle = dyn.currentCycleEvent() == CalendarEventType.LEAGUE_MATCH && !dyn.matchPlayedThisCycle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { controller.advanceCalendarCycle() },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KalevalaColors.RuneCyan)
                ) {
                    Text(
                        text = "+2 Weeks",
                        color = KalevalaColors.RuneCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Button(
                    onClick = { controller.startBattle(isLeagueMatch = isMatchCycle) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMatchCycle) KalevalaColors.ForestEmerald else KalevalaColors.BurnishedGold,
                        contentColor = Color(0xFF101418)
                    )
                ) {
                    Text(
                        text = if (isMatchCycle) "FIGHT LEAGUE MATCH!" else "ENTER EXHIBITION ARENA",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        letterSpacing = 0.7.sp
                    )
                }
            }
        }

        // Character Sheet Modal (accessible from Roster & Armory!)
        val sheet = controller.characterSheetModal
        if (sheet != null) {
            CharacterSheetDialog(sheet = sheet, onDismiss = { controller.dismissCharacterSheet() })
        }
    }
}

@Composable
private fun LeagueCalendarTab(controller: BattleController) {
    val dyn = controller.dynasty
    val event = dyn.currentCycleEvent()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        // Current Bi-Weekly Calendar Card
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KalevalaColors.ForgedIron,
                border = BorderStroke(1.dp, KalevalaColors.RuneCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "YEAR ${dyn.year} • ${dyn.monthNameEn()}",
                            color = KalevalaColors.BrightGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Cycle ${dyn.cycle} / 24",
                            color = KalevalaColors.RuneCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    val statusTag = if (event == CalendarEventType.LEAGUE_MATCH && dyn.matchPlayedThisCycle) {
                        "League Match Completed — Tap +2 Weeks to continue!"
                    } else {
                        "Current Event: ${event.labelEn}"
                    }
                    Text(statusTag, color = KalevalaColors.ParchmentText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Active Healthy Squad: ${dyn.activeGladiators().size}/3 • Record: ${dyn.totalWins}W–${dyn.totalLosses}L • Titles: ${dyn.championshipsWon}",
                        color = KalevalaColors.MutedAsh,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Division Standings Table
        item {
            SectionLabel("${dyn.divisionLabelEn().uppercase()} STANDINGS (TOP 2 PROMOTE • BOT 2 RELEGATE)")
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KalevalaColors.ForgedIron,
                border = BorderStroke(1.dp, KalevalaColors.SlatePanel),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    dyn.sortedStandings().forEachIndexed { idx, entry ->
                        val rank = idx + 1
                        val rankColor = when {
                            rank <= 2 -> KalevalaColors.ForestEmerald
                            rank >= dyn.leagueTable.size - 1 && dyn.division < 10 -> KalevalaColors.EnemyTeamCrimson
                            else -> KalevalaColors.MutedAsh
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (entry.isPlayer) KalevalaColors.BurnishedGold.copy(alpha = 0.14f) else Color.Transparent,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("#$rank", color = rankColor, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                Text(
                                    text = entry.name,
                                    color = if (entry.isPlayer) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                    fontWeight = if (entry.isPlayer) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = "${entry.wins}W-${entry.losses}L  ${entry.points} pts",
                                color = KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // Arena Picker (5 Epic 20x20 Kalevala Arenas) & Exhibition Format
        item {
            SectionLabel("BATTLE ARENA (20×20 / 60×60 SUB-GRID)")
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(controller.arenas) { index, arena ->
                    val selected = controller.selectedArenaIndex == index
                    Surface(
                        modifier = Modifier.clickable { controller.selectedArenaIndex = index },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) KalevalaColors.RuneCyan.copy(alpha = 0.16f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) KalevalaColors.RuneCyan else KalevalaColors.SlatePanel)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = arena.displayNameEn,
                                color = if (selected) KalevalaColors.RuneCyan else KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "${arena.obstacles.size} obstacles • ${arena.majorGridWidth}×${arena.majorGridHeight}",
                                color = KalevalaColors.MutedAsh,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("EXHIBITION MATCH SIZE")
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatchSize.entries.forEach { size ->
                    val selected = controller.matchSize == size
                    Surface(
                        modifier = Modifier.weight(1f).clickable { controller.matchSize = size },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) KalevalaColors.BurnishedGold.copy(alpha = 0.22f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(1.dp, if (selected) KalevalaColors.BrightGold else KalevalaColors.SlatePanel)
                    ) {
                        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = size.labelEn,
                                color = if (selected) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RosterTab(controller: BattleController) {
    val dyn = controller.dynasty
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        item {
            SectionLabel("WARBAND ROSTER — ${dyn.activeGladiators().size}/3 ACTIVE · ${dyn.reserveGladiators().size}/6 RESERVE")
        }
        items(dyn.roster) { member ->
            RosterMemberCard(controller = controller, member = member)
        }
    }
}

@Composable
private fun RosterMemberCard(controller: BattleController, member: RosterGladiator) {
    var trainMenuOpen by remember { mutableStateOf(false) }
    val cls = DefaultContentRegistry.classes.getValue(member.classId)
    val race = DefaultContentRegistry.races.getValue(member.raceId)
    val stats = controller.previewRosterStats(member)
    val borderColor = when {
        !member.isAvailableForArena -> KalevalaColors.EnemyTeamCrimson.copy(alpha = 0.6f)
        member.activeInSquad -> KalevalaColors.ForestEmerald.copy(alpha = 0.7f)
        else -> KalevalaColors.SlatePanel
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = KalevalaColors.ForgedIron,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${member.name} • ${cls.displayNameEn}",
                        color = KalevalaColors.ParchmentText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "${race.displayNameEn} • Age ${member.age}/${race.retirementAge} • ${member.wins}W/${member.matchesPlayed}M",
                        color = KalevalaColors.MutedAsh,
                        fontSize = 11.sp
                    )
                }
                val badgeText = when {
                    !member.isAvailableForArena -> member.recoveryLabelEn()
                    member.activeInSquad -> "ACTIVE"
                    else -> "RESERVE"
                }
                val badgeColor = when {
                    !member.isAvailableForArena -> KalevalaColors.EnemyTeamCrimson
                    member.activeInSquad -> KalevalaColors.ForestEmerald
                    else -> KalevalaColors.MutedAsh
                }
                Text(badgeText, color = badgeColor, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
            }

            if (member.injurySeverity == InjurySeverity.BATTLE_SCAR) {
                Text(
                    text = "Scar: ${member.recoveryLabelEn()} (-1 STR/VIT until healed)",
                    color = KalevalaColors.EmberOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "HP ${stats.maxHp} • Armor ${stats.baseArmor} • VJ ${stats.maxVaki} • Move ${stats.moveRangeSubCells} • STR ${stats.str} AGI ${stats.agi} INT ${stats.intel}",
                color = KalevalaColors.RuneCyan,
                fontSize = 10.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactActionPill("Sheet", KalevalaColors.BrightGold) {
                    controller.openRosterCharacterSheet(member)
                }
                CompactActionPill(
                    label = if (member.activeInSquad) "Bench" else "Activate",
                    color = if (member.activeInSquad) KalevalaColors.MutedAsh else KalevalaColors.ForestEmerald,
                    enabled = member.isAvailableForArena
                ) {
                    controller.toggleActiveSquad(member.id)
                }
                Box {
                    CompactActionPill("Train 95g", KalevalaColors.RuneCyan, enabled = member.isAvailableForArena) {
                        trainMenuOpen = true
                    }
                    DropdownMenu(
                        expanded = trainMenuOpen,
                        onDismissRequest = { trainMenuOpen = false },
                        modifier = Modifier.background(KalevalaColors.SlatePanel)
                    ) {
                        TrainableStat.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("+1 ${st.labelEn} (95g)", color = KalevalaColors.ParchmentText, fontSize = 12.sp) },
                                onClick = {
                                    controller.trainGladiator(member.id, st)
                                    trainMenuOpen = false
                                }
                            )
                        }
                    }
                }
                CompactActionPill("Release", KalevalaColors.EmberOrange, enabled = controller.dynasty.roster.size > 1) {
                    controller.releaseGladiator(member.id)
                }
            }
        }
    }
}

@Composable
private fun ArmoryTab(controller: BattleController) {
    val roster = controller.dynasty.roster
    if (roster.isEmpty()) return
    var selectedId by remember { mutableStateOf(roster.first().id) }
    val member = roster.firstOrNull { it.id == selectedId } ?: roster.first()
    val stats = controller.previewRosterStats(member)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        item {
            SectionLabel("SELECT GLADIATOR")
            Spacer(modifier = Modifier.height(5.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(roster) { g ->
                    val active = g.id == member.id
                    Surface(
                        modifier = Modifier.clickable { selectedId = g.id },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) KalevalaColors.PlayerTeamBlue.copy(alpha = 0.22f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) KalevalaColors.PlayerTeamBlue else KalevalaColors.SlatePanel)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(g.name, color = KalevalaColors.ParchmentText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                DefaultContentRegistry.classes.getValue(g.classId).displayNameEn,
                                color = KalevalaColors.MutedAsh,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        // Live Stats + Sheet Button
        item {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = KalevalaColors.ForgedIron,
                border = BorderStroke(1.dp, KalevalaColors.SlatePanel),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${member.name} — Live Gear Stats", color = KalevalaColors.BrightGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(
                            text = "HP ${stats.maxHp} · Armor ${stats.baseArmor} · VJ ${stats.maxVaki} · Move ${stats.moveRangeSubCells} · Wt ${stats.weight}",
                            color = KalevalaColors.ParchmentText,
                            fontSize = 11.sp
                        )
                        val magicPct = ((stats.magicDamageMultiplier - 1f) * 100f).roundToInt()
                        Text(
                            text = "+${stats.weaponBonusDamage} Dmg · +$magicPct% Magic · +${(stats.bonusCritChance * 100).roundToInt()}% Crit",
                            color = KalevalaColors.RuneCyan,
                            fontSize = 10.sp
                        )
                    }
                    CompactActionPill("Sheet", KalevalaColors.BrightGold) {
                        controller.openRosterCharacterSheet(member)
                    }
                }
            }
        }

        // All 7 Equipment Slots (Weapon, Off-Hand, Helmet, Chest, Legs, Boots, Scroll)
        item {
            SectionLabel("7 EQUIPMENT SLOTS (TAP TO UNEQUIP)")
            Spacer(modifier = Modifier.height(5.dp))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                EquipSlot.entries.forEach { eqSlot ->
                    val item = member.loadout.getSlot(eqSlot)?.let { ItemCatalog.byId[it] }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = item != null) { controller.unequipSlot(member.id, eqSlot) },
                        shape = RoundedCornerShape(8.dp),
                        color = KalevalaColors.ForgedIron,
                        border = BorderStroke(1.dp, if (item != null) KalevalaColors.BurnishedGold.copy(alpha = 0.45f) else KalevalaColors.SlatePanel)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${eqSlot.labelEn} (${eqSlot.flavorFi})", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = item?.displayNameEn ?: "— Empty —",
                                    color = if (item != null) KalevalaColors.ParchmentText else KalevalaColors.MutedAsh,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item != null) {
                                    Text(itemStatLine(item), color = KalevalaColors.RuneCyan, fontSize = 10.sp)
                                }
                            }
                            if (item != null) {
                                Text("Unequip", color = KalevalaColors.EmberOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Owned Stash
        item {
            SectionLabel("CAMP STASH (${controller.dynasty.stashItemIds.size}) — EQUIP ON ${member.name.uppercase()}")
        }
        if (controller.dynasty.stashItemIds.isEmpty()) {
            item {
                Text("Stash is empty — buy helmets, chest armor, trousers, boots, weapons, or scrolls in Shop!", color = KalevalaColors.MutedAsh, fontSize = 12.sp)
            }
        } else {
            itemsIndexed(controller.dynasty.stashItemIds) { stashIdx, itemId ->
                val item = ItemCatalog.byId[itemId] ?: return@itemsIndexed
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.SlatePanel,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { controller.equipFromStash(member.id, stashIdx) }
                        ) {
                            Text("${item.displayNameEn} [${item.slot.labelEn}]", color = KalevalaColors.ParchmentText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(itemStatLine(item), color = KalevalaColors.RuneCyan, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactActionPill("Equip", KalevalaColors.ForestEmerald) {
                                controller.equipFromStash(member.id, stashIdx)
                            }
                            CompactActionPill("Sell +${(item.priceGold * 0.5f).roundToInt()}g", KalevalaColors.EmberOrange) {
                                controller.sellStashItem(stashIdx)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopTab(controller: BattleController) {
    var selectedSlot by remember { mutableStateOf(EquipSlot.CHEST) }
    var selectedArmorWeight by remember { mutableStateOf<ArmorWeight?>(null) }

    val filteredItems = remember(selectedSlot, selectedArmorWeight) {
        ItemCatalog.allItems.filter { item ->
            item.slot == selectedSlot &&
                (!selectedSlot.isClothingArmor || selectedArmorWeight == null || item.armorWeight == selectedArmorWeight)
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        // Scrollable 7-Slot Category Chips: Helmet, Chest, Legs, Boots, Weapon, Shield, Scroll
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val orderedSlots = listOf(
                    EquipSlot.HELMET, EquipSlot.CHEST, EquipSlot.LEGS, EquipSlot.BOOTS,
                    EquipSlot.WEAPON, EquipSlot.OFFHAND, EquipSlot.SCROLL
                )
                items(orderedSlots) { slot ->
                    val active = selectedSlot == slot
                    Surface(
                        modifier = Modifier.clickable { selectedSlot = slot },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) KalevalaColors.RuneCyan.copy(alpha = 0.2f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(1.dp, if (active) KalevalaColors.RuneCyan else KalevalaColors.SlatePanel)
                    ) {
                        Text(
                            text = "${slot.labelEn} (${slot.flavorFi})",
                            color = if (active) KalevalaColors.RuneCyan else KalevalaColors.ParchmentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Armor Weight Filter (All / Light / Medium / Heavy) for Helmet, Chest, Legs, Boots
        if (selectedSlot.isClothingArmor) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val weights: List<ArmorWeight?> = listOf(null, ArmorWeight.LIGHT, ArmorWeight.MEDIUM, ArmorWeight.HEAVY)
                    weights.forEach { w ->
                        val active = selectedArmorWeight == w
                        Surface(
                            modifier = Modifier.weight(1f).clickable { selectedArmorWeight = w },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) KalevalaColors.BurnishedGold.copy(alpha = 0.22f) else KalevalaColors.SlatePanel,
                            border = BorderStroke(1.dp, if (active) KalevalaColors.BrightGold else Color.Transparent)
                        ) {
                            Box(modifier = Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = w?.labelEn ?: "All (15)",
                                    color = if (active) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        items(filteredItems) { item ->
            val canAfford = controller.dynasty.gold >= item.priceGold
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KalevalaColors.ForgedIron,
                border = BorderStroke(1.dp, KalevalaColors.SlatePanel),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("T${item.tier.tierNum}", color = KalevalaColors.BrightGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Text(item.displayNameEn, color = KalevalaColors.ParchmentText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text("${item.flavorFi} • ${itemStatLine(item)}", color = KalevalaColors.RuneCyan, fontSize = 11.sp)
                        Text(item.descriptionEn, color = KalevalaColors.MutedAsh, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    CompactActionPill(
                        label = "${item.priceGold}g",
                        color = if (canAfford) KalevalaColors.BurnishedGold else KalevalaColors.MutedAsh,
                        enabled = canAfford
                    ) {
                        controller.buyItem(item.id)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Reset Dynasty Save (New Division 10 · 1000 Gold)",
                    color = KalevalaColors.MutedAsh,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { controller.resetDynastySave() }.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun TavernTab(controller: BattleController) {
    val dyn = controller.dynasty
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        item {
            SectionLabel("TAVERN RECRUITS (AGES 18–26 • REFRESHES EVERY FEW CYCLES)")
        }
        if (dyn.tavernCandidates.isEmpty()) {
            item {
                Text("No recruits left this cycle — advance 2 weeks for fresh warriors!", color = KalevalaColors.MutedAsh, fontSize = 12.sp)
            }
        } else {
            items(dyn.tavernCandidates) { cand ->
                val cls = DefaultContentRegistry.classes.getValue(cand.classId)
                val race = DefaultContentRegistry.races.getValue(cand.raceId)
                val canAfford = dyn.gold >= cand.hireCostGold && dyn.roster.size < 9
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = KalevalaColors.ForgedIron,
                    border = BorderStroke(1.dp, KalevalaColors.SlatePanel),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("${cand.name} • ${cls.displayNameEn}", color = KalevalaColors.ParchmentText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = "${race.displayNameEn} • Age ${cand.age} (Retires ${race.retirementAge}y) • ${cls.role.name.replace('_', ' ')}",
                                color = KalevalaColors.RuneCyan,
                                fontSize = 11.sp
                            )
                            Text(race.passiveDescriptionEn, color = KalevalaColors.MutedAsh, fontSize = 10.sp)
                        }
                        CompactActionPill(
                            label = "Hire ${cand.hireCostGold}g",
                            color = if (canAfford) KalevalaColors.ForestEmerald else KalevalaColors.MutedAsh,
                            enabled = canAfford
                        ) {
                            controller.hireCandidate(cand.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegaciesTab(controller: BattleController) {
    val dyn = controller.dynasty
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        item {
            SectionLabel("HALL OF RETIRED LEGENDS (${dyn.legacies.size} PERMANENT LEGACIES)")
        }
        if (dyn.legacies.isEmpty()) {
            item {
                Text(
                    text = "When a gladiator reaches their racial retirement age (40–60), they leave 50% of their gear value in Gold and bestow 1 permanent Guild Legacy here.",
                    color = KalevalaColors.MutedAsh,
                    fontSize = 12.sp
                )
            }
        } else {
            items(dyn.legacies) { leg ->
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = KalevalaColors.ForgedIron,
                    border = BorderStroke(1.dp, KalevalaColors.BrightGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${leg.titleEn} (Year ${leg.yearEarned})", color = KalevalaColors.BrightGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(leg.descriptionEn, color = KalevalaColors.RuneCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionLabel("DYNASTY CHRONICLE")
        }
        items(dyn.chronicleLog) { entry ->
            Text(entry, color = KalevalaColors.ParchmentText, fontSize = 11.sp)
        }
    }
}

private fun itemStatLine(item: ItemDefinition): String {
    val parts = ArrayList<String>()
    if (item.bonusArmor != 0) parts.add("+${item.bonusArmor} Armor")
    if (item.bonusHp != 0) parts.add("+${item.bonusHp} HP")
    if (item.bonusDamage != 0) parts.add("+${item.bonusDamage} Dmg")
    if (item.bonusReachSubCells != 0) parts.add("+${item.bonusReachSubCells} Reach")
    if (item.bonusVaki != 0) parts.add("+${item.bonusVaki} VJ")
    if (item.magicDamageBonusPct > 0f) parts.add("+${(item.magicDamageBonusPct * 100).roundToInt()}% Magic")
    if (item.bonusCritChance > 0f) parts.add("+${(item.bonusCritChance * 100).roundToInt()}% Crit")
    if (item.bonusBlockArmor != 0) parts.add("+${item.bonusBlockArmor} Block")
    if (item.bonusWeight != 0) parts.add("+${item.bonusWeight} Wt")
    if (item.moveDeltaSubCells != 0) parts.add("${if (item.moveDeltaSubCells > 0) "+" else ""}${item.moveDeltaSubCells} Move")
    if (item.grantedAbilityId != null) parts.add("Teaches ${DefaultContentRegistry.abilities[item.grantedAbilityId]?.shortLabelEn}")
    return parts.joinToString(" · ").ifEmpty { "Basic Gear" }
}

@Composable
private fun CompactActionPill(
    label: String,
    color: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(7.dp),
        color = color.copy(alpha = if (enabled) 0.22f else 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = if (enabled) 0.9f else 0.3f))
    ) {
        Text(
            text = label,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = KalevalaColors.MutedAsh,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp
    )
}
