package com.kalevalagladiators.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class EquipSlot(val labelEn: String, val flavorFi: String) {
    WEAPON("Weapon", "Ase"),
    OFFHAND("Off-Hand", "Kilpi / Fokus"),
    HELMET("Helmet", "Kypärä"),
    CHEST("Chest", "Haarniska"),
    LEGS("Legs", "Housut"),
    BOOTS("Boots", "Kengät"),
    SCROLL("Scroll", "Käärö");

    val isClothingArmor: Boolean
        get() = this == HELMET || this == CHEST || this == LEGS || this == BOOTS
}

@Serializable
enum class ArmorWeight(val labelEn: String) {
    LIGHT("Light"),
    MEDIUM("Medium"),
    HEAVY("Heavy")
}

@Serializable
enum class ItemTier(val tierNum: Int, val labelEn: String, val flavorFi: String) {
    T1_CLOTH_RAG(1, "Cloth Rag", "Kangasriepu"),
    T2_WILLOW(2, "Willow", "Pajupanssari"),
    T3_CARVED_WOOD(3, "Carved Wood", "Työstetty puupanssari"),
    T4_MYTHIC_WEAVE(4, "Mythic Weave", "Myyttinen riepu"),
    T5_MAHTI(5, "Mahti", "Mahti")
}

@Serializable
data class ItemDefinition(
    val id: String,
    val nameKey: String,
    val displayNameEn: String,
    val flavorFi: String,
    val slot: EquipSlot,
    val tier: ItemTier = ItemTier.T1_CLOTH_RAG,
    val armorWeight: ArmorWeight? = null,
    val weaponReachTier: ReachTier? = null,
    val priceGold: Int,
    val bonusHp: Int = 0,
    val bonusArmor: Int = 0,
    val bonusDamage: Int = 0,
    val bonusVaki: Int = 0, // Väkijuoma max pool bonus
    val bonusWeight: Int = 0,
    val moveDeltaSubCells: Int = 0,
    val bonusReachSubCells: Int = 0,
    val bonusCritChance: Float = 0f,
    val magicDamageBonusPct: Float = 0f, // e.g. 0.10f => +10% Magic Damage
    val bonusBlockArmor: Int = 0,
    val grantedAbilityId: AbilityId? = null,
    val descriptionEn: String
)

@Serializable
data class EquipmentLoadout(
    val weaponId: String? = null,
    val offhandId: String? = null,
    val helmetId: String? = null,
    val chestId: String? = null,
    val legsId: String? = null,
    val bootsId: String? = null,
    val scrollId: String? = null
) {
    fun equippedItemIds(): List<String> =
        listOfNotNull(weaponId, offhandId, helmetId, chestId, legsId, bootsId, scrollId)

    fun totalGearGoldValue(): Int =
        equippedItemIds().mapNotNull { ItemCatalog.byId[it]?.priceGold }.sum()

    fun withSlot(slot: EquipSlot, itemId: String?): EquipmentLoadout = when (slot) {
        EquipSlot.WEAPON -> copy(weaponId = itemId)
        EquipSlot.OFFHAND -> copy(offhandId = itemId)
        EquipSlot.HELMET -> copy(helmetId = itemId)
        EquipSlot.CHEST -> copy(chestId = itemId)
        EquipSlot.LEGS -> copy(legsId = itemId)
        EquipSlot.BOOTS -> copy(bootsId = itemId)
        EquipSlot.SCROLL -> copy(scrollId = itemId)
    }

    fun getSlot(slot: EquipSlot): String? = when (slot) {
        EquipSlot.WEAPON -> weaponId
        EquipSlot.OFFHAND -> offhandId
        EquipSlot.HELMET -> helmetId
        EquipSlot.CHEST -> chestId
        EquipSlot.LEGS -> legsId
        EquipSlot.BOOTS -> bootsId
        EquipSlot.SCROLL -> scrollId
    }
}

