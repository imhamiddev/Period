#!/usr/bin/env python3
"""The CC0 3D models (Kenney kits, https://kenney.nl, mirrored at github.com/shorepine/kenney) the home uses.

One table, two readers:
  * supabase/gen_house_catalog.py  -> adds NEW as shop items and puts every UPGRADE base into its section
  * tools/render_sprites.py        -> renders every model of UPGRADE + NEW to isometric PNG sprites

A model is "kit/name" (a .glb in 3d/<kit>/ of the mirror).  Sizes are in cells; h is the height in cells.
Flags: "t" tinted (rendered grey and multiplied by the item's colour, for pieces sold in many colours);
       "n" non-uniform fit (stretch to w x d x h, like the furniture kit pieces of v2.19), default is a uniform fit.
"""

# ------------------------------------------------------------------------------------------------------ upgrades
# an old hand drawn base -> (model, height, flags).  Footprints stay as the shop already has them.
UPGRADE = {
    # living / decor
    "beanbag": ("furniture/pillow", 0.7, "t"),
    "teddy": ("furniture/bear", 0.8, "t"),
    "r_console": ("furniture/cabinetTelevisionDoors", 0.8, "nt"),
    "r_floor_cushion": ("furniture/pillowLong", 0.3, "t"),
    "r_shoe_rack": ("furniture/bookcaseOpenLow", 0.8, "n"),
    "r_bookpile": ("furniture/books", 0.3, ""),
    "r_vase_tall": ("nature/pot_large", 0.9, "t"),
    "r_basket_blanket": ("nature/pot_small", 0.55, "t"),
    "r_statue": ("nature/statue_head", 1.1, "t"),
    "r_ladder_shelf": ("furniture/bookcaseOpen", 1.7, "nt"),
    # bed / light
    "r_floor_mirror": ("furniture/bathroomMirror", 1.7, "t"),
    "r_lantern": ("holiday/lantern", 0.9, "t"),
    "r_arc_lamp": ("furniture/lampSquareFloor", 1.8, "t"),
    # pets and kids
    "cat": ("cube-pets/animal-cat", 0.9, "t"),
    "r_dog": ("cube-pets/animal-dog", 0.95, "t"),
    "r_rabbit": ("cube-pets/animal-bunny", 0.8, "t"),
    "r_bunny": ("cube-pets/animal-bunny", 0.8, "t"),
    "r_tent": ("nature/tent_detailedClosed", 1.3, "t"),
    "gift_box": ("holiday/present-a-cube", 0.55, "t"),
    "r_pet_bed": ("furniture/cardboardBoxOpen", 0.4, "t"),
    # plants
    "r_cactus": ("nature/cactus_tall", 1.1, ""),
    "r_monstera": ("nature/plant_bushLarge", 1.0, ""),
    "r_palm": ("nature/tree_palmDetailedShort", 1.5, ""),
    "r_bamboo": ("nature/crops_bambooStageB", 1.6, ""),
    "r_bonsai": ("nature/tree_small", 0.8, ""),
    "r_sunflower": ("nature/flower_yellowC", 0.9, ""),
    "r_tulips": ("nature/flower_redB", 0.6, ""),
    "r_orchid": ("nature/flower_purpleA", 0.7, ""),
    "r_succulents": ("nature/plant_flatShort", 0.45, ""),
    "r_snake_plant": ("nature/plant_flatTall", 1.0, ""),
    "r_fern": ("nature/grass_leafsLarge", 0.75, ""),
    "r_olive": ("nature/tree_simple", 1.6, ""),
    "r_topiary": ("nature/plant_bush", 0.9, ""),
    "r_flower_vase": ("nature/flower_redC", 0.8, ""),
    # garden
    "r_tree": ("nature/tree_default", 2.4, ""),
    "r_pine": ("nature/tree_pineTallA", 2.8, ""),
    "r_apple_tree": ("nature/tree_oak", 2.3, ""),
    "r_palm_tree": ("nature/tree_palmTall", 3.0, ""),
    "r_bush": ("nature/plant_bushLarge", 1.0, ""),
    "r_hedge": ("fantasy-town/hedge", 1.1, "n"),
    "r_fence": ("nature/fence_simple", 0.9, "nt"),
    "r_bench_garden": ("holiday/bench", 0.9, "nt"),
    "r_rock": ("nature/rock_largeA", 0.9, ""),
    "r_fountain": ("fantasy-town/fountain-round", 1.2, ""),
    "r_well": ("survival/barrel", 1.0, ""),
    "r_lamp_post": ("graveyard/lightpost-single", 2.4, ""),
    # season
    "r_xmas_tree": ("holiday/tree-decorated", 2.6, ""),
    "r_snowman": ("holiday/snowman-hat", 1.4, ""),
    "r_pumpkin": ("nature/crop_pumpkin", 0.6, ""),
    "r_gift_pile": ("holiday/present-b-round", 0.7, "t"),
}

# ------------------------------------------------------------------------------------------------------ new pieces
# (id, model, name, category, section, w, d, h, price, flags)   -- price is the base price; the generator multiplies it
NEW = []
def m(id_, model, name, cat, sec, w, d, h, price, flags=""):
    NEW.append((id_, model, name, cat, sec, w, d, h, price, flags))

