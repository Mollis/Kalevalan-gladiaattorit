package com.kalevalagladiators.ui

import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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

@OptIn(ExperimentalFoundationApi::class)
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

    LaunchedEffect(renderSnapshot) {
        filamentController?.applySnapshot(renderSnapshot)
    }

    LaunchedEffect(controller.latestPlayback?.token) {
        val pb = controller.latestPlayback ?: return@LaunchedEffect
        filamentController?.playResolutionAnimation(pb.prevState, pb.nextState, pb.events)
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(KalevalaColors.DeepNight)
                .safeDrawingPadding()
        ) {
            // 1. TOP TACTICAL BAR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KalevalaColors.ForgedIron)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    val matchTag = if (controller.isCurrentBattleLeagueMatch) controller.dynasty.divisionLabelEn() else "Exhibition"
                    Text(
                        text = "TURN ${state.turnNumber} • $matchTag",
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
                    CompactTopChip("Camp") { controller.returnToCamp() }
                }
            }

            // 2. TELEGRAPH / COMBAT EVENT BANNER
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

            // 3. GOOGLE FILAMENT 3D ARENA VIEWPORT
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

                // UNIT INSPECTION CARD — Works for ALIVE ENEMIES and FALLEN/DEFEATED ALLIES & ENEMIES!
                // Displays HP (with exact negative overkill!), Väkijuoma (VJ), Armor, Weight, Injury Roll, and Combat Preview!
                val inspectedId = controller.inspectedUnitId ?: selectedOrder?.targetUnitId
                val inspected = inspectedId?.let { state.gladiatorById(it) }
                if (inspected != null && (!inspected.isAlive || inspected.team == TeamSide.ENEMY)) {
                    val cls = DefaultContentRegistry.classes[inspected.classId]
                    val combatPreview = if (inspected.isAlive && inspected.team == TeamSide.ENEMY) controller.computeCombatPreview() else null
                    val borderColor = when {
                        !inspected.isAlive -> KalevalaColors.EnemyTeamCrimson
                        combatPreview != null && !combatPreview.inRange -> KalevalaColors.EmberOrange
                        losPreview == null || losPreview.visibilityRatio >= 0.95f -> KalevalaColors.ForestEmerald
                        losPreview.hasLineOfSight -> KalevalaColors.BurnishedGold
                        else -> KalevalaColors.EnemyTeamCrimson
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = KalevalaColors.DeepNight.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, borderColor)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val titleColor = if (inspected.team == TeamSide.PLAYER) KalevalaColors.PlayerTeamBlue else KalevalaColors.EnemyTeamCrimson
                                Text(
                                    text = "${inspected.name} • ${cls?.displayNameEn ?: ""}",
                                    color = titleColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "[Sheet]",
                                    color = KalevalaColors.BrightGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { controller.openBattleCharacterSheet(inspected.id) }
                                )
                                Text(
                                    text = "✕",
                                    color = KalevalaColors.MutedAsh,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable { controller.dismissUnitInspection() }
                                )
                            }

                            // HP (including exact negative overkill!), Väkijuoma (VJ), Armor & Weight!
                            Text(
                                text = "HP ${inspected.hp}/${inspected.maxHp} • Väkijuoma ${inspected.vaki}/${inspected.maxVaki} • A${inspected.effectiveArmor()} • Wt ${inspected.weight}",
                                color = KalevalaColors.ParchmentText,
                                fontSize = 10.sp
                            )

                            if (!inspected.isAlive) {
                                Text(
                                    text = "KNOCKED OUT (${inspected.hp} HP) • ${inspected.battleInjurySeverity.labelEn} (${inspected.battleInjuryCycles * 2}w)",
                                    color = KalevalaColors.EnemyTeamCrimson,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (inspected.lastFatalBlowEn != null) {
                                    Text(
                                        text = inspected.lastFatalBlowEn!!,
                                        color = KalevalaColors.ParchmentText,
                                        fontSize = 10.sp
                                    )
                                }
                            } else {
                                if (inspected.activeVerse != null) {
                                    Text(
                                        text = "Chanting: ${DefaultContentRegistry.abilities[inspected.activeVerse!!.abilityId]?.displayNameEn} (v${inspected.activeVerse!!.verseLevel})",
                                        color = KalevalaColors.RuneCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (combatPreview != null) {
                                    val reachText = if (combatPreview.inRange) {
                                        "Hit ${combatPreview.hitChancePct}% • Crit ${combatPreview.critChancePct}% • ~${combatPreview.estimatedDamage} dmg"
                                    } else {
                                        "Out of reach (${combatPreview.distanceSubCells} / R${combatPreview.maxRangeSubCells})"
                                    }
                                    Text(reachText, color = borderColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (losPreview != null) {
                                    Text(
                                        text = "LoS: ${losPreview.coverLabelEn}" +
                                            if (losPreview.allowsNeedleEyeCrit) " • Crit Bypass!" else "",
                                        color = borderColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Move Range Hint Chip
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
                                "Drag hero · Hold skill for info"
                            },
                            color = if (pathLen > 0) KalevalaColors.BrightGold else KalevalaColors.MutedAsh,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                // Collapsible Battle Log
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
                                Text("BATTLE LOG", color = KalevalaColors.BrightGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                                        text = "+${controller.lastBattleGoldEarned} Gold (Treasury: ${controller.dynasty.gold}g)",
                                        color = KalevalaColors.BrightGold,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                val injuredAllies = state.gladiators.filter { it.team == TeamSide.PLAYER && !it.isAlive }
                                if (injuredAllies.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    injuredAllies.forEach { fallen ->
                                        Text(
                                            text = "${fallen.name}: ${fallen.hp} HP → ${fallen.battleInjurySeverity.labelEn} (${fallen.battleInjuryCycles * 2}w)",
                                            color = KalevalaColors.EmberOrange,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { controller.returnToCamp() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = KalevalaColors.BurnishedGold,
                                            contentColor = Color(0xFF1A140B)
                                        )
                                    ) {
                                        Text("Return to Camp", fontWeight = FontWeight.Bold)
                                    }
                                    if (!controller.isCurrentBattleLeagueMatch) {
                                        OutlinedButton(onClick = { controller.startBattle(isLeagueMatch = false) }) {
                                            Text("Rematch", color = KalevalaColors.ParchmentText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. BOTTOM PORTRAIT THUMB ZONE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KalevalaColors.ForgedIron)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 4A. Player Gladiator Cards (Tap dead card to inspect overkill & injury; Long-Press ANY card for Character Sheet!)
                val playerUnits = state.gladiators.filter { it.team == TeamSide.PLAYER }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    playerUnits.forEach { unit ->
                        GladiatorHudCard(
                            unit = unit,
                            order = controller.playerOrders[unit.id],
                            isSelected = unit.id == controller.selectedGladiatorId || unit.id == controller.inspectedUnitId,
                            modifier = Modifier.weight(1f),
                            onClick = { controller.onTapAllyCard(unit.id) },
                            onLongClick = { controller.openBattleCharacterSheet(unit.id) }
                        )
                    }
                }

                // 4B. Context Abilities (Tap to select; LONG-PRESS any skill/rune/song/block for full live modifier breakdown!)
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
                                onClick = { controller.selectAbility(ab.id) },
                                onLongClick = { controller.inspectAbilityForSelected(ab.id) }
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

                // 4C. READY Button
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

        // Long-Press Ability Breakdown Modal
        val breakdown = controller.inspectedAbilityBreakdown
        if (breakdown != null) {
            AbilityBreakdownDialog(
                breakdown = breakdown,
                onDismiss = { controller.dismissAbilityBreakdown() }
            )
        }

        // Full Character Sheet Modal
        val sheet = controller.characterSheetModal
        if (sheet != null) {
            CharacterSheetDialog(
                sheet = sheet,
                onDismiss = { controller.dismissCharacterSheet() }
            )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GladiatorHudCard(
    unit: GladiatorState,
    order: GladiatorOrder?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val borderColor = when {
        !unit.isAlive && isSelected -> KalevalaColors.EnemyTeamCrimson
        !unit.isAlive -> KalevalaColors.HearthRed.copy(alpha = 0.45f)
        isSelected -> KalevalaColors.BrightGold
        else -> KalevalaColors.PlayerTeamBlue.copy(alpha = 0.4f)
    }
    val hasOrder = order != null && (order.abilityId != null || order.movePath.isNotEmpty())
    val verse = unit.activeVerse

    Surface(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        ),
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
                    color = if (unit.isAlive) KalevalaColors.ParchmentText else KalevalaColors.EnemyTeamCrimson,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasOrder && unit.isAlive) {
                    Text("✓", color = KalevalaColors.ForestEmerald, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }

            // HP Bar
            Spacer(modifier = Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { (unit.hp.coerceAtLeast(0).toFloat() / unit.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (unit.isAlive) KalevalaColors.ForestEmerald else KalevalaColors.EnemyTeamCrimson,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
            // Väkijuoma Bar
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
                !unit.isAlive -> "KO ${unit.hp} • ${unit.battleInjurySeverity.labelEn.substringBefore(' ')}"
                unit.isKnockedDown -> "KNOCKED"
                verse != null -> "RUNE v${verse.verseLevel}"
                else -> "HP ${unit.hp} · VJ ${unit.vaki} · A${unit.effectiveArmor()}"
            }
            Text(
                text = statusTag,
                color = when {
                    !unit.isAlive -> KalevalaColors.EnemyTeamCrimson
                    verse != null -> KalevalaColors.RuneCyan
                    unit.isKnockedDown -> KalevalaColors.EmberOrange
                    else -> KalevalaColors.MutedAsh
                },
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AbilityChip(
    ability: AbilityDefinition,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = when (ability.category) {
        AbilityCategory.RUNOLAULU_CHANNELED,
        AbilityCategory.RUNOLAULU_PREPARATORY -> KalevalaColors.RuneCyan
        AbilityCategory.SPELL -> KalevalaColors.EmberOrange
        AbilityCategory.DEFENSE -> KalevalaColors.PlayerTeamBlue
        else -> KalevalaColors.BurnishedGold
    }

    Surface(
        modifier = Modifier.combinedClickable(
            onClick = { if (enabled) onClick() },
            onLongClick = onLongClick // Long-press ALWAYS works so you can inspect any skill/rune/block anytime!
        ),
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
                append("${ability.vakiCost} VJ")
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