/**
 * Milestone 3 Shop & Item Catalog:
 *  - 4 Wearable Armor Slots (Helmet, Chest, Legs, Boots) x 3 Weights (Light, Medium, Heavy) x 5 Kalevala Tiers
 *    (Cloth Rag / Kangasriepu -> Willow / Pajupanssari -> Carved Wood / Työstetty puupanssari -> Mythic Weave / Myyttinen riepu -> Mahti)
 *  - Weapons (1H Short, 2H Long, Bows, Rune Staves)
 *  - Off-Hands (Shields & Kantele Focus)
 *  - Spell / Runolaulu Scrolls
 */
object ItemCatalog {

    private fun buildClothingArmorItems(): List<ItemDefinition> {
        val result = ArrayList<ItemDefinition>(60)

        data class TierBase(
            val tier: ItemTier,
            val chestBasePrice: Int,
            val chestLightArmor: Int,
            val chestMedArmor: Int,
            val chestHeavyArmor: Int,
            val chestBaseHp: Int,
            val magicPct: Float,
            val vakiBonus: Int
        )

        val tiers = listOf(
            TierBase(ItemTier.T1_CLOTH_RAG, 80, 1, 2, 3, 2, 0f, 0),
            TierBase(ItemTier.T2_WILLOW, 160, 2, 3, 4, 5, 0.02f, 1),
            TierBase(ItemTier.T3_CARVED_WOOD, 290, 3, 4, 6, 8, 0.04f, 2),
            TierBase(ItemTier.T4_MYTHIC_WEAVE, 480, 4, 5, 8, 12, 0.07f, 3),
            TierBase(ItemTier.T5_MAHTI, 760, 5, 7, 10, 18, 0.10f, 5)
        )

        data class SlotSpec(
            val slot: EquipSlot,
            val idPrefix: String,
            val pieceNameEn: String,
            val pieceNameFi: String,
            val priceScale: Float,
            val armorScale: Float,
            val hpScale: Float,
            val weightScale: Float
        )

        val slotSpecs = listOf(
            SlotSpec(EquipSlot.HELMET, "helm", "Helm", "Kypärä", 0.65f, 0.55f, 0.55f, 0.45f),
            SlotSpec(EquipSlot.CHEST, "chest", "Armor", "Haarniska", 1.00f, 1.00f, 1.00f, 1.00f),
            SlotSpec(EquipSlot.LEGS, "legs", "Greaves", "Housut", 0.75f, 0.70f, 0.70f, 0.65f),
            SlotSpec(EquipSlot.BOOTS, "boots", "Boots", "Kengät", 0.60f, 0.45f, 0.45f, 0.40f)
        )

        for (sp in slotSpecs) {
            for (t in tiers) {
                for (w in ArmorWeight.entries) {
                    val weightPriceMult = when (w) {
                        ArmorWeight.LIGHT -> 1.00f
                        ArmorWeight.MEDIUM -> 1.15f
                        ArmorWeight.HEAVY -> 1.30f
                    }
                    val baseArmor = when (w) {
                        ArmorWeight.LIGHT -> t.chestLightArmor
                        ArmorWeight.MEDIUM -> t.chestMedArmor
                        ArmorWeight.HEAVY -> t.chestHeavyArmor
                    }
                    val armor = (baseArmor * sp.armorScale).roundToInt().coerceAtLeast(1)
                    val hp = ((t.chestBaseHp + when (w) {
                        ArmorWeight.LIGHT -> 0
                        ArmorWeight.MEDIUM -> 2
                        ArmorWeight.HEAVY -> 5
                    }) * sp.hpScale).roundToInt().coerceAtLeast(1)

                    val weight = when (w) {
                        ArmorWeight.LIGHT -> 0
                        ArmorWeight.MEDIUM -> (2 * sp.weightScale).roundToInt().coerceAtLeast(1)
                        ArmorWeight.HEAVY -> ((3 + t.tier.tierNum) * sp.weightScale).roundToInt().coerceAtLeast(1)
                    }

                    // Boots affect movement speed! Light high-tier boots give +1 Move; Heavy chest/boots can give -1 Move on low tiers
                    val moveDelta = when {
                        sp.slot == EquipSlot.BOOTS && w == ArmorWeight.LIGHT && t.tier.tierNum >= 2 -> 1
                        sp.slot == EquipSlot.BOOTS && w == ArmorWeight.MEDIUM && t.tier.tierNum >= 5 -> 1
                        sp.slot == EquipSlot.CHEST && w == ArmorWeight.HEAVY && t.tier.tierNum <= 3 -> -1
                        else -> 0
                    }

                    // Helmet & Light pieces boost Väkijuoma & Magic power
                    val vakiBonus = when {
                        w == ArmorWeight.LIGHT -> t.vakiBonus + (if (sp.slot == EquipSlot.HELMET) 2 else 1)
                        w == ArmorWeight.MEDIUM && sp.slot == EquipSlot.HELMET -> (t.vakiBonus / 2) + 1
                        else -> 0
                    }
                    val magicPct = when (w) {
                        ArmorWeight.LIGHT -> t.magicPct * (if (sp.slot == EquipSlot.HELMET) 1.25f else 0.75f)
                        ArmorWeight.MEDIUM -> t.magicPct * 0.4f
                        ArmorWeight.HEAVY -> 0f
                    }
                    val critBonus = if (sp.slot == EquipSlot.BOOTS && w == ArmorWeight.LIGHT && t.tier.tierNum >= 3) {
                        0.03f * (t.tier.tierNum - 2)
                    } else 0f

                    val price = (t.chestBasePrice * sp.priceScale * weightPriceMult).roundToInt()
                    val id = "${sp.idPrefix}_${w.name.lowercase()}_t${t.tier.tierNum}"

                    result.add(
                        ItemDefinition(
                            id = id,
                            nameKey = "item.$id",
                            displayNameEn = "${w.labelEn} ${t.tier.labelEn} ${sp.pieceNameEn}",
                            flavorFi = "${w.labelEn} ${t.tier.flavorFi} (${sp.pieceNameFi})",
                            slot = sp.slot,
                            tier = t.tier,
                            armorWeight = w,
                            priceGold = price,
                            bonusHp = hp,
                            bonusArmor = armor,
                            bonusVaki = vakiBonus,
                            bonusWeight = weight,
                            moveDeltaSubCells = moveDelta,
                            bonusCritChance = critBonus,
                            magicDamageBonusPct = magicPct,
                            descriptionEn = "Tier ${t.tier.tierNum} ${w.labelEn} ${sp.pieceNameEn.lowercase()} (${t.tier.flavorFi})."
                        )
                    )
                }
            }
        }
        return result
    }

