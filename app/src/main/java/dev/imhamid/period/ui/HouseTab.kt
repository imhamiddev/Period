package dev.imhamid.period.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.imhamid.period.data.HouseItem
import dev.imhamid.period.data.HouseWorld
import dev.imhamid.period.data.MergeOption
import dev.imhamid.period.data.RoomType
import dev.imhamid.period.data.WallSpot
import dev.imhamid.period.data.HouseState
import dev.imhamid.period.data.daily
import dev.imhamid.period.data.missions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CoinGold = Color(0xFFFFB300)

private enum class HousePanel { None, Shop, Bag, Build, Missions, Settings }

/** Buttons talk to the native scene. */
private class HouseController(vm: AppVM) {
    val scene = HouseSceneState(vm)
    fun place(id: String) = scene.place(id)
    fun rotate() = scene.rotate()
    fun store() = scene.store()
    fun deselect() = scene.select(null)
}

@Composable
fun HouseTab(vm: AppVM) {
    val st = vm.house
    val ctx = LocalContext.current
    val ctl = remember { HouseLooks.load(ctx); HouseSprites.load(ctx); HouseController(vm).also { it.scene.lowWalls = HousePrefs.lowWalls(ctx) } }
    var panel by remember { mutableStateOf(HousePanel.None) }

    LaunchedEffect(Unit) {
        while (true) {
            vm.houseRefresh()
            delay(6000) // both of you see each other's changes within a few seconds
        }
    }
    LaunchedEffect(vm.house, vm.houseEpoch) { vm.house?.let { ctl.scene.push(it) } }
    LaunchedEffect(vm.houseBurst) { if (vm.houseBurst > 0) ctl.scene.burst++ }
    // tapping a plot you can buy opens the build panel; while it is open the plot stays outlined
    LaunchedEffect(ctl.scene.landSel) { if (ctl.scene.landSel != null) panel = HousePanel.Build }
    LaunchedEffect(panel) {
        ctl.scene.keepSel = panel == HousePanel.Build
        if (panel != HousePanel.Build) ctl.scene.landSel = null
    }
    // opening any panel ends the manual merge pick
    LaunchedEffect(panel) { if (panel != HousePanel.None) ctl.scene.mergeMode = false }
    DisposableEffect(Unit) { onDispose { vm.houseSel = null; ctl.scene.mergeMode = false; ctl.scene.mergePick = emptySet() } }

    val shownCoins by animateIntAsState(st?.coins ?: 0, tween(700), label = "coins")
    val bg = if (C.dark) listOf(Color(0xFF2A1D26), Color(0xFF1B1B22)) else listOf(Color(0xFFFFEAF2), Color(0xFFFFF4E8))

    Page {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("خونه‌مون", 22.sp, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (st != null) {
                if (st.streak > 0) {
                    Chip { Icon(Icons.Rounded.LocalFireDepartment, null, tint = C.Orange, modifier = Modifier.size(18.dp)); Txt(Fa.n(st.streak), 14.sp, FontWeight.Bold, modifier = Modifier.padding(start = 4.dp)) }
                    Spacer(Modifier.width(8.dp))
                }
                Chip { Icon(Icons.Rounded.MonetizationOn, null, tint = CoinGold, modifier = Modifier.size(20.dp)); Txt(Fa.n(shownCoins), 15.sp, FontWeight.Bold, modifier = Modifier.padding(start = 4.dp)) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Brush.verticalGradient(bg))) {
            if (st == null && vm.houseProblem != null) {
                Problem(vm.houseProblem ?: "", Modifier.align(Alignment.Center))
            } else {
                HouseSceneView(ctl.scene, Modifier.fillMaxSize())
                if (st == null) Txt("در حال ساختن خونه…", 14.sp, color = C.Muted, modifier = Modifier.align(Alignment.Center))
                if (st != null) {
                    val sc = ctl.scene
                    val roomLabel = vm.houseCatalog.room(sc.rooms[sc.selRoom ?: ""]?.t ?: "")?.let { it.icon + " " + it.name }
                        ?: if (sc.rooms[sc.selRoom ?: ""]?.t == HouseWorld.YARD) "🌿 حیاط" else ""
                    Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
                        AnimatedVisibility(roomLabel.isNotEmpty(), enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { -it }, exit = fadeOut(tween(150))) {
                            Row(
                                Modifier.clip(RoundedCornerShape(20.dp)).background(C.Surface).pressable { panel = HousePanel.Build }.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) { Txt(roomLabel, 13.sp, FontWeight.Medium) }
                        }
                    }
                    Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MapButton(Icons.Rounded.CenterFocusStrong, "همه‌ی خونه") { sc.fitAll() }
                        MapButton(Icons.Rounded.Settings, "تنظیمات خونه") { panel = HousePanel.Settings }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    if (st != null) {
                        AnimatedVisibility(
                            panel != HousePanel.None,
                            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)),
                            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(150)),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().height(if (panel == HousePanel.Shop || panel == HousePanel.Bag) 440.dp else 330.dp).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.Surface).padding(top = 14.dp),
                            ) {
                                when (panel) {
                                    HousePanel.Shop -> ShopPanel(vm, st, ctl) { panel = HousePanel.None }
                                    HousePanel.Bag -> BagPanel(vm, st, ctl) { panel = HousePanel.None }
                                    HousePanel.Build -> BuildPanel(vm, st, ctl) { panel = HousePanel.None }
                                    HousePanel.Missions -> MissionsPanel(st, vm.snap?.me?.role == "her") { panel = HousePanel.None }
                                    HousePanel.Settings -> SettingsPanel(ctl) { panel = HousePanel.None }
                                    HousePanel.None -> {}
                                }
                            }
                        }
                    }
                    if (panel == HousePanel.None && st != null) {
                        val sel = vm.houseSel
                        if (ctl.scene.mergeMode) MergeBar(vm, st, ctl)
                        else if (sel != null) SelectionBar(vm, ctl, vm.houseCatalog.item(sel.second)?.name ?: "")
                        else ActionBar(onShop = { panel = HousePanel.Shop }, onBag = { panel = HousePanel.Bag }, onBuild = { panel = HousePanel.Build }, onMissions = { panel = HousePanel.Missions })
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun Chip(content: @Composable () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(C.Surface).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
private fun Problem(msg: String, modifier: Modifier) {
    Panel(modifier.padding(24.dp)) {
        Txt("خونه‌مون هنوز آماده نیست", 17.sp, FontWeight.Bold, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Txt(msg, 14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------- bottom bars
@Composable
private fun ActionBar(onShop: () -> Unit, onBag: () -> Unit, onBuild: () -> Unit, onMissions: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BarButton(Icons.Rounded.Storefront, "فروشگاه", Modifier.weight(1f), C.Pink, Color.White, onShop)
        BarButton(Icons.Rounded.Inventory2, "وسایل", Modifier.weight(1f), C.Surface, C.Text, onBag)
        BarButton(Icons.Rounded.Construction, "ساخت", Modifier.weight(1f), C.Surface, C.Text, onBuild)
        BarButton(Icons.Rounded.EmojiEvents, "سکه", Modifier.weight(1f), C.Surface, C.Text, onMissions)
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg).pressable { onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Txt(text, 13.sp, FontWeight.Bold, fg, Modifier.padding(start = 4.dp), maxLines = 1)
    }
}

@Composable
private fun SelectionBar(vm: AppVM, ctl: HouseController, name: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(C.Surface).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(name, 14.sp, FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1)
        RoundAction(Icons.Rounded.RotateRight, "بچرخون", C.SurfaceAlt, C.Text) { ctl.rotate() }
        Spacer(Modifier.width(8.dp))
        RoundAction(Icons.Rounded.Inventory2, "جمع کن", C.SurfaceAlt, C.Text) { ctl.store() }
        Spacer(Modifier.width(8.dp))
        RoundAction(Icons.Rounded.Check, "تموم", C.Pink, Color.White) { ctl.deselect(); vm.houseSel = null }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(bg).pressable { onClick() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(20.dp))
        Txt(label, 13.sp, FontWeight.Medium, fg, Modifier.padding(start = 4.dp))
    }
}

// ---------------------------------------------------------------------- panels
@Composable
private fun PanelHeader(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 18.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(CircleShape).background(C.SurfaceAlt).pressable(role = null) { onClose() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "بستن", tint = C.Text, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Thumb(id: String, size: Int = 72) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(16.dp)).background(C.SurfaceAlt), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(6.dp)) { drawThumb(id) }
    }
}

@Composable
private fun Price(price: Int, dim: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.MonetizationOn, null, tint = if (dim) C.Muted else CoinGold, modifier = Modifier.size(15.dp))
        Txt(if (price == 0) "رایگان" else Fa.n(price), 12.sp, FontWeight.Bold, if (dim) C.Muted else C.Text, Modifier.padding(start = 3.dp))
    }
}