# ---- cube pets (pets)
S = "حیوون‌های کیوبی"
for id_, mod, name, h, pr in [
    ("beaver", "animal-beaver", "سگ‌آبی", 0.8, 45), ("bee", "animal-bee", "زنبور", 0.6, 30), ("bunny", "animal-bunny", "خرگوش کیوبی", 0.8, 40),
    ("cat", "animal-cat", "گربه‌ی کیوبی", 0.9, 40), ("caterpillar", "animal-caterpillar", "کرم ابریشم", 0.5, 30), ("chick", "animal-chick", "جوجه", 0.6, 25),
    ("cow", "animal-cow", "گاو", 1.2, 80), ("crab", "animal-crab", "خرچنگ", 0.6, 35), ("deer", "animal-deer", "گوزن", 1.5, 90),
    ("dog", "animal-dog", "سگ کیوبی", 0.95, 45), ("elephant", "animal-elephant", "فیل", 1.5, 130), ("fish", "animal-fish", "ماهی", 0.6, 30),
    ("fox", "animal-fox", "روباه", 0.9, 60), ("giraffe", "animal-giraffe", "زرافه", 2.0, 140), ("hog", "animal-hog", "گراز", 0.9, 60),
    ("koala", "animal-koala", "کوآلا", 0.9, 70), ("lion", "animal-lion", "شیر", 1.1, 110), ("monkey", "animal-monkey", "میمون", 1.0, 70),
    ("panda", "animal-panda", "پاندا", 1.0, 100), ("parrot", "animal-parrot", "طوطی", 0.9, 55), ("penguin", "animal-penguin", "پنگوئن", 0.9, 65),
    ("pig", "animal-pig", "خوک", 0.8, 50), ("polar", "animal-polar", "خرس قطبی", 1.2, 110), ("tiger", "animal-tiger", "ببر", 1.1, 110)]:
    m(f"pet_{id_}", f"cube-pets/{mod}", name, "pets", S, 1, 1, h, pr)

# ---- trees and bushes (garden)
S = "درخت و بوته"
for id_, mod, name, w, h, pr in [
    ("tree_default", "tree_default", "درخت سبز", 2, 2.4, 70), ("tree_default_fall", "tree_default_fall", "درخت پاییزی", 2, 2.4, 75), ("tree_default_dark", "tree_default_dark", "درخت سبز تیره", 2, 2.4, 70),
    ("tree_oak", "tree_oak", "درخت بلوط", 2, 2.3, 85), ("tree_oak_fall", "tree_oak_fall", "بلوط پاییزی", 2, 2.3, 90), ("tree_fat", "tree_fat", "درخت گرد", 2, 2.2, 80),
    ("tree_fat_fall", "tree_fat_fall", "درخت گرد پاییزی", 2, 2.2, 85), ("tree_tall", "tree_tall", "درخت بلند", 2, 3.2, 95), ("tree_thin", "tree_thin", "درخت باریک", 1, 2.8, 60),
    ("tree_plateau", "tree_plateau", "درخت چتری", 2, 2.2, 80), ("tree_blocks", "tree_blocks", "درخت مکعبی", 2, 2.4, 75), ("tree_cone", "tree_cone", "درخت مخروطی", 2, 2.6, 70),
    ("tree_detailed", "tree_detailed", "درخت پرشاخ", 2, 2.6, 100), ("tree_pine_b", "tree_pineTallB", "کاج بلند ب", 2, 3.0, 85), ("tree_pine_round", "tree_pineRoundA", "کاج گرد", 2, 2.4, 80),
    ("tree_pine_small", "tree_pineSmallA", "کاج کوچولو", 1, 1.5, 45), ("tree_palm_bend", "tree_palmBend", "نخل خمیده", 2, 2.8, 95), ("tree_palm_short", "tree_palmShort", "نخل کوتاه", 2, 2.0, 70)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "garden", S, w, w, h, pr)
for id_, mod, name, w, d, h, pr in [
    ("bush_detailed", "plant_bushDetailed", "بوته‌ی پرپشت", 1, 1, 0.9, 30), ("bush_large", "plant_bushLarge", "بوته‌ی بزرگ", 2, 1, 1.0, 40), ("bush_tri", "plant_bushLargeTriangle", "بوته‌ی مثلثی", 1, 1, 1.2, 35),
    ("bush_small", "plant_bushSmall", "بوته‌ی کوچیک", 1, 1, 0.5, 20)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "garden", S, w, d, h, pr)