    private fun buildWeapons(): List<ItemDefinition> = listOf(
        ItemDefinition(
            id = "wpn_kaleva_puukko",
            nameKey = "item.wpn_kaleva_puukko",
            displayNameEn = "Kaleva Iron Puukko",
            flavorFi = "Rautapuukko",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T1_CLOTH_RAG,
            weaponReachTier = ReachTier.SHORT_MELEE,
            priceGold = 120,
            bonusDamage = 3,
            bonusCritChance = 0.06f,
            descriptionEn = "Swift 1H blade: +3 Dmg, +6% Crit."
        ),
        ItemDefinition(
            id = "wpn_forged_shortsword",
            nameKey = "item.wpn_forged_shortsword",
            displayNameEn = "Ilmarinen Short Sword",
            flavorFi = "Sepän lyhytmiekka",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T3_CARVED_WOOD,
            weaponReachTier = ReachTier.SHORT_MELEE,
            priceGold = 290,
            bonusDamage = 6,
            bonusCritChance = 0.08f,
            descriptionEn = "Master-forged 1H sword: +6 Dmg, +8% Crit."
        ),
        ItemDefinition(
            id = "wpn_bear_spear",
            nameKey = "item.wpn_bear_spear",
            displayNameEn = "Karhunkeihäs (2H Spear)",
            flavorFi = "Karhunkeihäs",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T2_WILLOW,
            weaponReachTier = ReachTier.LONG_2H_MELEE,
            priceGold = 210,
            bonusDamage = 5,
            bonusReachSubCells = 1,
            descriptionEn = "Long 2H spear: +5 Dmg, +1 sub-cell Reach."
        ),
        ItemDefinition(
            id = "wpn_mahti_greataxe",
            nameKey = "item.wpn_mahti_greataxe",
            displayNameEn = "Mahti Great-Axe (2H)",
            flavorFi = "Mahtikirves",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T5_MAHTI,
            weaponReachTier = ReachTier.LONG_2H_MELEE,
            priceGold = 680,
            bonusDamage = 11,
            bonusWeight = 3,
            bonusCritChance = 0.10f,
            descriptionEn = "Legendary 2H axe: +11 Dmg, +10% Crit, +3 Collision Weight."
        ),
        ItemDefinition(
            id = "wpn_tapio_yew_bow",
            nameKey = "item.wpn_tapio_yew_bow",
            displayNameEn = "Tapio's Yew Longbow",
            flavorFi = "Tapion pitkäjousi",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T3_CARVED_WOOD,
            weaponReachTier = ReachTier.RANGED,
            priceGold = 310,
            bonusDamage = 5,
            bonusCritChance = 0.12f,
            descriptionEn = "Precision bow built for Needle-Eye shots: +5 Dmg, +12% Crit."
        ),
        ItemDefinition(
            id = "wpn_birch_rune_staff",
            nameKey = "item.wpn_birch_rune_staff",
            displayNameEn = "Carved Birch Rune-Staff",
            flavorFi = "Riimusauva",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T2_WILLOW,
            weaponReachTier = ReachTier.SPELL,
            priceGold = 220,
            bonusDamage = 2,
            bonusVaki = 4,
            magicDamageBonusPct = 0.10f,
            descriptionEn = "Channeler's staff: +10% Magic Damage, +4 Max Väkijuoma."
        ),
        ItemDefinition(
            id = "wpn_sampo_scepter",
            nameKey = "item.wpn_sampo_scepter",
            displayNameEn = "Sampo Shard Staff",
            flavorFi = "Sammon sauva",
            slot = EquipSlot.WEAPON,
            tier = ItemTier.T5_MAHTI,
            weaponReachTier = ReachTier.SPELL,
            priceGold = 720,
            bonusDamage = 4,
            bonusVaki = 8,
            magicDamageBonusPct = 0.22f,
            descriptionEn = "Mythic catalyst: +22% Magic Damage, +8 Max Väkijuoma."
        )
    )