private sealed class ShopRow {
    class Head(val title: String, val count: Int) : ShopRow()
    class Entry(val item: HouseItem) : ShopRow()
}

/** Persian text for matching: one kind of ye / kaf, no half-spaces, no spaces. */
private fun norm(s: String): String = s.lowercase().replace('ي', 'ی').replace('ك', 'ک').replace("\u200c", "").replace(" ", "")

private fun searchTokens(q: String): List<String> = q.trim().split(' ', '\u200c').map { norm(it) }.filter { it.isNotEmpty() }

private fun HouseItem.found(toks: List<String>, catName: String): Boolean {
    val hay = norm(name + s + catName)
    return toks.all { it in hay }
}

/** What the shop grid shows: a search across the whole shop (grouped by category), or one category cut into its sections, cheapest first. */
private fun buildShopRows(items: List<HouseItem>, current: String, query: String, catNames: Map<String, String>): List<ShopRow> {
    val out = ArrayList<ShopRow>()
    val toks = searchTokens(query)
    if (toks.isNotEmpty()) {
        val hit = items.filter { it.found(toks, catNames[it.cat] ?: "") }
        for ((cid, list) in hit.groupBy { it.cat }) {
            out.add(ShopRow.Head(catNames[cid] ?: "", list.size))
            list.sortedBy { it.price }.forEach { out.add(ShopRow.Entry(it)) }
        }
        return out
    }
    for ((sec, group) in items.filter { it.cat == current }.groupBy { it.s.ifBlank { "سایر" } }) {
        out.add(ShopRow.Head(sec, group.size))
        group.sortedBy { it.price }.forEach { out.add(ShopRow.Entry(it)) }
    }
    return out
}