# ---- garden: water, seating, market
m("ft_square", "fantasy-town/fountain-square", "فواره‌ی چهارگوش", "garden", "باغچه و آب", 2, 2, 1.2, 130)
m("ft_round_detail", "fantasy-town/fountain-round-detail", "فواره‌ی تزیینی", "garden", "باغچه و آب", 2, 2, 1.4, 160)
m("ft_cart", "fantasy-town/cart", "گاری چوبی", "garden", "گاری و غرفه", 2, 1, 1.0, 70)
m("ft_cart_high", "fantasy-town/cart-high", "گاری بلند", "garden", "گاری و غرفه", 2, 1, 1.4, 80)
m("ft_stall_red", "fantasy-town/stall-red", "غرفه‌ی قرمز", "garden", "گاری و غرفه", 2, 2, 2.0, 120)
m("ft_stall_green", "fantasy-town/stall-green", "غرفه‌ی سبز", "garden", "گاری و غرفه", 2, 2, 2.0, 120)
m("ft_stall_bench", "fantasy-town/stall-bench", "میز غرفه", "garden", "گاری و غرفه", 2, 1, 0.9, 50)
m("ft_stall_stool", "fantasy-town/stall-stool", "چهارپایه‌ی چوبی", "garden", "گاری و غرفه", 1, 1, 0.6, 20)
m("ft_banner_red", "fantasy-town/banner-red", "بنر قرمز", "garden", "تزیین و حصار", 1, 1, 2.2, 35)
m("ft_banner_green", "fantasy-town/banner-green", "بنر سبز", "garden", "تزیین و حصار", 1, 1, 2.2, 35)
m("ft_lantern", "fantasy-town/lantern", "فانوس باغ", "garden", "تزیین و حصار", 1, 1, 1.0, 40)
m("ft_pillar_stone", "fantasy-town/pillar-stone", "ستون سنگی", "garden", "تزیین و حصار", 1, 1, 2.0, 50)
m("ft_pillar_wood", "fantasy-town/pillar-wood", "ستون چوبی", "garden", "تزیین و حصار", 1, 1, 2.0, 40)
m("ft_fence", "fantasy-town/fence", "حصار چوبی روستایی", "garden", "تزیین و حصار", 2, 1, 0.9, 30, "n")
m("ft_hedge_large", "fantasy-town/hedge-large", "پرچین بزرگ", "garden", "درخت و بوته", 3, 1, 1.4, 60, "n")
m("ft_wheel", "fantasy-town/wheel", "چرخ چوبی", "garden", "تزیین و حصار", 1, 1, 1.2, 35)
m("nat_fence_planks", "nature/fence_planks", "حصار تخته‌ای", "garden", "تزیین و حصار", 2, 1, 0.9, 35, "n")
m("nat_fence_gate", "nature/fence_gate", "در حصار", "garden", "تزیین و حصار", 2, 1, 1.0, 45, "n")
m("nat_sign", "nature/sign", "تابلوی راهنما", "garden", "تزیین و حصار", 1, 1, 1.2, 25)
m("sv_signpost", "survival/signpost", "علامت دوطرفه", "garden", "تزیین و حصار", 1, 1, 1.8, 30)
m("gy_lightpost2", "graveyard/lightpost-double", "تیر چراغ دوتایی", "garden", "تزیین و حصار", 1, 1, 2.6, 65)
m("gy_iron_fence", "graveyard/iron-fence", "حصار آهنی", "garden", "تزیین و حصار", 2, 1, 1.1, 45, "n")
m("sv_barrel", "survival/barrel", "بشکه‌ی چوبی", "garden", "تزیین و حصار", 1, 1, 0.9, 25)
m("sv_barrel_open", "survival/barrel-open", "بشکه‌ی باز", "garden", "تزیین و حصار", 1, 1, 0.9, 25)
m("sv_bucket", "survival/bucket", "سطل چوبی", "garden", "تزیین و حصار", 1, 1, 0.6, 15)
m("sv_chest", "survival/chest", "صندوقچه‌ی چوبی", "garden", "تزیین و حصار", 1, 1, 0.7, 55)
m("sv_workbench", "survival/workbench", "میز کار چوبی", "study", "میز", 2, 1, 1.0, 70)

# ---- nature: rocks, wood, camp, flowers, farm, statues
S = "سنگ و صخره"
for id_, mod, name, w, d, h, pr in [
    ("rock_large_a", "rock_largeA", "صخره‌ی بزرگ", 2, 2, 0.9, 45), ("rock_large_c", "rock_largeC", "صخره‌ی پهن", 2, 2, 0.8, 45), ("rock_small_a", "rock_smallA", "سنگ کوچیک", 1, 1, 0.5, 15),
    ("rock_small_c", "rock_smallC", "سنگ گرد", 1, 1, 0.5, 15), ("rock_tall_a", "rock_tallA", "سنگ بلند", 1, 1, 1.4, 35), ("rock_tall_e", "rock_tallE", "ستون سنگی طبیعی", 1, 1, 1.6, 40),
    ("stone_large_b", "stone_largeB", "تخته‌سنگ", 2, 2, 1.0, 50), ("stone_tall_d", "stone_tallD", "سنگ ایستاده", 1, 1, 1.5, 40), ("rock_flat_a", "rock_smallFlatA", "سنگ تخت", 1, 1, 0.3, 12)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, w, d, h, pr)
S = "چوب و تنه"
for id_, mod, name, w, d, h, pr in [
    ("log", "log", "کنده‌ی افتاده", 2, 1, 0.6, 20), ("log_large", "log_large", "کنده‌ی بزرگ", 2, 1, 0.9, 30), ("log_stack", "log_stack", "هیزم چیده‌شده", 2, 1, 0.8, 35),
    ("log_stack_large", "log_stackLarge", "پشته‌ی هیزم", 2, 2, 1.2, 55), ("stump_old", "stump_old", "کنده‌ی قدیمی", 1, 1, 0.6, 20), ("stump_round", "stump_round", "کنده‌ی گرد", 1, 1, 0.5, 20),
    ("stump_square", "stump_squareDetailed", "کنده‌ی مربعی", 1, 1, 0.6, 22)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, w, d, h, pr)
