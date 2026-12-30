# Kalevalan Gladiaattorit (Gladiators of Kalevala) — Game Design Document (GDD)

> **Working Title:** Kalevalan Gladiaattorit / Gladiators of Kalevala  
> **Platform:** Native Android (Kotlin, Jetpack Compose, Google Filament 3D)  
> **Orientation:** Portrait (one-handed / thumb-friendly tactical play)  
> **Primary Language:** English (architecture built for multi-language packs, including Finnish)  
> **Mode:** Single-player campaign with endless generational loop (deterministic architecture prepared for future PvP)  
> **Theme:** Epic Kalevala Mythological Fantasy

---

## 1. High Concept

**Gladiators of Kalevala** is a turn-based **WeGo (simultaneous execution)** 3D tactical arena RPG and gladiator-company manager set in an epic mythological Kalevala world.

You manage a band of mythological warriors, hunters, priests, and rune-singers across generations. Between scheduled league matches on a bi-weekly calendar, you recruit young fighters, train skills, craft gear from magical components, research ancient legends for months-long blessings, send squads on side adventures, and manage aging veterans who eventually retire—leaving gold and permanent legacies behind.

Inside the arena, matches start 1v1 and scale up to 3v3 on a **16×16 major-tile 3D arena** subdivided into a **48×48 precision sub-grid (3×3 per major tile)**. Both sides plan orders simultaneously, then press **READY** to watch strikes, spells, rune-singing, line-of-sight shots, and physical movement collisions unfold together.

---

## 2. Core Combat Mechanics

### 2.1 Arena Grid & Precision Positioning (16×16 / 48×48)
- **Major Grid:** `16 × 16` tactical tiles (obstacles, terrain features, arena boundaries).
- **Precision Sub-Grid:** Every major tile is divided into `3 × 3` sub-cells → **`48 × 48`** total sub-cells.
- **Character Footprint & Spacing:**
  - Standard characters occupy **`1 × 1` sub-cell** with a **minimum 1 empty sub-cell separation** from every other character (Chebyshev distance ≥ 2 sub-cells between centers).
  - Multiple characters can stand within the same `3 × 3` major tile (e.g., opposite corners) as long as their sub-cells never collide and minimum separation holds.
  - Large mythological creatures/bosses (e.g., Great Bear, Hiisi Giant) may occupy `2 × 2` or `3 × 3` sub-cells.
- **Drag-to-Move Controls:**
  - Drag a selected character toward the target sub-cell/direction.
  - A dynamic 3D ground path line renders up to the character's maximum movement range, snapping cleanly to valid sub-cells and respecting obstacles.
- **Facing (Visual Only):**
  - No mechanical facing penalty.
  - Stylistically, melee fighters automatically face their most recent combat target; casters/channelers face generally forward toward their cast direction or arena center.

### 2.2 WeGo Turn Structure (Simultaneous Execution)
Every turn consists of two parts: **Planning** (player inputs orders for 1–3 active gladiators; AI secretly plans its orders) and **Simultaneous Resolution** when **READY** is tapped.

#### Turn Resolution Order
1. **Phase 0 — Start-of-Resolution & Telegraph Triggers:**
   - Resolve pre-turn buffs, channeled verse ticks, and **INT-based Telegraph Warnings** triggered by enemy preparation from the prior turn.
2. **Phase 1 — Combat Actions (Simultaneous):**
   - **Special Rule-Breakers first / integrated:** e.g., **Charge** (short move → strike) and **Parry + Step-In + Shove** (short-weapon counter vs. 2H reach).
   - **Defend / Block / Parry** stances activate.
   - **Melee strikes, Ranged shots, Direct Spells, and Runolaulu (casting/channeling)** resolve simultaneously based on current positions.
   - **Damage, Armor reduction, Status effects, Knockdowns, and Concentration checks** are applied.
3. **Phase 2 — Movement & Collisions (Simultaneous):**
   - Surviving, non-immobilized characters move along their plotted sub-grid paths simultaneously in discrete micro-steps.
   - **Collision Resolution:** When two moving characters' paths intersect or violate the minimum 1-sub-cell separation:
     - Compare **Build / Strength / Weight** vs. **Agility**.
     - The heavier/stronger fighter has an advantage to **knock down** the opponent.
     - The more agile fighter rolls **AGI** to **sidestep/dodge** the collision cleanly — and on a **critical agility roll**, can even **trip** the charging enemy!