@Composable
private fun SearchBar(value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(C.SurfaceAlt).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = C.Muted, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Txt(hint, 14.sp, color = C.Muted, maxLines = 1)
            BasicTextField(
                value = value, onValueChange = onValue, singleLine = true,
                textStyle = TextStyle(fontFamily = Vazir, fontSize = 14.sp, color = C.Text, textDirection = TextDirection.Content),
                cursorBrush = SolidColor(C.Pink), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(28.dp).clip(CircleShape).pressable(role = null) { onValue("") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, "پاک کردن", tint = C.Muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SectionChip(text: String, onClick: () -> Unit) {
    Txt(
        text, 12.sp, FontWeight.Medium, C.Muted,
        Modifier.clip(RoundedCornerShape(14.dp)).background(C.SurfaceAlt).pressable(role = null) { onClick() }.padding(horizontal = 10.dp, vertical = 5.dp),
        maxLines = 1,
    )
}

@Composable
private fun SectionHead(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 14.sp, FontWeight.Bold, modifier = Modifier.weight(1f, fill = false), maxLines = 1)
        Txt(Fa.n(count), 12.sp, color = C.Muted, modifier = Modifier.padding(start = 6.dp))
        Box(Modifier.weight(1f).padding(start = 8.dp).height(1.dp).background(C.Line))
    }
}

@Composable
private fun ColumnScope.ShopPanel(vm: AppVM, st: HouseState, ctl: HouseController, onClose: () -> Unit) {
    val cat = vm.houseCatalog
    var current by remember { mutableStateOf(cat.cats.firstOrNull()?.id ?: "") }
    var query by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val catNames = remember(cat) { cat.cats.associate { it.id to it.name } }
    val rows = remember(cat, current, query) { buildShopRows(cat.items, current, query, catNames) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(current, query) { gridState.scrollToItem(0) }
    PanelHeader("فروشگاه", onClose)
    Spacer(Modifier.height(8.dp))
    SearchBar(query, { query = it }, "جستجو در همه‌ی فروشگاه…", Modifier.padding(horizontal = 16.dp))
    Spacer(Modifier.height(8.dp))
    if (!searching) {
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cat.cats) { c -> FilterChip(c.name, current == c.id) { current = c.id } }
        }
        val heads = rows.withIndex().filter { it.value is ShopRow.Head }
        if (heads.size > 1) {
            Spacer(Modifier.height(6.dp))
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(heads, key = { it.index }) { h -> SectionChip((h.value as ShopRow.Head).title) { scope.launch { gridState.animateScrollToItem(h.index) } } }
            }
        }
    }
    val styleCat = !searching && cat.items.firstOrNull { it.cat == current }?.isTheme == true
    if (styleCat) {
        val rn = cat.room(ctl.scene.rooms[ctl.scene.selRoom ?: ""]?.t ?: "")?.name ?: "حیاط"
        Txt("روی «$rn» اعمال می‌شه؛ اتاق دیگه‌ای می‌خوای، تو نقشه بهش بزن", 12.sp, color = C.Muted, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
    }
    Spacer(Modifier.height(4.dp))
    LazyVerticalGrid(
        GridCells.Fixed(3), state = gridState, modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rows.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Txt("چیزی پیدا نشد؛ یه اسم دیگه امتحان کن", 14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
            }
        }
        items(
            rows,
            key = { if (it is ShopRow.Head) "h" + it.title else "i" + (it as ShopRow.Entry).item.id },
            span = { if (it is ShopRow.Head) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
        ) { row ->
            when (row) {
                is ShopRow.Head -> SectionHead(row.title, row.count)
                is ShopRow.Entry -> ShopCard(vm, st, ctl, row.item)
            }
        }
    }
}

