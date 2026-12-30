package com.kalevalagladiators.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.core.model.ItemDefinition
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.data.SavedGladiatorSlot
import com.kalevalagladiators.ui.theme.KalevalaColors
import kotlin.math.roundToInt

@Composable
fun SkirmishSetupScreen(controller: BattleController) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0A0F16), KalevalaColors.DeepNight, Color(0xFF14110E))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Header + Treasury Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "GLADIATORS OF KALEVALA",
                    color = KalevalaColors.BrightGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "Milestone 2 • 20×20 Arena • ${controller.wins}W–${controller.losses}L",
                    color = KalevalaColors.RuneCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = KalevalaColors.BurnishedGold.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, KalevalaColors.BrightGold)
            ) {
                Text(
                    text = "${controller.gold} Gold",
                    color = KalevalaColors.BrightGold,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3 Camp Tabs: Arena | Armory | Shop
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CampTab.entries.forEach { tab ->
                val selected = controller.activeCampTab == tab
                val label = if (tab == CampTab.ARMORY && controller.stashItemIds.isNotEmpty()) {
                    "${tab.labelEn} (${controller.stashItemIds.size})"
                } else {
                    tab.labelEn
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { controller.activeCampTab = tab },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) KalevalaColors.BurnishedGold.copy(alpha = 0.24f) else KalevalaColors.ForgedIron,
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) KalevalaColors.BrightGold else KalevalaColors.SlatePanel
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Optional toast banner from Shop / Armory actions
        val toast = controller.shopToast
        if (toast != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = KalevalaColors.SlatePanel,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { controller.shopToast = null }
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

        Spacer(modifier = Modifier.height(10.dp))

        // Tab Body
        Box(modifier = Modifier.weight(1f)) {
            when (controller.activeCampTab) {
                CampTab.ARENA -> ArenaSetupTab(controller)
                CampTab.ARMORY -> ArmoryTab(controller)
                CampTab.SHOP -> ShopTab(controller)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Persistent Enter Arena CTA
        Button(
            onClick = { controller.startSkirmish() },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KalevalaColors.BurnishedGold,
                contentColor = Color(0xFF1A140B)
            )
        ) {
            Text(
                text = "ENTER THE ARENA (${controller.matchSize.labelEn})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                letterSpacing = 1.0.sp
            )
        }
    }
}

@Composable
private fun ArenaSetupTab(controller: BattleController) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        item {
            SectionLabel("MATCH FORMAT")
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MatchSize.entries.forEach { size ->
                    val selected = controller.matchSize == size
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { controller.matchSize = size },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) KalevalaColors.BurnishedGold.copy(alpha = 0.22f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) KalevalaColors.BrightGold else KalevalaColors.SlatePanel
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = size.labelEn,
                                color = if (selected) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("ARENA (20×20 / 60×60 SUB-GRID)")
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(controller.arenas) { index, arena ->
                    val selected = controller.selectedArenaIndex == index
                    Surface(
                        modifier = Modifier.clickable { controller.selectedArenaIndex = index },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) KalevalaColors.RuneCyan.copy(alpha = 0.16f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) KalevalaColors.RuneCyan else KalevalaColors.SlatePanel
                        )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                            Text(
                                text = arena.displayNameEn,
                                color = if (selected) KalevalaColors.RuneCyan else KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "${arena.obstacles.size} obstacles • ${arena.majorGridWidth}×${arena.majorGridHeight}",
                                color = KalevalaColors.MutedAsh,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("YOUR WARBAND (${controller.matchSize.count})")
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until controller.matchSize.count) {
                    val slot = controller.playerSquad[i]
                    SquadSlotEditorCard(
                        slot = slot,
                        statsSummary = formatStatsSummary(controller.previewGladiatorStats(slot)),
                        accentColor = KalevalaColors.PlayerTeamBlue,
                        onRaceSelected = { controller.updatePlayerSlot(i, raceId = it) },
                        onClassSelected = { controller.updatePlayerSlot(i, classId = it) }
                    )
                }
            }
        }

        item {
            SectionLabel("OPPOSING WARBAND (${controller.matchSize.count})")
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until controller.matchSize.count) {
                    val slot = controller.enemySquad[i]
                    SquadSlotEditorCard(
                        slot = slot,
                        statsSummary = formatStatsSummary(controller.previewGladiatorStats(slot)),
                        accentColor = KalevalaColors.EnemyTeamCrimson,
                        onRaceSelected = { controller.updateEnemySlot(i, raceId = it) },
                        onClassSelected = { controller.updateEnemySlot(i, classId = it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArmoryTab(controller: BattleController) {
    var selectedIdx by remember { mutableIntStateOf(0) }
    val slot = controller.playerSquad[selectedIdx.coerceIn(controller.playerSquad.indices)]
    val stats = controller.previewGladiatorStats(slot)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        // Select Gladiator
        item {
            SectionLabel("SELECT GLADIATOR")
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                controller.playerSquad.forEachIndexed { idx, g ->
                    val active = idx == selectedIdx
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedIdx = idx },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) KalevalaColors.PlayerTeamBlue.copy(alpha = 0.22f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) KalevalaColors.PlayerTeamBlue else KalevalaColors.SlatePanel)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(g.name, color = KalevalaColors.ParchmentText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                DefaultContentRegistry.classes.getValue(g.classId).displayNameEn,
                                color = KalevalaColors.MutedAsh,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Live Computed Stats Card
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KalevalaColors.ForgedIron,
                border = BorderStroke(1.dp, KalevalaColors.SlatePanel),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "${slot.name} — Live Battle Stats",
                        color = KalevalaColors.BrightGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatStatsSummary(stats),
                        color = KalevalaColors.ParchmentText,
                        fontSize = 12.sp
                    )
                    val magicPct = ((stats.magicDamageMultiplier - 1f) * 100f).roundToInt()
                    val extras = buildList {
                        if (stats.weaponBonusDamage > 0) add("+${stats.weaponBonusDamage} Wpn Dmg")
                        if (stats.weaponBonusReach > 0) add("+${stats.weaponBonusReach} Reach")
                        if (magicPct > 0) add("+$magicPct% Magic Dmg")
                        if (stats.bonusCritChance > 0f) add("+${(stats.bonusCritChance * 100).roundToInt()}% Crit")
                        if (stats.bonusBlockArmor > 0) add("+${stats.bonusBlockArmor} Block")
                    }
                    if (extras.isNotEmpty()) {
                        Text(
                            text = extras.joinToString(" • "),
                            color = KalevalaColors.RuneCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 4 Equipment Slots
        item {
            SectionLabel("EQUIPPED GEAR (TAP TO UNEQUIP)")
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EquipSlot.entries.forEach { eqSlot ->
                    val item = slot.loadout.getSlot(eqSlot)?.let { ItemCatalog.byId[it] }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = item != null) { controller.unequipSlot(selectedIdx, eqSlot) },
                        shape = RoundedCornerShape(8.dp),
                        color = KalevalaColors.ForgedIron,
                        border = BorderStroke(1.dp, if (item != null) KalevalaColors.BurnishedGold.copy(alpha = 0.45f) else KalevalaColors.SlatePanel)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(eqSlot.name, color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = item?.let { "${it.displayNameEn} (${it.flavorFi})" } ?: "— Empty —",
                                    color = if (item != null) KalevalaColors.ParchmentText else KalevalaColors.MutedAsh,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item != null) {
                                    Text(itemStatLine(item), color = KalevalaColors.RuneCyan, fontSize = 11.sp)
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

        // Owned Stash Items
        item {
            SectionLabel("CAMP STASH (${controller.stashItemIds.size}) — TAP TO EQUIP ON ${slot.name.uppercase()}")
        }
        if (controller.stashItemIds.isEmpty()) {
            item {
                Text(
                    text = "Your stash is empty. Visit the Shop tab to buy armors, weapons, shields, or rune scrolls!",
                    color = KalevalaColors.MutedAsh,
                    fontSize = 12.sp
                )
            }
        } else {
            itemsIndexed(controller.stashItemIds) { stashIdx, itemId ->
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
                                .clickable { controller.equipFromStash(selectedIdx, stashIdx) }
                        ) {
                            Text(
                                text = "${item.displayNameEn} (${item.flavorFi})",
                                color = KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(itemStatLine(item), color = KalevalaColors.RuneCyan, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactActionPill("Equip", KalevalaColors.ForestEmerald) {
                                controller.equipFromStash(selectedIdx, stashIdx)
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
    var selectedSlot by remember { mutableStateOf(EquipSlot.ARMOR) }
    var selectedArmorWeight by remember { mutableStateOf<ArmorWeight?>(null) }

    val filteredItems = remember(selectedSlot, selectedArmorWeight) {
        ItemCatalog.allItems.filter { item ->
            item.slot == selectedSlot &&
                (selectedSlot != EquipSlot.ARMOR || selectedArmorWeight == null || item.armorWeight == selectedArmorWeight)
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        // Slot filter row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EquipSlot.entries.forEach { slot ->
                    val active = selectedSlot == slot
                    val label = when (slot) {
                        EquipSlot.ARMOR -> "Armor"
                        EquipSlot.WEAPON -> "Weapons"
                        EquipSlot.OFFHAND -> "Shields"
                        EquipSlot.SCROLL -> "Scrolls"
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedSlot = slot },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) KalevalaColors.RuneCyan.copy(alpha = 0.2f) else KalevalaColors.ForgedIron,
                        border = BorderStroke(1.dp, if (active) KalevalaColors.RuneCyan else KalevalaColors.SlatePanel)
                    ) {
                        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color = if (active) KalevalaColors.RuneCyan else KalevalaColors.ParchmentText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Armor Weight sub-filter (All / Light / Medium / Heavy) across Tiers 1..5
        if (selectedSlot == EquipSlot.ARMOR) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val weights: List<ArmorWeight?> = listOf(null, ArmorWeight.LIGHT, ArmorWeight.MEDIUM, ArmorWeight.HEAVY)
                    weights.forEach { w ->
                        val active = selectedArmorWeight == w
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedArmorWeight = w },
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

        // Shop Item List
        items(filteredItems) { item ->
            val canAfford = controller.gold >= item.priceGold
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "T${item.tier.tierNum}",
                                color = KalevalaColors.BrightGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = item.displayNameEn,
                                color = KalevalaColors.ParchmentText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Text(
                            text = "${item.flavorFi} • ${itemStatLine(item)}",
                            color = KalevalaColors.RuneCyan,
                            fontSize = 11.sp
                        )
                        Text(
                            text = item.descriptionEn,
                            color = KalevalaColors.MutedAsh,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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

        // Sandbox Reset Save option at bottom of Shop
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Reset Camp Save (Back to 1000 Gold)",
                    color = KalevalaColors.MutedAsh,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clickable { controller.resetCampSave() }
                        .padding(8.dp)
                )
            }
        }
    }
}

private fun formatStatsSummary(g: com.kalevalagladiators.core.model.GladiatorState): String =
    "HP ${g.maxHp} • Armor ${g.baseArmor} • Väki ${g.maxVaki} • Move ${g.moveRangeSubCells} • Wt ${g.weight}"

private fun itemStatLine(item: ItemDefinition): String {
    val parts = ArrayList<String>()
    if (item.bonusArmor != 0) parts.add("+${item.bonusArmor} Armor")
    if (item.bonusHp != 0) parts.add("+${item.bonusHp} HP")
    if (item.bonusDamage != 0) parts.add("+${item.bonusDamage} Dmg")
    if (item.bonusReachSubCells != 0) parts.add("+${item.bonusReachSubCells} Reach")
    if (item.bonusVaki != 0) parts.add("+${item.bonusVaki} Väki")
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
        letterSpacing = 1.2.sp
    )
}

@Composable
private fun SquadSlotEditorCard(
    slot: SavedGladiatorSlot,
    statsSummary: String,
    accentColor: Color,
    onRaceSelected: (RaceId) -> Unit,
    onClassSelected: (ClassId) -> Unit
) {
    var classMenuExpanded by remember { mutableStateOf(false) }
    var raceMenuExpanded by remember { mutableStateOf(false) }

    val cls = DefaultContentRegistry.classes.getValue(slot.classId)
    val race = DefaultContentRegistry.races.getValue(slot.raceId)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = KalevalaColors.ForgedIron,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = slot.name,
                    color = KalevalaColors.ParchmentText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "${cls.role.name.replace('_', ' ')} • Retire ${race.retirementAge}y",
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = statsSummary,
                color = KalevalaColors.MutedAsh,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1.25f)) {
                    SelectorChip(
                        label = "Class",
                        value = "${cls.displayNameEn} (${cls.flavorFi})",
                        onClick = { classMenuExpanded = true }
                    )
                    DropdownMenu(
                        expanded = classMenuExpanded,
                        onDismissRequest = { classMenuExpanded = false },
                        modifier = Modifier.background(KalevalaColors.SlatePanel)
                    ) {
                        ClassId.entries.forEach { cid ->
                            val c = DefaultContentRegistry.classes.getValue(cid)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${c.displayNameEn} • ${c.role.name.replace('_', ' ')}",
                                        color = KalevalaColors.ParchmentText,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    onClassSelected(cid)
                                    classMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    SelectorChip(
                        label = "Race",
                        value = race.displayNameEn,
                        onClick = { raceMenuExpanded = true }
                    )
                    DropdownMenu(
                        expanded = raceMenuExpanded,
                        onDismissRequest = { raceMenuExpanded = false },
                        modifier = Modifier.background(KalevalaColors.SlatePanel)
                    ) {
                        RaceId.entries.forEach { rid ->
                            val r = DefaultContentRegistry.races.getValue(rid)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${r.displayNameEn} (Ret. ${r.retirementAge}y)",
                                        color = KalevalaColors.ParchmentText,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    onRaceSelected(rid)
                                    raceMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorChip(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(KalevalaColors.SlatePanel)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = label, color = KalevalaColors.MutedAsh, fontSize = 10.sp)
        Text(
            text = value,
            color = KalevalaColors.ParchmentText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