4. **Phase 3 — End-of-Turn Channeling & Telegraph Checks:**
   - Characters who chose a **Preparatory / Channeled Rune** begin singing/channeling for the next turn.
   - **INT Telegraph Check:** Enemy casters beginning a rune or preparing magic can be spotted by allied high-INT characters (e.g., Battle-Priest, Rune-Singer). On success, a tactical bark/callout appears (e.g., *"Watch out, Berserker — the Rune-Singer is reaching into his pouch, brace yourself!"*), granting the warned ally a small defense or counter-attack bonus against the incoming spell/rune on the next turn.

### 2.3 Melee Reach Tiers & Short-Weapon Counterplay
The 48×48 sub-grid enables granular weapon reach:
- **Short Melee (Daggers, Short Swords, 1H + Shield):** Requires adjacent spacing (`2` sub-cells center-to-center, i.e., 1 empty sub-cell gap).
- **Long 2H Melee (Spears, Poleaxes, Greatswords, Long Staves):** Reaches further (`3–4` sub-cells).
- **Short-Weapon Counter Skills:** Short-weapon classes have dedicated techniques to contest 2H reach:
  - *Lunge Strike:* Attack at 2H reach for reduced damage.
  - *Parry & Step-In:* Parry an incoming strike, slip inside the opponent's guard, and deliver a small shove (potentially forcing a concentration check or breaking spacing).

### 2.4 Obstacles, Line of Sight (LoS) & Critical "Thread-the-Needle"
- Arenas contain 3D obstacles (pillars, boulders, felled trunks, ice blocks, forge anvils).
- Architecture includes obstacle HP/material flags so **destructible obstacles** can be enabled in later milestones.
- **Multi-Ray LoS Calculation:**
  - Ranged attacks (bows, slings, targeted spells) cast multiple rays across the target's bounding area on the 48×48 sub-grid.
  - **100% clear** → Full base hit chance.
  - **Partially obscured** (e.g., 20%–75% visible around a pillar) → Proportionally reduced hit chance.
  - **Critical Hit Bypass:** Even against heavy partial cover (or narrow gaps), a **Critical Hit** can thread the needle and find its way past—or through—light obstacles!

### 2.5 Health, Armor & Magic (Runolaulu)
- **Defense Model:** Pure **HP + Armor** (flat and/or percentage mitigation from equipped armor, buffs, and blocking).
- **Magic & Runolaulu (Rune-Singing):**
  - Resource: **Väki (Spirit/Mana)** pool regenerating slightly each turn + ability cooldowns where appropriate.
  - **Direct Spells:** Instant offensive, defensive, or utility spells (e.g., Frost Shard, Forge Spark, Blood-Stanch, Ward).
  - **Preparatory Runes:** Begun at end of Turn N, unleash full effect on Turn N+1 (telegraphed & counterable).
  - **Channeled & Escalating Runes (*Mahtisäe* / Power Verse):**
    - Examples: *Healing Ray* (continuous healing beam), *Ukko's Verse / Ukkonooan säe* (+2 Armor to all allies while sung).
    - **Escalation:** Sustaining a verse across consecutive turns escalates it (**Verse 1 → Verse 2 → Mahtisäe**) for dramatic payoff if the team protects the singer.
    - **Interruption Rules:**
      - **Knockdown** → Immediately breaks concentration and ends the verse.
      - **Pushback / Shove / Light Hit** → Does *not* auto-cancel; triggers a **Concentration Check** (Spirit/INT vs. impact).

---

## 3. Races & 12 Gladiator Classes