@Composable
private fun ShopCard(vm: AppVM, st: HouseState, ctl: HouseController, item: HouseItem) {
    val owned = st.inventory[item.id] ?: 0
    val themeActive = ctl.scene.rooms[ctl.scene.selRoom ?: ""]?.let { it.wall == item.id || it.floor == item.id } ?: false
    val usable = item.isTheme && (owned > 0 || item.price == 0)
    val canBuy = st.coins >= item.price && !(item.isTheme && owned > 0)
    val dim = !usable && !canBuy
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(C.Paper).pressable {
            when {
                usable -> if (!themeActive) ctl.scene.applyTheme(item.id)
                canBuy -> vm.houseBuy(item.id) { id -> ctl.place(id) }
                else -> vm.toast("سکه‌ات کافی نیست؛ از «سکه بگیر» کمک بگیر")
            }
        }.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Thumb(item.id, 72)
        Txt(item.name, 12.sp, FontWeight.Medium, if (dim) C.Muted else C.Text, Modifier.padding(top = 4.dp), TextAlign.Center, lineHeight = 16.sp, maxLines = 2)
        Spacer(Modifier.height(2.dp))
        when {
            themeActive -> Txt("فعاله", 12.sp, FontWeight.Bold, C.Green)
            usable -> Txt("اعمال کن", 12.sp, FontWeight.Bold, C.Pink)
            else -> Price(item.price, dim)
        }
        if (!item.isTheme && owned > 0) Txt("داری: ${Fa.n(owned)}", 11.sp, color = C.Muted, lineHeight = 14.sp)
    }
}