S = "کمپ و آتش"
for id_, mod, name, w, d, h, pr in [
    ("camp_logs", "campfire_logs", "آتش کمپ با هیزم", 1, 1, 0.5, 40), ("camp_stones", "campfire_stones", "آتش کمپ با سنگ", 1, 1, 0.5, 40), ("camp_planks", "campfire_planks", "آتش کمپ چوبی", 1, 1, 0.5, 40),
    ("camp_bricks", "campfire_bricks", "آتش کمپ آجری", 1, 1, 0.5, 45), ("tent_small", "tent_smallOpen", "چادر کوچیک", 2, 2, 1.1, 75), ("tent_detailed", "tent_detailedOpen", "چادر بزرگ", 2, 2, 1.5, 110),
    ("canoe", "canoe", "قایق کانو", 3, 1, 0.5, 90)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, w, d, h, pr)
m("sv_campfire_pit", "survival/campfire-pit", "گودال آتش", "nature", "کمپ و آتش", 1, 1, 0.5, 35)
m("sv_tent", "survival/tent-canvas", "چادر برزنتی", "nature", "کمپ و آتش", 2, 2, 1.2, 80)
m("sv_bedroll", "survival/bedroll", "کیسه‌خواب", "nature", "کمپ و آتش", 1, 2, 0.3, 30)
S = "گل و قارچ"
for id_, mod, name, h, pr in [
    ("flower_purple_a", "flower_purpleA", "گل بنفش", 0.6, 15), ("flower_purple_c", "flower_purpleC", "گل بنفش بزرگ", 0.7, 18), ("flower_red_a", "flower_redA", "گل قرمز", 0.6, 15),
    ("flower_red_c", "flower_redC", "گل قرمز بزرگ", 0.7, 18), ("flower_yellow_a", "flower_yellowA", "گل زرد", 0.6, 15), ("flower_yellow_b", "flower_yellowB", "گل زرد دسته‌ای", 0.7, 18),
    ("mushroom_red", "mushroom_red", "قارچ قرمز", 0.5, 18), ("mushroom_red_tall", "mushroom_redTall", "قارچ قرمز بلند", 0.8, 22), ("mushroom_red_group", "mushroom_redGroup", "قارچ‌های قرمز", 0.6, 28),
    ("mushroom_tan", "mushroom_tan", "قارچ کِرم", 0.5, 18), ("mushroom_tan_group", "mushroom_tanGroup", "قارچ‌های کِرم", 0.6, 28), ("grass_large", "grass_large", "علف انبوه", 0.6, 12),
    ("lily_large", "lily_large", "نیلوفر آبی", 0.3, 20)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, 1, 1, h, pr)
S = "مزرعه"
for id_, mod, name, h, pr in [
    ("crop_pumpkin", "crop_pumpkin", "کدو حلوایی مزرعه", 0.6, 20), ("crop_melon", "crop_melon", "خربزه", 0.5, 20), ("crop_carrot", "crop_carrot", "هویج", 0.5, 15),
    ("crop_turnip", "crop_turnip", "شلغم", 0.5, 15), ("corn", "crops_cornStageD", "بوته‌ی ذرت", 1.5, 25), ("wheat", "crops_wheatStageB", "گندم", 0.9, 20), ("bamboo", "crops_bambooStageB", "بامبوی مزرعه", 1.6, 25)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, 1, 1, h, pr)
S = "مجسمه و ستون"
for id_, mod, name, h, pr in [
    ("statue_column", "statue_column", "ستون مرمری", 1.8, 60), ("statue_column_damaged", "statue_columnDamaged", "ستون شکسته", 1.2, 45), ("statue_head", "statue_head", "سر مجسمه", 1.1, 70),
    ("statue_obelisk", "statue_obelisk", "ستون مخروطی", 2.0, 80), ("statue_block", "statue_block", "پایه‌ی مجسمه", 0.8, 40), ("statue_ring", "statue_ring", "حلقه‌ی سنگی", 1.4, 65)]:
    m(f"nat_{id_}", f"nature/{mod}", name, "nature", S, 1, 1, h, pr)

# ---- plants (indoor and pots)
S = "گلدان آپارتمانی"
m("nat_cactus_short", "nature/cactus_short", "کاکتوس کوتاه", "plants", "کاکتوس و ساکولنت", 1, 1, 0.6, 20)
m("nat_pot_large", "nature/pot_large", "گلدون سفالی بزرگ", "plants", S, 1, 1, 0.9, 30)
m("nat_pot_small", "nature/pot_small", "گلدون سفالی کوچیک", "plants", S, 1, 1, 0.5, 18)
m("nat_plant_flat_tall", "nature/plant_flatTall", "گیاه برگ‌بلند", "plants", S, 1, 1, 1.0, 30)