    private fun buildOffhands(): List<ItemDefinition> = listOf(
        ItemDefinition(
            id = "off_pine_buckler",
            nameKey = "item.off_pine_buckler",
            displayNameEn = "Pine Buckler",
            flavorFi = "Mäntykilpi",
            slot = EquipSlot.OFFHAND,
            tier = ItemTier.T1_CLOTH_RAG,
            priceGold = 110,
            bonusArmor = 2,
            bonusBlockArmor = 2,
            descriptionEn = "Light wooden buckler: +2 Armor, +2 Block Armor."
        ),
        ItemDefinition(
            id = "off_iron_heater",
            nameKey = "item.off_iron_heater",
            displayNameEn = "Iron-Bound Heater Shield",
            flavorFi = "Rautakilpi",
            slot = EquipSlot.OFFHAND,
            tier = ItemTier.T3_CARVED_WOOD,
            priceGold = 300,
            bonusArmor = 4,
            bonusBlockArmor = 3,
            bonusWeight = 3,
            descriptionEn = "Heavy shield: +4 Armor, +3 Block Armor, +3 Collision Weight."
        ),
        ItemDefinition(
            id = "off_kantele_focus",
            nameKey = "item.off_kantele_focus",
            displayNameEn = "Pike-Bone Kantele",
            flavorFi = "Hauenluinen kantele",
            slot = EquipSlot.OFFHAND,
            tier = ItemTier.T4_MYTHIC_WEAVE,
            priceGold = 420,
            bonusVaki = 6,
            magicDamageBonusPct = 0.12f,
            descriptionEn = "Väinämöinen-style kantele focus: +12% Magic Damage, +6 Max Väkijuoma."
        )
    )