### 3.1 Mythological Races (Recruitment Age 18–26, Retirement Age 40–60)
| Race | Kalevala Inspiration | Retire Age | Identity & Core Traits |
|---|---|---:|---|
| **Kaleva Human** | Kalevalaiset | 40 | Balanced, fast XP growth, adaptable to every class. |
| **Forge-Dwarf** | Sepänväki | 60 | Long career, high HP/Armor affinity, heavy collision weight, slower speed. |
| **Forest-Kin** | Metsänväki (Tapio) | 50 | High Agility & LoS precision, collision dodge/trip bonus. |
| **Northborn** | Pohjolan kasvatti | 45 | High Strength & Frost resistance, faster injury recovery. |
| **Hiisi-Blooded** | Hiidenväki | 55 | Fierce crits & raw Strength/Väki, lower base defense. |
| **Water-Kin** | Ahtolaiset | 48 | High INT & Väki, strong Concentration & Telegraph warning chance. |

### 3.2 The 12 Gladiator Classes
Structured as **1 Tank · 3 Melee · 2 Melee Support · 2 Ranged Support · 4 Spellcaster/Healer/Ranged**:

| # | Class (EN / FI Flavor) | Role | Signature Mechanics |
|---|---|---|---|
| 1 | **Shieldbearer** (*Kilpisoturi*) | Tank | Heavy shield block, body-blocking collisions, guard ally, shove. |
| 2 | **Bear Berserker** (*Karhunväki*) | Melee | Charge (move+strike), heavy collision knockdowns, high-burst cleave. |
| 3 | **Spearwarden** (*Keihäsrautio*) | Melee | 2H reach (3–4 sub-cells), brace against charges, spacing control. |
| 4 | **Blade Skirmisher** (*Puukkosoturi*) | Melee | Short 1H/daggers, Parry + Step-In + Shove, AGI trip-on-collision crits. |
| 5 | **Forge-Smith** (*Seppä-vartija*) | Melee Support | Mid-line hammer; bolsters ally armor, sparks, knocks back foes. |
| 6 | **War-Chanter** (*Sotahuutaja*) | Melee Support | Short combat verses boosting team speed, hit%, and collision force. |
| 7 | **Woodsman Hunter** (*Metsästäjä*) | Ranged Support | Bows & snares; slows enemy movement, marks targets to boost team LoS hit%. |
| 8 | **Battle-Priest** (*Käräjäpappi*) | Ranged Support | High-INT Telegraph warner, anti-magic wards, cleanses, light ranged strikes. |
| 9 | **Rune-Singer** (*Tietäjä*) | Spellcaster | Master of **Runolaulu** & escalating **Mahtisäe** (Ukko's Verse, Thunder/Frost). |
| 10 | **Blood-Stancher** (*Parantaja*) | Healer | *Verensulku*, channeled Healing Ray, concentration shields, lowers injury severity. |
| 11 | **Longbow Marksman** (*Jousimestari*) | Ranged | High-precision sniper; excels at partial-cover shots and needle-eye crits. |
| 12 | **Frost & Fire Sorcerer** (*Pohjolan Velho*) | Spellcaster | Direct AoE spells (Ice Storm, Forge Flame, Fog) punishing positioning. |

---

## 4. Meta-Game, Calendar & Generational Dynasty

### 4.1 Calendar & Season Structure
- **1 Year = 24 Bi-Weekly Cycles** (2 ticks per month, 12 months per year).
  - Cleanly maps to all durations: injuries (1–4 months = 2–8 ticks), legend research (6–12 months = 12–24 ticks), legend blessings (3–6 months = 6–12 ticks).
- **Scheduled Season Calendar:**
  - Fixed league match days, mid-season rest/holiday weeks, recruitment fairs, and Championship / Kalevala Special Tournament dates.
  - Between matches, the player spends bi-weekly cycles on training, healing, jobs, shopping, forging, legend research, and side adventures.

### 4.2 Roster, Injuries, Aging & Retirement (No Permadeath)
- **Roster Size:** Up to **3 active** gladiators in an arena match; up to **6 in reserve** (max 9 total, or expandable starting from smaller camp; **3–6 gladiators** can be deployed to meta-events/expeditions).
- **Injuries (No Permadeath):**
  - Defeated gladiators do not die permanently.
  - Severe knockouts cause **Injuries (1–4 months / 2–8 ticks)** preventing arena participation until healed.
  - Lighter blows may leave temporary **Battle Scars (2–6 weeks / 1–3 ticks)** with mild stat penalties.
- **Aging & Retirement:**
  - Fighters are recruited aged **18–26** and age naturally each year.
  - Upon reaching their race's retirement age (**40–60**), the gladiator retires honorably:
    - Leaves the team **50% of their equipped gear value in Gold**.
    - Grants **1 Legacy** (e.g., permanent guild heirloom, +training bonus for a class, ancestral banner passive, or named weapon/rune memory).

### 4.3 Between-Match Activities
- **Training Grounds:** Improve attributes, weapon proficiencies, and class abilities.
- **Tavern / Recruitment & Market:** Hire young rookies (18–26), dismiss or sell/transfer veterans.
- **Shop & Smithy:**
  - *Phase 1:* Basic weapons, shields, armor, and spell scrolls.
  - *Phase 2+:* Deep itemization with affixes (e.g., `+10% Magic Damage`, `+1 Reach`, frost resistance) and crafting using **Magic Components (*Taikaosat*)** (Hiisi Bone, Pohjola Ice Shard, Sampo Fragment, Bear Claw).
- **Legend Research (*Legendojen tutkiminen*):**
  - Long-term project lasting **6–12 months** (12–24 cycles).
  - Unlocks a powerful **3–6 month** reward: a legendary temporary artifact/consumable, an ancient spell, or a **Racial/Class Blessing** (e.g., doubling a race's racial traits for 3 months).
- **Jobs, Contracts & Side Adventures (*Työt & Sivuseikkailut*):**
  - Deploy 3–6 gladiators on narrative choices and special encounters (beast hunts, ruin delves, village defense) to earn gold, XP, and magic components.

---

## 5. Campaign Progression, Leagues & Endgame

### 5.1 Divisions & Endless Dynasty Loop
- **Division Ladder:** **Division 10 → Division 1 → Championship League (*Mestaruussarja*)**.
- **Promotion & Relegation:**
  - Finish top of your division to promote; finish bottom to relegate.
  - Economic mismanagement or losing 2–3 core veterans to retirement in the same off-season can genuinely force a rebuild and relegation risk—creating an authentic endless generational story.

### 5.2 Kalevala Special Tournaments & Main Story Arc
Winning the **Championship League** qualifies the team in the following season for the mythical **Kalevala Special Tournaments** (tied to the main storyline):
1. **Village Ring** (*Kyläkäräjät*) — Proving ground of old clans.
2. **Sacred Grove** (*Hiidenlehto*) — Forest spirits, dense cover, Tapio's trials.
3. **Smith's Forge** (*Sepän Ahjo*) — Ilmarinen's iron arena, fire & steel hazards.
4. **Pohjola's Ice** (*Pohjolan Jääkehä*) — Louhi's frozen court, frost magic & northern champions.
5. **Tuonela / Sampo's Hall** (*Tuonelan Portit / Sammon Sali*) — Mythic climax for legendary titles, relics, and forbidden verses.

- **Endgame Goal:** Win multiple Championship League titles and conquer all 5 Kalevala Special Tournaments to achieve Legendary Hall-of-Fame status — while allowing the player to continue playing infinitely across new seasons and generations.

---

## 6. Visual Direction, Camera & Portrait UI

- **Visual Style:** **Epic Kalevala** — rich carved timber, mossy runestones, iron braziers, glowing mythic runes, northern twilight lighting, crisp readable silhouettes rendered via **Google Filament PBR**.
- **Camera:** Elevated 3D angle starting **behind the selected character**, with adjustable pitch/orbit and smooth pinch-to-zoom.
- **Portrait Layout:**
  - **Top Bar:** Turn counter, Phase indicator, Team HP summary, Camera preset/reset button.
  - **Center Viewport (~65% height):** Interactive Google Filament 3D arena (tap to select, drag to plot movement line, tap target to inspect LoS% and attack/cast).
  - **Bottom Thumb Zone:**
    - Active Gladiator switcher (1–3 cards showing HP, Väki, order status).
    - Context action bar (Strike / Spell / Runolaulu / Block / Prepare).
    - Prominent **READY** button to trigger simultaneous WeGo resolution.
- **Combat Feed / Telegraph Banner:** Atmospheric banner over upper-middle edge for INT warnings (*"Watch out..."*), critical needle-eye shots, and Mahtisäe completions.