# ---- Halloween (season)
S = "هالووین"
for id_, mod, name, w, h, pr in [
    ("pumpkin_carved", "pumpkin-carved", "کدوی هالووین", 1, 0.7, 35), ("pumpkin_tall_carved", "pumpkin-tall-carved", "کدوی بلند هالووین", 1, 0.9, 40), ("pumpkin_tall", "pumpkin-tall", "کدوی بلند", 1, 0.9, 30),
    ("gravestone_round", "gravestone-round", "سنگ قبر گرد", 1, 0.9, 30), ("gravestone_cross", "gravestone-cross", "سنگ قبر صلیبی", 1, 1.0, 30), ("gravestone_bevel", "gravestone-bevel", "سنگ قبر کنج‌دار", 1, 0.9, 30),
    ("coffin", "coffin", "تابوت", 2, 0.8, 80), ("candle", "candle", "شمع", 1, 0.4, 12), ("candle_multi", "candle-multiple", "شمع‌های چندتایی", 1, 0.5, 20),
    ("lantern_candle", "lantern-candle", "فانوس شمعی", 1, 0.7, 28), ("ghost", "character-ghost", "روح", 1, 1.4, 60), ("skeleton", "character-skeleton", "اسکلت", 1, 1.6, 65),
    ("zombie", "character-zombie", "زامبی", 1, 1.6, 65), ("vampire", "character-vampire", "خون‌آشام", 1, 1.6, 70), ("hay_bale", "hay-bale", "عدل کاه", 1, 0.7, 25),
    ("fire_basket", "fire-basket", "سبد آتش", 1, 1.0, 45), ("urn_round", "urn-round", "کوزه‌ی گرد", 1, 0.7, 25), ("altar_stone", "altar-stone", "محراب سنگی", 2, 1.0, 70)]:
    m(f"gy_{id_}", f"graveyard/{mod}", name, "season", S, w, 1 if w == 1 else 1, h, pr)

# ---- Christmas and winter (season)
S = "کریسمس و زمستان"
for id_, mod, name, w, d, h, pr in [
    ("tree_decorated_snow", "tree-decorated-snow", "کاج کریسمس برفی", 2, 2, 2.6, 110), ("tree_snow_a", "tree-snow-a", "کاج برفی", 2, 2, 2.2, 70), ("tree_snow_b", "tree-snow-b", "کاج برفی ب", 2, 2, 2.4, 75),
    ("tree_snow_c", "tree-snow-c", "کاج برفی ج", 2, 2, 2.6, 80), ("snowman", "snowman", "آدم‌برفی ساده", 1, 1, 1.2, 40), ("gingerbread_man", "gingerbread-man", "آدم‌زنجبیلی", 1, 1, 0.8, 30),
    ("gingerbread_woman", "gingerbread-woman", "دختر زنجبیلی", 1, 1, 0.8, 30), ("candy_cane_red", "candy-cane-red", "عصای شکلاتی قرمز", 1, 1, 1.0, 20), ("candy_cane_green", "candy-cane-green", "عصای شکلاتی سبز", 1, 1, 1.0, 20),
    ("reindeer", "reindeer", "گوزن شمالی", 1, 1, 1.5, 90), ("nutcracker", "nutcracker", "فندق‌شکن", 1, 1, 1.5, 55), ("sled", "sled", "سورتمه", 2, 1, 0.6, 50),
    ("sled_long", "sled-long", "سورتمه‌ی بلند", 3, 1, 0.6, 70), ("wreath", "wreath", "حلقه‌ی کریسمس", 1, 1, 1.0, 25), ("wreath_decorated", "wreath-decorated", "حلقه‌ی تزیینی", 1, 1, 1.0, 35),
    ("lights_colored", "lights-colored", "ریسه‌ی رنگی", 1, 1, 0.5, 30), ("snowflake_a", "snowflake-a", "دانه‌ی برف", 1, 1, 1.0, 20), ("sock_red", "sock-red", "جوراب قرمز کریسمس", 1, 1, 0.9, 20),
    ("sock_green", "sock-green", "جوراب سبز کریسمس", 1, 1, 0.9, 20), ("snow_pile", "snow-pile", "تپه‌ی برف", 1, 1, 0.6, 20), ("present_a_rect", "present-a-rectangle", "کادوی مستطیلی", 1, 1, 0.5, 25),
    ("present_b_cube", "present-b-cube", "کادوی مکعبی", 1, 1, 0.55, 25)]:
    m(f"hd_{id_}", f"holiday/{mod}", name, "season", S, w, d, h, pr)
S = "جشن‌های دیگه"
m("hd_menorah", "holiday/hanukkah-menorah-candles", "شمعدان هانوکا", "season", S, 1, 1, 0.8, 40)
m("hd_kinara", "holiday/kwanzaa-kinara", "شمعدان کوانزا", "season", S, 1, 1, 0.8, 40)
m("hd_festivus", "holiday/festivus-pole", "میله‌ی فستیووس", "season", S, 1, 1, 1.8, 30)
m("hd_dreidel", "holiday/hanukkah-dreidel", "فرفره‌ی هانوکا", "season", S, 1, 1, 0.5, 20)

# ---- trains (kids)
S = "قطار اسباب‌بازی"
for id_, mod, name, w, d, h, pr in [("loco", "train-locomotive", "لوکوموتیو", 2, 1, 1.0, 80), ("tender", "train-tender", "واگن زغال", 2, 1, 0.9, 50), ("wagon", "train-wagon", "واگن مسافری", 2, 1, 1.0, 55),
                                    ("wagon_logs", "train-wagon-logs", "واگن چوب", 2, 1, 0.9, 55), ("wagon_flat", "train-wagon-flat", "واگن باری", 2, 1, 0.7, 45)]:
    m(f"hd_train_{id_}", f"holiday/{mod}", name, "kids", S, w, d, h, pr)

