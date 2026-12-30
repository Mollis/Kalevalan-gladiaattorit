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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kalevalagladiators.MatchSize
import com.kalevalagladiators.SquadSlotConfig
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.ui.theme.KalevalaColors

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
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header Banner
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GLADIATORS OF KALEVALA",
                color = KalevalaColors.BrightGold,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp
            )
            Text(
                text = "Milestone 1 • 3D WeGo Tactical Arena (16×16 / 48×48)",
                color = KalevalaColors.RuneCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            // 1. Match Size Toggle (1v1 / 3v3)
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
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) KalevalaColors.BrightGold else KalevalaColors.SlatePanel
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = size.labelEn,
                                    color = if (selected) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            // 2. Arena Selector
            item {
                SectionLabel("ARENA")
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(controller.arenas) { index, arena ->
                        val selected = controller.selectedArenaIndex == index
                        Surface(
                            modifier = Modifier.clickable { controller.selectedArenaIndex = index },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) KalevalaColors.RuneCyan.copy(alpha = 0.16f) else KalevalaColors.ForgedIron,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) KalevalaColors.RuneCyan else KalevalaColors.SlatePanel
                            )
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = arena.displayNameEn,
                                    color = if (selected) KalevalaColors.RuneCyan else KalevalaColors.ParchmentText,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "${arena.obstacles.size} obstacles • 48×48 sub-grid",
                                    color = KalevalaColors.MutedAsh,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            // 3. Player Squad Configurator
            item {
                SectionLabel("YOUR WARBAND (${controller.matchSize.count})")
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until controller.matchSize.count) {
                        SquadSlotEditorCard(
                            slot = controller.playerSquad[i],
                            accentColor = KalevalaColors.PlayerTeamBlue,
                            onRaceSelected = { controller.updatePlayerSlot(i, raceId = it) },
                            onClassSelected = { controller.updatePlayerSlot(i, classId = it) }
                        )
                    }
                }
            }

            // 4. Enemy Squad Configurator
            item {
                SectionLabel("OPPOSING WARBAND (${controller.matchSize.count})")
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until controller.matchSize.count) {
                        SquadSlotEditorCard(
                            slot = controller.enemySquad[i],
                            accentColor = KalevalaColors.EnemyTeamCrimson,
                            onRaceSelected = { controller.updateEnemySlot(i, raceId = it) },
                            onClassSelected = { controller.updateEnemySlot(i, classId = it) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Enter Arena Primary CTA
        Button(
            onClick = { controller.startSkirmish() },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KalevalaColors.BurnishedGold,
                contentColor = Color(0xFF1A140B)
            )
        ) {
            Text(
                text = "ENTER THE ARENA",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                letterSpacing = 1.2.sp
            )
        }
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
    slot: SquadSlotConfig,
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
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Class Picker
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

                // Race Picker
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
            .padding(horizontal = 10.dp, vertical = 7.dp)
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
