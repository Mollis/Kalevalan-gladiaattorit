package com.kalevalagladiators.ui

import android.view.TextureView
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kalevalagladiators.BattleController
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.model.AbilityCategory
import com.kalevalagladiators.core.model.AbilityDefinition
import com.kalevalagladiators.core.model.BattleStatus
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.render.ArenaInteractionListener
import com.kalevalagladiators.render.FilamentArenaController
import com.kalevalagladiators.ui.theme.KalevalaColors

@Composable
fun ArenaBattleScreen(controller: BattleController) {
    val state = controller.battleState
    val lifecycleOwner = LocalLifecycleOwner.current
    var filamentController by remember { mutableStateOf<FilamentArenaController?>(null) }
    var showBattleLog by remember { mutableStateOf(false) }

    val renderSnapshot = controller.buildRenderSnapshot()
    val losPreview = renderSnapshot.activeLoS
    val selectedGladiator = controller.selectedGladiatorId?.let { state.gladiatorById(it) }
    val selectedOrder = selectedGladiator?.let { controller.playerOrders[it.id] }

    // Push state updates cleanly to Google Filament 3D renderer
    LaunchedEffect(renderSnapshot) {
        filamentController?.applySnapshot(renderSnapshot)
    }

    // Trigger 3D playback animation when READY resolves a turn
    LaunchedEffect(controller.latestPlayback?.token) {
        val pb = controller.latestPlayback ?: return@LaunchedEffect
        filamentController?.playResolutionAnimation(pb.prevState, pb.nextState, pb.events)
    }

    // Bind Filament Choreographer loop to Android Activity lifecycle
    DisposableEffect(lifecycleOwner, filamentController) {
        val fc = filamentController
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> fc?.onResume()
                Lifecycle.Event.ON_PAUSE -> fc?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            fc?.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            filamentController?.destroy()
            filamentController = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalevalaColors.DeepNight)
            .safeDrawingPadding()
    ) {
        // =========================================================================
        // 1. TOP TACTICAL BAR
        // =========================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KalevalaColors.ForgedIron)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "TURN ${state.turnNumber} • WeGo",
                    color = KalevalaColors.BrightGold,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
                val pAlive = state.aliveGladiators(TeamSide.PLAYER).size
                val eAlive = state.aliveGladiators(TeamSide.ENEMY).size
                Text(
                    text = "Allies $pAlive  vs  Foes $eAlive",
                    color = KalevalaColors.MutedAsh,
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactTopChip("Cam") { filamentController?.toggleCameraPreset() }
                CompactTopChip("Log") { showBattleLog = !showBattleLog }
                CompactTopChip("Squad") { controller.returnToSetup() }
            }
        }

        // =========================================================================
        // 2. TELEGRAPH / COMBAT EVENT BANNER
        // =========================================================================
        val bannerText = controller.activeBannerText
        if (bannerText != null) {
            val bg = if (controller.activeBannerIsTelegraph) {
                KalevalaColors.RuneCyan.copy(alpha = 0.18f)
            } else {
                KalevalaColors.SlatePanel
            }
            val fg = if (controller.activeBannerIsTelegraph) {
                KalevalaColors.RuneCyan
            } else {
                KalevalaColors.ParchmentText
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = bannerText,
                    color = fg,
                    fontSize = 12.sp,
                    fontWeight = if (controller.activeBannerIsTelegraph) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // =========================================================================
        // 3. GOOGLE FILAMENT 3D ARENA VIEWPORT (~60% Portrait Height)
        // =========================================================================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        val fc = FilamentArenaController(
                            textureView = tv,
                            listener = object : ArenaInteractionListener {
                                override fun onSelectGladiator(unitId: String) {
                                    controller.selectGladiator(unitId)
                                }

                                override fun onTapEnemyOrAlly(unitId: String) {
                                    controller.onTapUnit(unitId)
                                }

                                override fun onDragMoveUpdate(unitId: String, targetCell: SubCell) {
                                    controller.onDragMoveUpdate(unitId, targetCell)
                                }

                                override fun onTapGroundCell(cell: SubCell) {
                                    controller.onTapGroundCell(cell)
                                }
                            }
                        )
                        fc.applySnapshot(renderSnapshot)
                        fc.onResume()
                        filamentController = fc
                    }
                }
            )

            // Enemy Inspection Card & Live Combat Preview (Hit% / Crit% / Dmg / LoS) over top-left of 3D viewport
            val targetId = selectedOrder?.targetUnitId ?: controller.inspectedEnemyId
            val targetEnemy = targetId?.let { state.gladiatorById(it) }?.takeIf { it.isAlive && it.team == TeamSide.ENEMY }
            val combatPreview = controller.computeCombatPreview()
            if (targetEnemy != null && selectedGladiator != null) {
                val targetCls = DefaultContentRegistry.classes[targetEnemy.classId]
                val previewColor = when {
                    combatPreview != null && !combatPreview.inRange -> KalevalaColors.EmberOrange
                    losPreview == null || losPreview.visibilityRatio >= 0.95f -> KalevalaColors.ForestEmerald
                    losPreview.hasLineOfSight -> KalevalaColors.BurnishedGold
                    else -> KalevalaColors.EnemyTeamCrimson
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clickable { controller.dismissEnemyInspection() },
                    shape = RoundedCornerShape(9.dp),
                    color = KalevalaColors.DeepNight.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, previewColor)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            text = "${targetEnemy.name} • ${targetCls?.displayNameEn ?: ""}",
                            color = KalevalaColors.EnemyTeamCrimson,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "HP ${targetEnemy.hp}/${targetEnemy.maxHp} • Armor ${targetEnemy.effectiveArmor()} • Wt ${targetEnemy.weight}" +
                                (targetEnemy.activeVerse?.let { " • Rune v${it.verseLevel}" } ?: ""),
                            color = KalevalaColors.ParchmentText,
                            fontSize = 10.sp
                        )
                        if (combatPreview != null) {
                            val reachText = if (combatPreview.inRange) {
                                "Hit ${combatPreview.hitChancePct}% • Crit ${combatPreview.critChancePct}% • ~${combatPreview.estimatedDamage} dmg"
                            } else {
                                "Out of reach (${combatPreview.distanceSubCells} / R${combatPreview.maxRangeSubCells})"
                            }
                            Text(
                                text = reachText,
                                color = previewColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (losPreview != null) {
                            Text(
                                text = "LoS: ${losPreview.coverLabelEn}" +
                                    if (losPreview.allowsNeedleEyeCrit) " • Crit Bypass!" else "",
                                color = previewColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Selected Gladiator Move Plot Hint Chip (bottom-right of 3D viewport)
            val pathLen = selectedOrder?.movePath?.size ?: 0
            if (selectedGladiator != null && state.status == BattleStatus.PLANNING) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = KalevalaColors.DeepNight.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, KalevalaColors.SlatePanel)
                ) {
                    Text(
                        text = if (pathLen > 0) {
                            "Move: $pathLen / ${selectedGladiator.effectiveMoveRange()}"
                        } else {
                            "Drag hero to move"
                        },
                        color = if (pathLen > 0) KalevalaColors.BrightGold else KalevalaColors.MutedAsh,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Collapsible Battle Log Drawer over 3D view
            if (showBattleLog) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .align(Alignment.TopCenter)
                        .padding(8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = KalevalaColors.DeepNight.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, KalevalaColors.BurnishedGold.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "BATTLE LOG",
                                color = KalevalaColors.BrightGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Close",
                                color = KalevalaColors.RuneCyan,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { showBattleLog = false }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(controller.battleLog) { line ->
                                Text(
                                    text = line,
                                    color = if (line.startsWith("──")) KalevalaColors.BrightGold else KalevalaColors.ParchmentText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            // Victory / Defeat / Draw Overlay
            if (state.status != BattleStatus.PLANNING) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KalevalaColors.ForgedIron,
                        border = BorderStroke(2.dp, KalevalaColors.BrightGold),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val title = when (state.status) {
                                BattleStatus.PLAYER_VICTORY -> "VICTORY!"
                                BattleStatus.ENEMY_VICTORY -> "DEFEAT"
                                else -> "DRAW"
                            }
                            Text(
                                text = title,
                                color = if (state.status == BattleStatus.PLAYER_VICTORY) KalevalaColors.BrightGold else KalevalaColors.EnemyTeamCrimson,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Resolved in ${state.turnNumber} WeGo turns",
                                color = KalevalaColors.MutedAsh,
                                fontSize = 13.sp
                            )
                            if (controller.lastBattleGoldEarned > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "+${controller.lastBattleGoldEarned} Gold earned (Treasury: ${controller.gold}g)",
                                    color = KalevalaColors.BrightGold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { controller.startSkirmish() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = KalevalaColors.BurnishedGold,
                                        contentColor = Color(0xFF1A140B)
                                    )
                                ) {
                                    Text("Rematch", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = { controller.returnToSetup() }) {
                                    Text("Change Squad", color = KalevalaColors.ParchmentText)
                                }
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 4. BOTTOM PORTRAIT THUMB ZONE (Gladiator Cards + Abilities + READY)
        // =========================================================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(KalevalaColors.ForgedIron)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 4A. Player Active Gladiators (1..3 cards)
            val playerUnits = state.gladiators.filter { it.team == TeamSide.PLAYER }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                playerUnits.forEach { unit ->
                    GladiatorHudCard(
                        unit = unit,
                        order = controller.playerOrders[unit.id],
                        isSelected = unit.id == controller.selectedGladiatorId,
                        modifier = Modifier.weight(1f),
                        onClick = { controller.selectGladiator(unit.id) }
                    )
                }
            }

            // 4B. Context Abilities for Selected Gladiator
            if (selectedGladiator != null && selectedGladiator.isAlive) {
                val abilities = selectedGladiator.abilityIds.mapNotNull { DefaultContentRegistry.abilities[it] }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(abilities) { ab ->
                        val isChosen = selectedOrder?.abilityId == ab.id
                        val canAfford = selectedGladiator.vaki >= ab.vakiCost
                        AbilityChip(
                            ability = ab,
                            isSelected = isChosen,
                            enabled = canAfford && !selectedGladiator.isKnockedDown,
                            onClick = { controller.selectAbility(ab.id) }
                        )
                    }
                    if ((selectedOrder?.movePath?.size ?: 0) > 0) {
                        item {
                            Surface(
                                modifier = Modifier.clickable { controller.clearSelectedMovePath() },
                                shape = RoundedCornerShape(8.dp),
                                color = KalevalaColors.SlatePanel,
                                border = BorderStroke(1.dp, KalevalaColors.MutedAsh.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Clear Move",
                                    color = KalevalaColors.MutedAsh,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4C. Prominent Simultaneous WeGo READY Button
            val plottedCount = controller.playerOrders.values.count { it.abilityId != null || it.movePath.isNotEmpty() }
            val aliveCount = state.aliveGladiators(TeamSide.PLAYER).size
            Button(
                onClick = { controller.executeWeGoTurn() },
                enabled = state.status == BattleStatus.PLANNING,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (plottedCount >= aliveCount && aliveCount > 0) {
                        KalevalaColors.ForestEmerald
                    } else {
                        KalevalaColors.BurnishedGold
                    },
                    contentColor = Color(0xFF101418)
                )
            ) {
                Text(
                    text = "READY — EXECUTE TURN ($plottedCount/$aliveCount ORDERS)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun CompactTopChip(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = KalevalaColors.SlatePanel,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Text(
            text = label,
            color = KalevalaColors.ParchmentText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun GladiatorHudCard(
    unit: GladiatorState,
    order: GladiatorOrder?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val borderColor = when {
        !unit.isAlive -> KalevalaColors.SlatePanel
        isSelected -> KalevalaColors.BrightGold
        else -> KalevalaColors.PlayerTeamBlue.copy(alpha = 0.4f)
    }
    val hasOrder = order != null && (order.abilityId != null || order.movePath.isNotEmpty())
    val verse = unit.activeVerse

    Surface(
        modifier = modifier.clickable(enabled = unit.isAlive, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) KalevalaColors.SlatePanel else KalevalaColors.DeepNight,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = unit.name,
                    color = if (unit.isAlive) KalevalaColors.ParchmentText else KalevalaColors.MutedAsh,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasOrder && unit.isAlive) {
                    Text(
                        text = "✓",
                        color = KalevalaColors.ForestEmerald,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }

            // HP Bar
            Spacer(modifier = Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { (unit.hp.toFloat() / unit.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = KalevalaColors.ForestEmerald,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
            // Väki Bar
            Spacer(modifier = Modifier.height(2.dp))
            LinearProgressIndicator(
                progress = { (unit.vaki.toFloat() / unit.maxVaki.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = KalevalaColors.RuneCyan,
                trackColor = Color.White.copy(alpha = 0.08f)
            )

            Spacer(modifier = Modifier.height(3.dp))
            val statusTag = when {
                !unit.isAlive -> "DOWN"
                unit.isKnockedDown -> "KNOCKED"
                verse != null -> "RUNE v${verse.verseLevel}"
                else -> "HP ${unit.hp} • A${unit.effectiveArmor()}"
            }
            Text(
                text = statusTag,
                color = when {
                    verse != null -> KalevalaColors.RuneCyan
                    unit.isKnockedDown -> KalevalaColors.EmberOrange
                    else -> KalevalaColors.MutedAsh
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AbilityChip(
    ability: AbilityDefinition,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val accent = when (ability.category) {
        AbilityCategory.RUNOLAULU_CHANNELED,
        AbilityCategory.RUNOLAULU_PREPARATORY -> KalevalaColors.RuneCyan
        AbilityCategory.SPELL -> KalevalaColors.EmberOrange
        AbilityCategory.DEFENSE -> KalevalaColors.PlayerTeamBlue
        else -> KalevalaColors.BurnishedGold
    }

    Surface(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = when {
            isSelected -> accent.copy(alpha = 0.25f)
            enabled -> KalevalaColors.DeepNight
            else -> KalevalaColors.DeepNight.copy(alpha = 0.45f)
        },
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accent else accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = ability.shortLabelEn,
                color = if (enabled) (if (isSelected) accent else KalevalaColors.ParchmentText) else KalevalaColors.MutedAsh,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            val sub = buildString {
                if (ability.vakiCost > 0) append("${ability.vakiCost} Väki")
                else append("0 Väki")
                if (ability.maxRangeSubCells > 0) append(" • R${ability.maxRangeSubCells}")
            }
            Text(
                text = sub,
                color = KalevalaColors.MutedAsh,
                fontSize = 10.sp
            )
        }
    }
}