# ---- arcade and market ("fun")
S = "ماشین‌های بازی"
for id_, mod, name, w, d, h, pr in [
    ("arcade", "arcade-machine", "دستگاه آرکید", 1, 1, 1.9, 150), ("claw", "claw-machine", "دستگاه عروسک‌گیر", 1, 1, 2.0, 160), ("pinball", "pinball", "پینبال", 1, 2, 1.5, 140),
    ("dance", "dance-machine", "دستگاه رقص", 2, 2, 1.9, 170), ("prize_wheel", "prize-wheel", "چرخ شانس", 1, 1, 1.9, 120), ("air_hockey", "air-hockey", "هاکی هوایی", 2, 1, 0.9, 130),
    ("basketball", "basketball-game", "بسکتبال بازی", 2, 1, 2.0, 140), ("ticket", "ticket-machine", "دستگاه بلیط", 1, 1, 1.6, 90), ("vending", "vending-machine", "دستگاه فروش خودکار", 1, 1, 2.0, 120),
    ("prizes", "prizes", "ویترین جایزه‌ها", 2, 1, 1.0, 90)]:
    m(f"fun_{id_}", f"mini-arcade/{mod}", name, "fun", S, w, d, h, pr)
S = "فروشگاه و ویترین"
for id_, mod, name, w, d, h, pr in [
    ("shelf_bags", "shelf-bags", "قفسه‌ی کیسه‌ها", 2, 1, 1.8, 80), ("shelf_boxes", "shelf-boxes", "قفسه‌ی جعبه‌ها", 2, 1, 1.8, 80), ("freezer", "freezer", "فریزر خوابیده", 2, 1, 0.9, 100),
    ("freezers", "freezers-standing", "یخچال‌های ایستاده", 2, 1, 2.0, 130), ("cart", "shopping-cart", "سبد چرخ‌دار خرید", 1, 1, 1.0, 35), ("basket", "shopping-basket", "سبد خرید", 1, 1, 0.5, 15),
    ("register", "cash-register", "صندوق فروشگاه", 1, 1, 1.0, 70), ("display_bread", "display-bread", "ویترین نون", 2, 1, 1.2, 80), ("display_fruit", "display-fruit", "ویترین میوه", 2, 1, 1.2, 80),
    ("bottle_return", "bottle-return", "دستگاه بازیافت بطری", 1, 1, 1.6, 80)]:
    m(f"fun_{id_}", f"mini-market/{mod}", name, "fun", S, w, d, h, pr)