    private fun buildScrolls(): List<ItemDefinition> = listOf(
        ItemDefinition(
            id = "scr_ukko_verse",
            nameKey = "item.scr_ukko_verse",
            displayNameEn = "Rune Scroll: Ukko's Verse",
            flavorFi = "Ukkonooan säe",
            slot = EquipSlot.SCROLL,
            tier = ItemTier.T2_WILLOW,
            priceGold = 180,
            grantedAbilityId = AbilityId.UKKO_VERSE,
            descriptionEn = "Teaches Ukko's Verse (Channeled +2 Armor to all allies, escalates to Mahtisäe)."
        ),
        ItemDefinition(
            id = "scr_healing_ray",
            nameKey = "item.scr_healing_ray",
            displayNameEn = "Rune Scroll: Healing Ray",
            flavorFi = "Parantava säde",
            slot = EquipSlot.SCROLL,
            tier = ItemTier.T2_WILLOW,
            priceGold = 190,
            grantedAbilityId = AbilityId.HEALING_RAY,
            descriptionEn = "Teaches Healing Ray (Channeled healing beam, escalates to Mahtisäe)."
        ),
        ItemDefinition(
            id = "scr_frost_nova",
            nameKey = "item.scr_frost_nova",
            displayNameEn = "Spell Scroll: Pohjola Frost Nova",
            flavorFi = "Pohjolan pakkanen",
            slot = EquipSlot.SCROLL,
            tier = ItemTier.T3_CARVED_WOOD,
            priceGold = 240,
            grantedAbilityId = AbilityId.FROST_SHARD_AOE,
            descriptionEn = "Teaches Pohjola Frost Nova (AoE frost blast & snare)."
        ),
        ItemDefinition(
            id = "scr_forge_flame",
            nameKey = "item.scr_forge_flame",
            displayNameEn = "Spell Scroll: Ilmarinen's Spark",
            flavorFi = "Ilmarisen kipinä",
            slot = EquipSlot.SCROLL,
            tier = ItemTier.T3_CARVED_WOOD,
            priceGold = 250,
            grantedAbilityId = AbilityId.FORGE_FLAME_AOE,
            descriptionEn = "Teaches Ilmarinen's Spark (AoE fire blast, shatters destructible cover)."
        ),
        ItemDefinition(
            id = "scr_thunder_mahtisae",
            nameKey = "item.scr_thunder_mahtisae",
            displayNameEn = "Mythic Scroll: Thunder Mahtisäe",
            flavorFi = "Ukkosen mahtisäe",
            slot = EquipSlot.SCROLL,
            tier = ItemTier.T4_MYTHIC_WEAVE,
            priceGold = 390,
            grantedAbilityId = AbilityId.THUNDER_MAHTISAE,
            descriptionEn = "Teaches Ukko's Thunder Verse (Preparatory lightning Mahtisäe)."
        )
    )

    val allItems: List<ItemDefinition> = buildClothingArmorItems() + buildWeapons() + buildOffhands() + buildScrolls()
    val byId: Map<String, ItemDefinition> = allItems.associateBy { it.id }
}