@Composable
private fun ColumnScope.BagPanel(vm: AppVM, st: HouseState, ctl: HouseController, onClose: () -> Unit) {
    val cat = vm.houseCatalog
    var query by remember { mutableStateOf("") }
    val catNames = remember(cat) { cat.cats.associate { it.id to it.name } }
    val toks = searchTokens(query)
    val spareAll = cat.items.filter { !it.isTheme && st.spare(it.id) > 0 }
    val themesAll = cat.items.filter { it.isTheme && ((st.inventory[it.id] ?: 0) > 0 || it.price == 0) }
    val spare = if (toks.isEmpty()) spareAll else spareAll.filter { it.found(toks, catNames[it.cat] ?: "") }
    val themes = if (toks.isEmpty()) themesAll else themesAll.filter { it.found(toks, catNames[it.cat] ?: "") }
    PanelHeader("وسایل من", onClose)
    Spacer(Modifier.height(8.dp))
    SearchBar(query, { query = it }, "جستجو بین وسایلت…", Modifier.padding(horizontal = 16.dp))
    Spacer(Modifier.height(8.dp))
    if (spareAll.isEmpty() && themesAll.size <= 2 && toks.isEmpty()) {
        Txt("همه‌ی وسایلت تو خونه‌ست. از فروشگاه چیز جدید بگیر!", 14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
    } else if (spare.isEmpty() && themes.isEmpty()) {
        Txt("چیزی پیدا نشد؛ یه اسم دیگه امتحان کن", 14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
    }
    LazyVerticalGrid(
        GridCells.Fixed(3), modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for ((cid, list) in spare.groupBy { it.cat }) {
            item(key = "bh$cid", span = { GridItemSpan(maxLineSpan) }) { SectionHead(catNames[cid] ?: "", list.size) }
            items(list, key = { "i" + it.id }) { item ->
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(C.Paper).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.pressable { ctl.place(item.id); onClose() }) { Thumb(item.id, 72) }
                    Txt(item.name, 12.sp, FontWeight.Medium, C.Text, Modifier.padding(top = 4.dp), TextAlign.Center, lineHeight = 16.sp, maxLines = 2)
                    Txt("${Fa.n(st.spare(item.id))} عدد آماده", 11.sp, color = C.Muted, lineHeight = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Txt(
                        "فروش ${Fa.n(item.price / 2)}", 12.sp, FontWeight.Medium, C.Red,
                        Modifier.clip(RoundedCornerShape(12.dp)).background(C.SurfaceAlt).pressable { vm.houseSell(item.id) }.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
        if (themes.isNotEmpty()) item(key = "bhtheme", span = { GridItemSpan(maxLineSpan) }) { SectionHead("رنگ دیوار و کف", themes.size) }
        items(themes, key = { "t" + it.id }) { item ->
            val active = ctl.scene.rooms[ctl.scene.selRoom ?: ""]?.let { it.wall == item.id || it.floor == item.id } ?: false
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(C.Paper).pressable { if (!active) ctl.scene.applyTheme(item.id) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Thumb(item.id, 72)
                Txt(item.name, 12.sp, FontWeight.Medium, C.Text, Modifier.padding(top = 4.dp), TextAlign.Center, lineHeight = 16.sp, maxLines = 2)
                if (active) Txt("فعاله", 12.sp, FontWeight.Bold, C.Green) else Txt("اعمال کن", 12.sp, FontWeight.Bold, C.Pink)
            }
        }
    }
}

@Composable
private fun ColumnScope.MissionsPanel(st: HouseState, isHer: Boolean, onClose: () -> Unit) {
    PanelHeader("سکه بگیر", onClose)
    Spacer(Modifier.height(8.dp))
    LazyColumn(modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Txt("ماموریت‌های دونفره‌ی امروز", 13.sp, FontWeight.Bold, C.Muted) }
        items(st.missions()) { m ->
            TaskRow(m.title, "+${Fa.n(m.reward)} سکه", m.have, m.need, m.done)
        }
        item { Spacer(Modifier.height(2.dp)); Txt("کارهای خودت", 13.sp, FontWeight.Bold, C.Muted) }
        items(st.daily(isHer)) { t -> TaskRow(t.title, t.reward, t.have, t.need, t.done) }
        item {
            Spacer(Modifier.height(4.dp))
            Txt("هر ۷ روز پشت‌سرهم، ۵۰ سکه‌ی جایزه. سکه‌ها مال هر دوتونه.", 12.sp, color = C.Muted, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun TaskRow(title: String, reward: String, have: Int, need: Int, done: Boolean) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Paper).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(if (done) C.Green else C.SurfaceAlt), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
            else Txt("${Fa.n(have)}/${Fa.n(need)}", 10.sp, FontWeight.Bold, C.Muted, lineHeight = 12.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Txt(title, 14.sp, FontWeight.Medium, if (done) C.Muted else C.Text, lineHeight = 20.sp)
        }
        Txt(reward, 12.sp, FontWeight.Bold, if (done) C.Muted else CoinGold)
    }
}


// ---------------------------------------------------------------------- map buttons + build panel
@Composable
private fun MapButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(C.Surface).pressable(role = null) { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = C.Text, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ColumnScope.SettingsPanel(ctl: HouseController, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val s = ctl.scene
    PanelHeader("تنظیمات خونه", onClose)
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(C.Paper).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt("دیوارهای بین اتاق‌ها کوتاه باشه", 15.sp, FontWeight.Bold)
            Txt(
                "دیوار بین اتاق‌های چسبیده معمولاً کامل و بلنده. با کوتاه‌کردنش داخل اتاق پشتی رو راحت‌تر می‌بینی. تا وقتی کوتاهه، وسایل آویزون به اون دیوارها دیده نمی‌شن (چیزی پاک نمی‌شه).",
                12.sp, color = C.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = s.lowWalls, onCheckedChange = { s.lowWalls = it; HousePrefs.setLowWalls(ctx, it) })
    }
}

// ---------------------------------------------------------------------- manual merge
/** Merges (or splits) the given walls one after another; stops at the first one the server refuses. */
private fun runMerges(vm: AppVM, walls: List<MergeOption>, on: Boolean, done: () -> Unit) {
    val w = walls.firstOrNull()
    if (w == null) { done(); return }
    vm.houseMerge(HouseWorld.key(w.c, w.r), w.side, on) { runMerges(vm, walls.drop(1), on, done) }
}

@Composable
private fun MergeBar(vm: AppVM, st: HouseState, ctl: HouseController) {
    val s = ctl.scene
    val price = vm.houseCatalog.world.mergePrice
    val walls = s.plan.wallsBetween(s.mergePick)
    val toMerge = walls.filter { !it.merged }
    val toSplit = walls.filter { it.merged }
    val apart = s.plan.unmergeablePairs(s.mergePick)
    val cost = toMerge.size * price
    val afford = st.coins >= cost
    fun finish() { s.mergeMode = false; s.mergePick = emptySet() }
    val hint = when {
        s.mergePick.size < 2 -> "روی اتاق‌ها یا زمین‌هایی که می‌خوای باهم یکی بشن بزن (حداقل دو تا)"
        walls.isEmpty() && apart > 0 -> "اتاق با زمین خالی یکی نمی‌شه؛ اتاق با اتاق و زمین با زمین انتخاب کن"
        walls.isEmpty() -> "این‌ها کنار هم نیستن؛ باید دیوارشون به هم بخوره"
        else -> buildString {
            append("${Fa.n(s.mergePick.size)} مورد انتخاب شد")
            if (toMerge.isNotEmpty()) append(" · ${Fa.n(toMerge.size)} دیوار برای یکی‌شدن")
            if (toSplit.isNotEmpty()) append(" · ${Fa.n(toSplit.size)} دیوار یکی‌شده")
            if (apart > 0) append(" · ${Fa.n(apart)} جفت اتاق و زمین یکی نمی‌شن")
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(26.dp)).background(C.Surface).padding(12.dp),
    ) {
        Txt(hint, 13.sp, FontWeight.Medium, C.Text, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.SurfaceAlt).pressable { finish() }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Txt("لغو", 13.sp, FontWeight.Medium, C.Text) }
            Spacer(Modifier.weight(1f))
            if (toSplit.isNotEmpty()) {
                Box(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.SurfaceAlt)
                        .pressable {
                            if (toSplit.any { s.straddles(WallSpot(it.c, it.r, it.side)) }) vm.toast("یه وسیله رو مرز این دو فضا ایستاده؛ اول جابه‌جاش کن")
                            else runMerges(vm, toSplit, false) { finish() }
                        }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Txt("جدا کن", 13.sp, FontWeight.Bold, C.Text) }
            }
            if (toMerge.isNotEmpty()) {
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (afford) C.Pink else C.SurfaceAlt)
                        .pressable {
                            when {
                                toMerge.any { s.hasWallPiecesOn(WallSpot(it.c, it.r, it.side)) } -> vm.toast("اول وسایل آویزون به دیوار بینشون (پنجره، قاب…) رو بردار")
                                !afford -> vm.toast("سکه‌ات کافی نیست؛ از «سکه» کمک بگیر")
                                else -> runMerges(vm, toMerge, true) { finish() }
                            }
                        }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt("یکی کن", 13.sp, FontWeight.Bold, if (afford) Color.White else C.Muted)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.MonetizationOn, null, tint = if (afford) Color.White else C.Muted, modifier = Modifier.size(15.dp))
                    Txt(Fa.n(cost), 13.sp, FontWeight.Bold, if (afford) Color.White else C.Muted, Modifier.padding(start = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.BuildPanel(vm: AppVM, st: HouseState, ctl: HouseController, onClose: () -> Unit) {
    val s = ctl.scene
    val cat = vm.houseCatalog
    var confirm by remember { mutableStateOf<RoomType?>(null) }
    PanelHeader("ساخت‌وساز", onClose)
    Spacer(Modifier.height(8.dp))
    if (s.legacy) {
        Txt(
            "برای بزرگ‌کردن خونه، فایل migrations_014_house_world.sql رو یک بار توی Supabase، بخش SQL Editor اجرا کن.",
            14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp), lineHeight = 22.sp,
        )
        return
    }
    val land = s.landSel
    val key = s.selRoom
    val cur = key?.let { s.rooms[it] }
    LazyVerticalGrid(
        GridCells.Fixed(2), modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Txt("${Fa.n(s.rooms.size)} از ${Fa.n(HouseWorld.GRID * HouseWorld.GRID)} زمین مال شماست", 13.sp, FontWeight.Bold, C.Muted)
        }
        if (land != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val afford = st.coins >= s.landPrice
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Paper).padding(14.dp)) {
                    Txt("زمین خالی کنار خونه", 16.sp, FontWeight.Bold)
                    Txt("اول زمین رو می‌خری و حیاط می‌شه؛ بعد هر اتاقی که خواستی روش می‌سازی.", 12.sp, color = C.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Price(s.landPrice, !afford)
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(if (afford) C.Pink else C.SurfaceAlt)
                                .pressable {
                                    if (afford) { s.pendingFocus = land; vm.housePlotBuy(land) { s.landSel = null; s.selRoom = land } }
                                    else vm.toast("سکه‌ات کافی نیست؛ از «سکه» کمک بگیر")
                                }.padding(horizontal = 22.dp, vertical = 9.dp),
                        ) { Txt("بخر", 14.sp, FontWeight.Bold, if (afford) Color.White else C.Muted) }
                    }
                }
            }
        } else if (key != null && cur != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val now = if (cur.t == HouseWorld.YARD) "🌿 حیاط (زمین خالی)" else cat.room(cur.t)?.let { it.icon + " " + it.name } ?: "اتاق"
                Column {
                    Txt("اتاق انتخاب‌شده: $now", 15.sp, FontWeight.Bold)
                    Txt("برای ساختن یا بازسازی، نوعش رو انتخاب کن (باید خالی از وسیله باشه)", 12.sp, color = C.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            items(cat.rooms, key = { it.id }) { t ->
                val here = cur.t == t.id
                val afford = st.coins >= t.price
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(if (here) C.PinkSoft else C.Paper)
                        .pressable {
                            when {
                                here -> vm.toast("الان همینه")
                                !afford -> vm.toast("سکه‌ات کافی نیست؛ از «سکه» کمک بگیر")
                                cur.t == HouseWorld.YARD -> vm.houseBuild(key, t.id)
                                else -> confirm = t
                            }
                        }.padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(t.icon, 24.sp)
                        Txt(t.name, 14.sp, FontWeight.Bold, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                    Txt(t.blurb, 11.sp, color = C.Muted, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 2)
                    Spacer(Modifier.height(6.dp))
                    if (here) Txt("همینه", 12.sp, FontWeight.Bold, C.Green) else Price(t.price, !afford)
                }
            }
        }
        if (land == null && key != null && cur != null && s.plan.count >= 2) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Paper).padding(14.dp)) {
                    Txt("یکی‌کردن اتاق‌ها و زمین‌ها", 15.sp, FontWeight.Bold)
                    Txt(
                        "خودت انتخاب می‌کنی کدوم اتاق‌ها یا زمین‌ها باهم یکی بشن: اتاق با اتاق و زمین با زمین. دیوار بینشون برداشته می‌شه و یه فضای بزرگ‌تر می‌شه. هر دیوار ${Fa.n(cat.world.mergePrice)} سکه‌ست و جداکردنشون رایگانه.",
                        12.sp, color = C.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(C.Pink)
                            .pressable { s.mergePick = setOf(key); s.mergeMode = true; onClose() }
                            .padding(horizontal = 20.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Txt("انتخاب برای یکی‌کردن", 14.sp, FontWeight.Bold, Color.White, Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Txt("برای زمین جدید روی علامت + کنار خونه بزن. دیوار و کف هر اتاق رو از فروشگاه عوض کن.", 12.sp, color = C.Muted, lineHeight = 18.sp)
        }
    }
    val c = confirm
    if (c != null && key != null) {
        ConfirmDialog(
            title = "بازسازی به ${c.name}؟",
            text = "دیوار و کف این اتاق به حالت پیش‌فرض ${c.name} برمی‌گرده و ${Fa.n(c.price)} سکه می‌ره.",
            confirm = "بازسازی",
            danger = false,
            onConfirm = { confirm = null; vm.houseBuild(key, c.id) },
            onDismiss = { confirm = null },
        )
    }
}