# ---- extra furniture (the furniture kit: fitted exactly to the footprint, like the first batch)
m("fx_sofa_corner", "furniture/loungeSofaCorner", "کاناپه‌ی گوشه", "living", "کاناپه و مبل", 3, 3, 0.95, 150, "n")
m("fx_sofa_long", "furniture/loungeSofaLong", "کاناپه‌ی بلند", "living", "کاناپه و مبل", 4, 1, 0.95, 150, "n")
m("fx_design_sofa", "furniture/loungeDesignSofa", "کاناپه‌ی دیزاین", "living", "کاناپه و مبل", 3, 1, 0.9, 170, "n")
m("fx_design_sofa_corner", "furniture/loungeDesignSofaCorner", "کاناپه‌ی گوشه‌ی دیزاین", "living", "کاناپه و مبل", 3, 3, 0.9, 200, "n")
m("fx_design_chair", "furniture/loungeDesignChair", "مبل دیزاین", "living", "کاناپه و مبل", 1, 1, 0.9, 80, "n")
m("fx_chair_relax", "furniture/loungeChairRelax", "مبل راحتی", "living", "کاناپه و مبل", 1, 1, 0.95, 90, "n")
m("fx_bench_cushion", "furniture/benchCushion", "نیمکت کوسن‌دار", "living", "کاناپه و مبل", 2, 1, 0.7, 60, "n")
m("fx_bench_cushion_low", "furniture/benchCushionLow", "نیمکت کوتاه کوسن‌دار", "living", "کاناپه و مبل", 2, 1, 0.5, 55, "n")
m("fx_table_glass", "furniture/tableGlass", "میز شیشه‌ای", "living", "میز و کنسول", 2, 2, 0.8, 90, "n")
m("fx_coffee_square", "furniture/tableCoffeeSquare", "میز عسلی مربعی", "living", "میز و کنسول", 1, 1, 0.5, 40, "n")
m("fx_coffee_glass_sq", "furniture/tableCoffeeGlassSquare", "میز عسلی شیشه‌ای", "living", "میز و کنسول", 1, 1, 0.5, 50, "n")
m("fx_tv_doors", "furniture/cabinetTelevisionDoors", "میز تلویزیون دردار", "living", "تلویزیون و قفسه", 2, 1, 0.8, 90, "n")
m("fx_tv_vintage", "furniture/televisionVintage", "تلویزیون قدیمی", "tech", "صوتی و تصویری", 1, 1, 0.9, 70, "n")
m("fx_tv_antenna", "furniture/televisionAntenna", "تلویزیون آنتن‌دار", "tech", "صوتی و تصویری", 1, 1, 1.1, 75, "n")
m("fx_radio", "furniture/radio", "رادیوی قدیمی", "tech", "صوتی و تصویری", 1, 1, 0.5, 45, "n")
m("fx_speaker_small", "furniture/speakerSmall", "بلندگوی کوچیک", "tech", "صوتی و تصویری", 1, 1, 0.5, 40, "n")
m("fx_laptop", "furniture/laptop", "لپ‌تاپ", "study", "وسایل مطالعه", 1, 1, 0.4, 120, "n")
m("fx_screen", "furniture/computerScreen", "مانیتور", "study", "وسایل مطالعه", 1, 1, 0.7, 90, "n")
m("fx_keyboard", "furniture/computerKeyboard", "کیبورد", "study", "وسایل مطالعه", 1, 1, 0.15, 25, "n")
m("fx_books", "furniture/books", "کتاب‌های کنار هم", "study", "وسایل مطالعه", 1, 1, 0.4, 20, "n")
m("fx_bed_single", "furniture/bedSingle", "تخت یک‌نفره", "bed", "تخت", 2, 3, 0.8, 110, "n")
m("fx_bed_bunk", "furniture/bedBunk", "تخت دوطبقه", "kids", "خواب و بازی", 2, 3, 1.9, 190, "n")
m("fx_cabinet_bed", "furniture/cabinetBed", "کمد کنار تخت", "bed", "کمد و کشو", 1, 1, 0.7, 50, "n")
m("fx_cabinet_bed_table", "furniture/cabinetBedDrawerTable", "پاتختی کشودار", "bed", "کمد و کشو", 1, 1, 0.7, 60, "n")
m("fx_chair_modern", "furniture/chairModernCushion", "صندلی مدرن", "dining", "صندلی و چهارپایه", 1, 1, 1.0, 55, "n")
m("fx_chair_modern_frame", "furniture/chairModernFrameCushion", "صندلی مدرن فلزی", "dining", "صندلی و چهارپایه", 1, 1, 1.0, 60, "n")
m("fx_chair_rounded", "furniture/chairRounded", "صندلی گرد", "dining", "صندلی و چهارپایه", 1, 1, 1.0, 55, "n")
m("fx_stool_bar_square", "furniture/stoolBarSquare", "چهارپایه‌ی مربعی", "dining", "صندلی و چهارپایه", 1, 1, 1.0, 40, "n")
m("fx_table_cross_cloth", "furniture/tableCrossCloth", "میز سفره‌دار", "dining", "میز", 2, 2, 0.9, 85, "n")
m("fx_fridge_small", "furniture/kitchenFridgeSmall", "یخچال کوچیک", "kitchen", "یخچال", 1, 1, 1.2, 90, "n")
m("fx_fridge_builtin", "furniture/kitchenFridgeBuiltIn", "یخچال توکار", "kitchen", "یخچال", 1, 1, 2.0, 160, "n")
m("fx_stove_electric", "furniture/kitchenStoveElectric", "اجاق برقی", "kitchen", "اجاق و سینک", 1, 1, 1.0, 100, "n")
m("fx_microwave", "furniture/kitchenMicrowave", "مایکروفر", "kitchen", "وسایل برقی آشپزخونه", 1, 1, 0.5, 70, "n")
m("fx_coffee_machine", "furniture/kitchenCoffeeMachine", "قهوه‌ساز", "kitchen", "وسایل برقی آشپزخونه", 1, 1, 0.6, 80, "n")
m("fx_blender", "furniture/kitchenBlender", "مخلوط‌کن", "kitchen", "وسایل برقی آشپزخونه", 1, 1, 0.6, 50, "n")
m("fx_toaster", "furniture/toaster", "توستر", "kitchen", "وسایل برقی آشپزخونه", 1, 1, 0.4, 35, "n")
m("fx_trash", "furniture/trashcan", "سطل زباله", "kitchen", "کابینت و میز کار", 1, 1, 0.7, 20, "n")
m("fx_dryer", "furniture/dryer", "خشک‌کن لباس", "bath", "رختشویی", 1, 1, 1.0, 110, "n")
m("fx_washer_dryer", "furniture/washerDryerStacked", "لباسشویی و خشک‌کن دوطبقه", "bath", "رختشویی", 1, 1, 2.0, 200, "n")
m("fx_shower_round", "furniture/showerRound", "کابین دوش گرد", "bath", "حمام و دوش", 1, 1, 2.1, 150, "n")
m("fx_toilet_square", "furniture/toiletSquare", "توالت مربعی", "bath", "دستشویی و روشویی", 1, 1, 0.85, 80, "n")
m("fx_sink_square", "furniture/bathroomSinkSquare", "روشویی مربعی", "bath", "دستشویی و روشویی", 1, 1, 1.0, 80, "n")
m("fx_lamp_square_floor", "furniture/lampSquareFloor", "آباژور مربعی", "light", "آباژور و چراغ ایستاده", 1, 1, 1.8, 70, "n")
m("fx_lamp_square_table", "furniture/lampSquareTable", "چراغ رومیزی مربعی", "light", "چراغ رومیزی", 1, 1, 0.8, 40, "n")
m("fx_lamp_round_floor", "furniture/lampRoundFloor", "آباژور گرد", "light", "آباژور و چراغ ایستاده", 1, 1, 1.8, 60, "n")

