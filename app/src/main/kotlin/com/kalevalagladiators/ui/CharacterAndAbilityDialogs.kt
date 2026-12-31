package com.kalevalagladiators.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalevalagladiators.CharacterSheetModalState
import com.kalevalagladiators.core.model.AbilityModifierBreakdown
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.InjurySeverity
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.ui.theme.KalevalaColors
import kotlin.math.roundToInt

/**
 * Long-Press Ability / Rune / Song / Block Breakdown Dialog.
 * Shows base properties + every live attribute, item, enchant, buff, and Mahtisäe modifier!
 */
@Composable
fun AbilityBreakdownDialog(
    breakdown: AbilityModifierBreakdown,
    onDismiss: () -> Unit
) {
    val ab = breakdown.ability
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.70f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(14.dp),
            color = KalevalaColors.ForgedIron,
            border = BorderStroke(1.5.dp, KalevalaColors.RuneCyan)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ab.displayNameEn,
                            color = KalevalaColors.BrightGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = ab.category.name.replace('_', ' '),
                            color = KalevalaColors.RuneCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Close",
                        color = KalevalaColors.MutedAsh,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp)
                    )
                }

                Text(
                    text = ab.descriptionEn,
                    color = KalevalaColors.ParchmentText,
                    fontSize = 12.sp
                )

                HorizontalDivider(color = KalevalaColors.SlatePanel)

                // Base & Live Effective Values
                Text("BASE & LIVE EFFECTIVE STATS", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.DeepNight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatPairRow("Väkijuoma Cost", "${ab.vakiCost} VJ")
                        StatPairRow("Effective Range", if (breakdown.effectiveRangeSubCells == 0) "Self / Team" else "${ab.minRangeSubCells}–${breakdown.effectiveRangeSubCells} sub-cells")
                        if (ab.aoeRadiusSubCells > 0) {
                            StatPairRow("Area Radius", "${ab.aoeRadiusSubCells} sub-cells")
                        }
                        if (ab.baseDamage > 0) {
                            StatPairRow("Damage (Base → Live)", "${ab.baseDamage} → ${breakdown.effectiveDamageOrHeal} (pre-armor)")
                            StatPairRow("Live Crit Chance", "${breakdown.effectiveCritPct}%")
                        }
                        if (ab.baseHeal > 0) {
                            StatPairRow("Heal (Base → Live)", "${ab.baseHeal} → +${breakdown.effectiveDamageOrHeal} HP")
                        }
                        if (breakdown.effectiveArmorGrant > 0) {
                            StatPairRow("Armor Grant (Base → Live)", "+${ab.armorGrant} → +${breakdown.effectiveArmorGrant} Armor")
                        }
                    }
                }

                // Active Modifiers (Skills, Gear, Runes, Enchants, Buffs)
                Text("ACTIVE MODIFIERS RIGHT NOW", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (breakdown.activeModifiers.isEmpty()) {
                    Text("No extra active modifiers.", color = KalevalaColors.MutedAsh, fontSize = 11.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        breakdown.activeModifiers.forEach { mod ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = KalevalaColors.SlatePanel,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "• $mod",
                                    color = KalevalaColors.RuneCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full Gladiator Character Sheet Modal (accessible in Camp Roster & during Battle).
 * Shows Race/Class, Age/Retire, STR/AGI/INT/VIT/SPI, Väkijuoma, Injuries / Fatal Overkill,
 * 7-Slot Equipped Gear, and every Base Ability / Spell / Runolaulu!
 */
@Composable
fun CharacterSheetDialog(
    sheet: CharacterSheetModalState,
    onDismiss: () -> Unit
) {
    val g = sheet.gladiator
    val race = DefaultContentRegistry.races.getValue(g.raceId)
    val cls = DefaultContentRegistry.classes.getValue(g.classId)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(horizontal = 16.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(14.dp),
            color = KalevalaColors.ForgedIron,
            border = BorderStroke(1.5.dp, KalevalaColors.BrightGold)
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = g.name,
                            color = KalevalaColors.BrightGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "${cls.displayNameEn} (${cls.flavorFi}) • ${race.displayNameEn}",
                            color = KalevalaColors.RuneCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Age ${g.age} / Retires at ${race.retirementAge} • ${cls.role.name.replace('_', ' ')}",
                            color = KalevalaColors.MutedAsh,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "Close",
                        color = KalevalaColors.MutedAsh,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp)
                    )
                }

                // Knockout / Fatal Overkill OR Recovery Banner
                if (!g.isAlive) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = KalevalaColors.HearthRed.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, KalevalaColors.EnemyTeamCrimson),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(9.dp)) {
                            Text(
                                text = "KNOCKED OUT — ${g.hp} HP (${g.battleInjurySeverity.labelEn})",
                                color = KalevalaColors.EnemyTeamCrimson,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                            if (g.lastFatalBlowEn != null) {
                                Text(
                                    text = g.lastFatalBlowEn!!,
                                    color = KalevalaColors.ParchmentText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else if (sheet.rosterInfo != null && sheet.rosterInfo.injurySeverity != InjurySeverity.NONE) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = KalevalaColors.EmberOrange.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Condition: ${sheet.rosterInfo.recoveryLabelEn()}",
                            color = KalevalaColors.EmberOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                // Racial Passive
                Text(
                    text = "Racial Trait (${race.flavorFi}): ${race.passiveDescriptionEn}",
                    color = KalevalaColors.ParchmentText,
                    fontSize = 11.sp
                )

                // Core Attributes Grid
                Text("ATTRIBUTES", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AttrBox("STR", g.str, Modifier.weight(1f))
                    AttrBox("AGI", g.agi, Modifier.weight(1f))
                    AttrBox("INT", g.intel, Modifier.weight(1f))
                    AttrBox("VIT", g.vit, Modifier.weight(1f))
                    AttrBox("SPI", g.spirit, Modifier.weight(1f))
                }

                // Combat Vitals
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.DeepNight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        StatPairRow("Health (HP)", "${g.hp} / ${g.maxHp}")
                        StatPairRow("Väkijuoma (Spirit Brew)", "${g.vaki} / ${g.maxVaki} VJ")
                        StatPairRow("Armor (Base / Live)", "${g.baseArmor} / ${g.effectiveArmor()}")
                        StatPairRow("Move / Collision Weight", "${g.moveRangeSubCells} sub-cells / Wt ${g.weight}")
                        val magicPct = ((g.magicDamageMultiplier - 1f) * 100f).roundToInt()
                        StatPairRow(
                            "Bonuses",
                            "+${g.weaponBonusDamage} Dmg · +$magicPct% Magic · +${(g.bonusCritChance * 100).roundToInt()}% Crit"
                        )
                    }
                }

                // Equipped 7-Slot Gear Summary
                Text("EQUIPPED GEAR (7 SLOTS)", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                val equippedLines = EquipSlot.entries.mapNotNull { s ->
                    g.loadout.getSlot(s)?.let { id -> ItemCatalog.byId[id]?.let { "${s.labelEn}: ${it.displayNameEn}" } }
                }
                if (equippedLines.isEmpty()) {
                    Text("No gear equipped.", color = KalevalaColors.MutedAsh, fontSize = 11.sp)
                } else {
                    Text(
                        text = equippedLines.joinToString("\n"),
                        color = KalevalaColors.ParchmentText,
                        fontSize = 11.sp
                    )
                }

                // Abilities, Spells & Runolaulu
                Text("ABILITIES, SPELLS & RUNOLAULU", color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.abilityIds.mapNotNull { DefaultContentRegistry.abilities[it] }.forEach { ab ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = KalevalaColors.SlatePanel,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(ab.displayNameEn, color = KalevalaColors.BrightGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(
                                        text = "${ab.vakiCost} VJ • R${ab.maxRangeSubCells}",
                                        color = KalevalaColors.RuneCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(ab.descriptionEn, color = KalevalaColors.ParchmentText, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttrBox(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = KalevalaColors.DeepNight,
        border = BorderStroke(1.dp, KalevalaColors.SlatePanel)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = KalevalaColors.MutedAsh, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("$value", color = KalevalaColors.BrightGold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun StatPairRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = KalevalaColors.MutedAsh, fontSize = 11.sp)
        Text(value, color = KalevalaColors.ParchmentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
