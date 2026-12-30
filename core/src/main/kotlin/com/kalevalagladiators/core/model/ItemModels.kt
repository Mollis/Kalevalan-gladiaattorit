package com.kalevalagladiators.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class EquipSlot {
    WEAPON,
    OFFHAND,
    ARMOR,
    SCROLL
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
    val bonusVaki: Int = 0,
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
    val armorId: String? = null,
    val scrollId: String? = null
) {
    fun equippedItemIds(): List<String> = listOfNotNull(weaponId, offhandId, armorId, scrollId)

    fun withSlot(slot: EquipSlot, itemId: String?): EquipmentLoadout = when (slot) {
        EquipSlot.WEAPON -> copy(weaponId = itemId)
        EquipSlot.OFFHAND -> copy(offhandId = itemId)
        EquipSlot.ARMOR -> copy(armorId = itemId)
        EquipSlot.SCROLL -> copy(scrollId = itemId)
    }

    fun getSlot(slot: EquipSlot): String? = when (slot) {
        EquipSlot.WEAPON -> weaponId
        EquipSlot.OFFHAND -> offhandId
        EquipSlot.ARMOR -> armorId
        EquipSlot.SCROLL -> scrollId
    }
}

/**
 * Milestone 2 Shop & Item Catalog.
 * Includes:
 *  - 15 Armors: 3 Weights (Light, Medium, Heavy) x 5 Tiers (Cloth Rag -> Willow -> Carved Wood -> Mythic Weave -> Mahti)
 *  - Weapons across 1H Short, 2H Long, Bows, and Rune Staves
 *  - Shields & Off-hand Kantele/Rune Focuses
 *  - Buyable Spell / Runolaulu Scrolls
 */
object ItemCatalog {

    private fun buildArmorItems(): List<ItemDefinition> {
        val result = ArrayList<ItemDefinition>(15)

        // (tier, basePrice, lightArmor, medArmor, heavyArmor, bonusHpBase, specialMagicPct, specialVaki)
        data class TierSpec(
            val tier: ItemTier,
            val basePrice: Int,
            val lightArmor: Int,
            val medArmor: Int,
            val heavyArmor: Int,
            val baseHp: Int,
            val magicPct: Float,
            val vakiBonus: Int
        )

        val specs = listOf(
            TierSpec(ItemTier.T1_CLOTH_RAG, 90, lightArmor = 1, medArmor = 2, heavyArmor = 3, baseHp = 2, magicPct = 0f, vakiBonus = 0),
            TierSpec(ItemTier.T2_WILLOW, 180, lightArmor = 2, medArmor = 3, heavyArmor = 5, baseHp = 5, magicPct = 0f, vakiBonus = 1),
            TierSpec(ItemTier.T3_CARVED_WOOD, 320, lightArmor = 3, medArmor = 5, heavyArmor = 7, baseHp = 9, magicPct = 0.05f, vakiBonus = 2),
            TierSpec(ItemTier.T4_MYTHIC_WEAVE, 540, lightArmor = 4, medArmor = 6, heavyArmor = 9, baseHp = 14, magicPct = 0.10f, vakiBonus = 4),
            TierSpec(ItemTier.T5_MAHTI, 860, lightArmor = 6, medArmor = 8, heavyArmor = 11, baseHp = 20, magicPct = 0.15f, vakiBonus = 6)
        )

        for (s in specs) {
            // LIGHT: agile, +move or +Väki/magic, light weight
            result.add(
                ItemDefinition(
                    id = "armor_light_t${s.tier.tierNum}",
                    nameKey = "item.armor_light_t${s.tier.tierNum}",
                    displayNameEn = "Light ${s.tier.labelEn}",
                    flavorFi = "Kevyt ${s.tier.flavorFi}",
                    slot = EquipSlot.ARMOR,
                    tier = s.tier,
                    armorWeight = ArmorWeight.LIGHT,
                    priceGold = s.basePrice,
                    bonusHp = s.baseHp,
                    bonusArmor = s.lightArmor,
                    bonusVaki = s.vakiBonus + 1,
                    bonusWeight = 0,
                    moveDeltaSubCells = if (s.tier.tierNum >= 4) 1 else 0,
                    magicDamageBonusPct = s.magicPct,
                    descriptionEn = "Tier ${s.tier.tierNum} Light armor (${s.tier.flavorFi}). Nimble footing with Väki/magic resonance."
                )
            )
            // MEDIUM: balanced protection & steady movement
            result.add(
                ItemDefinition(
                    id = "armor_medium_t${s.tier.tierNum}",
                    nameKey = "item.armor_medium_t${s.tier.tierNum}",
                    displayNameEn = "Medium ${s.tier.labelEn}",
                    flavorFi = "Keski ${s.tier.flavorFi}",
                    slot = EquipSlot.ARMOR,
                    tier = s.tier,
                    armorWeight = ArmorWeight.MEDIUM,
                    priceGold = (s.basePrice * 1.15f).toInt(),
                    bonusHp = s.baseHp + 4,
                    bonusArmor = s.medArmor,
                    bonusVaki = s.vakiBonus / 2,
                    bonusWeight = 2,
                    moveDeltaSubCells = 0,
                    magicDamageBonusPct = s.magicPct * 0.5f,
                    descriptionEn = "Tier ${s.tier.tierNum} Medium armor (${s.tier.flavorFi}). Balanced defense and collision poise."
                )
            )
            // HEAVY: peak armor & collision weight, -1 move on lower tiers
            result.add(
                ItemDefinition(
                    id = "armor_heavy_t${s.tier.tierNum}",
                    nameKey = "item.armor_heavy_t${s.tier.tierNum}",
                    displayNameEn = "Heavy ${s.tier.labelEn}",
                    flavorFi = "Raskas ${s.tier.flavorFi}",
                    slot = EquipSlot.ARMOR,
                    tier = s.tier,
                    armorWeight = ArmorWeight.HEAVY,
                    priceGold = (s.basePrice * 1.30f).toInt(),
                    bonusHp = s.baseHp + 9,
                    bonusArmor = s.heavyArmor,
                    bonusWeight = 4 + s.tier.tierNum,
                    moveDeltaSubCells = if (s.tier.tierNum >= 5) 0 else -1,
                    descriptionEn = "Tier ${s.tier.tierNum} Heavy armor (${s.tier.flavorFi}). Maximum armor & collision knockdown mass."
                )
            )
        }
        return result
    }

    private fun buildWeapons(): List<ItemDefinition> = listOf(
        // Short 1H Melee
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
        // Long 2H Melee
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
        // Bows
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
        // Rune Staves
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
            descriptionEn = "Channeler's staff: +10% Magic Damage, +4 Max Väki."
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
            descriptionEn = "Mythic catalyst: +22% Magic Damage, +8 Max Väki."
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
            descriptionEn = "Väinämöinen-style kantele focus: +12% Magic Damage, +6 Max Väki."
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
            descriptionEn = "Teaches Ilmarinen's Spark (AoE fire blast, damages destructible cover)."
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

    val allItems: List<ItemDefinition> = buildArmorItems() + buildWeapons() + buildOffhands() + buildScrolls()
    val byId: Map<String, ItemDefinition> = allItems.associateBy { it.id }
}