# ---- food (food kit): small decoration for tables and counters
S = "کیک و شیرینی"
for id_, mod, name, pr in [("cake_birthday", "cake-birthday", "کیک تولد", 60), ("cake", "cake", "کیک خامه‌ای", 45), ("cupcake", "cupcake", "کاپ‌کیک", 20), ("muffin", "muffin", "مافین", 18),
                           ("donut", "donut", "دونات", 15), ("donut_sprinkles", "donut-sprinkles", "دونات ترنجی", 18), ("cookie", "cookie", "شیرینی کوکی", 12), ("pie", "pie", "پای", 35),
                           ("pudding", "pudding", "پودینگ", 20), ("croissant", "croissant", "کروسان", 15), ("waffle", "waffle", "وافل", 18), ("pancakes", "pancakes", "پنکیک", 25),
                           ("ice_cream", "ice-cream-cne", "بستنی قیفی", 18), ("sundae", "sundae", "بستنی میوه‌ای", 25), ("popsicle", "popsicle", "بستنی چوبی", 15), ("lollypop", "lollypop", "آبنبات چوبی", 12),
                           ("chocolate", "chocolate", "شکلات", 12), ("gingerbread", "ginger-bread", "نون زنجبیلی", 15)]:
    m(f"food_{id_}", f"food/{mod}", name, "food", S, 1, 1, 0.5, pr)
S = "فست‌فود و غذا"
for id_, mod, name, pr in [("pizza", "pizza", "پیتزا", 30), ("burger", "burger-cheese-double", "همبرگر", 25), ("hotdog", "hot-dog", "هات‌داگ", 20), ("fries", "fries", "سیب‌زمینی سرخ‌کرده", 18),
                           ("taco", "taco", "تاکو", 18), ("sushi", "sushi-salmon", "سوشی", 25), ("maki", "maki-salmon", "ماکی", 22), ("sandwich", "sandwich", "ساندویچ", 18),
                           ("salad", "salad", "سالاد", 20), ("soup", "bowl-soup", "کاسه‌ی سوپ", 15), ("dimsum", "dim-sum", "دیم‌سام", 22), ("turkey", "turkey", "بوقلمون", 55),
                           ("ham", "whole-ham", "ژامبون کامل", 45), ("fish_plate", "fish", "ماهی", 25), ("bread", "bread", "نون", 12), ("baguette", "loaf-baguette", "باگت", 12),
                           ("egg", "egg-cooked", "تخم‌مرغ", 10), ("pizza_box", "pizza-box", "جعبه‌ی پیتزا", 15)]:
    m(f"food_{id_}", f"food/{mod}", name, "food", S, 1, 1, 0.5, pr)
S = "میوه و سبزی"
for id_, mod, name, pr in [("apple", "apple", "سیب", 8), ("banana", "banana", "موز", 8), ("pear", "pear", "گلابی", 8), ("orange", "orange", "پرتقال", 8),
                           ("lemon", "lemon", "لیمو", 8), ("strawberry", "strawberry", "توت‌فرنگی", 10), ("cherries", "cherries", "گیلاس", 10), ("grapes", "grapes", "انگور", 12),
                           ("pineapple", "pineapple", "آناناس", 15), ("watermelon", "watermelon", "هندوانه", 18), ("coconut", "coconut", "نارگیل", 12), ("tomato", "tomato", "گوجه", 8),
                           ("carrot", "carrot", "هویج", 8), ("broccoli", "broccoli", "کلم بروکلی", 10), ("corn", "corn", "ذرت", 10), ("eggplant", "eggplant", "بادمجون", 10),
                           ("mushroom", "mushroom", "قارچ خوراکی", 10), ("pumpkin_food", "pumpkin", "کدو", 12), ("avocado", "avocado", "آووکادو", 10), ("onion", "onion", "پیاز", 8)]:
    m(f"food_{id_}", f"food/{mod}", name, "food", S, 1, 1, 0.5, pr)
S = "نوشیدنی"
for id_, mod, name, pr in [("cup_coffee", "cup-coffee", "فنجون قهوه", 12), ("cup_tea", "cup-tea", "فنجون چای", 12), ("mug", "mug", "لیوان دسته‌دار", 10), ("soda", "soda", "نوشابه", 12),
                           ("soda_can", "soda-can", "قوطی نوشابه", 8), ("cocktail", "cocktail", "کوکتل", 20), ("frappe", "frappe", "فراپه", 18), ("wine_red", "wine-red", "شراب‌ریز (بطری)", 25),
                           ("glass_wine", "glass-wine", "لیوان پایه‌دار", 12), ("honey", "honey", "شیشه‌ی عسل", 15), ("milk", "carton", "پاکت شیر", 10)]:
    m(f"food_{id_}", f"food/{mod}", name, "food", S, 1, 1, 0.5, pr)
S = "ظرف و آشپزی"
for id_, mod, name, pr in [("pan", "pan", "ماهی‌تابه", 20), ("pot", "pot", "قابلمه", 20), ("pot_stew", "pot-stew", "دیگ خورشت", 30), ("tajine", "tajine", "تاژین", 35),
                           ("cutting_board", "cutting-board", "تخته‌ی برش", 15), ("knife_block", "knife-block", "جا چاقویی", 25), ("rolling_pin", "rollingPin", "وردنه", 10),
                           ("mortar", "mortar-pestle", "هاون", 20), ("plate", "plate-dinner", "بشقاب", 10), ("bowl", "bowl", "کاسه", 10), ("steamer", "steamer", "بخارپز", 25),
                           ("pepper_mill", "pepper-mill", "آسیاب فلفل", 12)]:
    m(f"food_{id_}", f"food/{mod}", name, "food", S, 1, 1, 0.5, pr)
