package dev.imhamid.period.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebResourceError
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.imhamid.period.data.Api
import dev.imhamid.period.data.HouseItem
import dev.imhamid.period.data.HouseState
import dev.imhamid.period.data.Placed
import dev.imhamid.period.data.daily
import dev.imhamid.period.data.missions
import kotlinx.coroutines.delay
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

private val CoinGold = Color(0xFFFFB300)

private enum class HousePanel { None, Shop, Bag, Missions }

/** Item pictures drawn by the 3D scene itself (see House.thumbs in engine.js) and kept for the shop. */
object HouseThumbs {
    val map = mutableStateMapOf<String, ImageBitmap>()

    fun put(id: String?, dataUrl: String?) {
        if (id == null || dataUrl == null) return
        runCatching {
            val bytes = android.util.Base64.decode(dataUrl.substringAfter(','), android.util.Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { map[id] = it.asImageBitmap() }
        }
    }
}

/** Talks to the page in the WebView. */
private class HouseController {
    var web: WebView? = null
    var ready by mutableStateOf(false)
    /** Retry uses a software layer: some GPUs/ROMs paint a hardware-layer WebView white. */
    var software = false
    /** True once the page has really drawn a frame (ready alone does not prove the WebView is visible). */
    var drawn by mutableStateOf(false)
    /** What went wrong while the page started (shown instead of a blank screen). */
    val errors = mutableStateListOf<String>()
    val warnings = mutableListOf<String>()
    /** GPU / WebGL description reported by the page. */
    var info by mutableStateOf("")
    /** Which WebView app renders the page (an old one may not understand the 3D code). */
    var webView by mutableStateOf("")

    fun fail(m: String?) { val t = (m ?: "unknown").take(220); if (t !in errors && errors.size < 4) errors.add(t) }

    fun js(code: String) { web?.evaluateJavascript(code, null) }
    fun place(id: String) = js("House.place(${JsonPrimitive(id)})")
    fun rotate() = js("House.rotate()")
    fun store() = js("House.store()")
    fun deselect() = js("House.deselect()")
    fun hearts() = js("House.hearts()")

    fun push(st: HouseState) {
        if (!ready) return
        val o = buildJsonObject {
            put("layout", Api.json.encodeToJsonElement(MapSerializer(String.serializer(), Placed.serializer()), st.layout))
            put("theme", JsonObject(st.theme.mapValues { JsonPrimitive(it.value) }))
        }
        js("House.setState($o)")
    }
}

private class HouseBridge(private val onMessage: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun post(s: String) { main.post { onMessage(s) } }
}

private fun handleMessage(vm: AppVM, ctl: HouseController, raw: String) {
    val o = runCatching { Api.json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
    fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    fun d(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull
    when (s("t")) {
        "ready" -> {
            ctl.ready = true
            vm.house?.let { ctl.push(it) }
            if (HouseThumbs.map.size < vm.houseCatalog.items.size) ctl.js("House.thumbs()")
        }
        "sel" -> vm.houseSel = s("uid")?.let { it to (s("id") ?: "") }
        "put" -> vm.housePut(s("uid") ?: return, s("i") ?: return, d("x") ?: return, d("z") ?: return, (d("r") ?: 0.0).toInt())
        "remove" -> vm.houseRemove(s("uid") ?: return)
        "theme" -> vm.houseTheme(s("id") ?: return)
        "error" -> ctl.fail(s("m"))
        "gl" -> ctl.info = s("m") ?: ""
        "frame" -> ctl.drawn = true
        "toast" -> vm.toast(s("m") ?: "")
        "thumb" -> HouseThumbs.put(s("id"), s("d"))
    }
}

@Composable
fun HouseTab(vm: AppVM) {
    val st = vm.house
    val ctl = remember { HouseController() }
    var panel by remember { mutableStateOf(HousePanel.None) }

    var reloadKey by remember { mutableIntStateOf(0) }
    ctl.software = reloadKey % 2 == 1
    LaunchedEffect(reloadKey) {
        ctl.ready = false; ctl.drawn = false; ctl.errors.clear(); ctl.warnings.clear()
        delay(8000)
        if (!ctl.ready && ctl.errors.isEmpty()) ctl.fail("timeout: the 3D page did not start" + ctl.warnings.takeLast(2).joinToString("") { " | $it" })
        else if (ctl.ready && !ctl.drawn && ctl.errors.isEmpty()) ctl.fail("the 3D page started but never drew a frame (blank WebView)")
    }
    LaunchedEffect(Unit) {
        while (true) {
            vm.houseRefresh()
            delay(6000) // both of you see each other's changes within a few seconds
        }
    }
    LaunchedEffect(vm.house, vm.houseEpoch) { vm.house?.let { ctl.push(it) } }
    LaunchedEffect(vm.houseBurst) { if (vm.houseBurst > 0) ctl.hearts() }
    DisposableEffect(Unit) { onDispose { vm.houseSel = null } }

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
                key(reloadKey) { HouseWebView(vm, ctl, Modifier.fillMaxSize()) }
                if (st == null && ctl.errors.isEmpty()) Txt("در حال ساختن خونه…", 14.sp, color = C.Muted, modifier = Modifier.align(Alignment.Center))
                if ((!ctl.ready || !ctl.drawn) && ctl.errors.isNotEmpty()) {
                    Panel(Modifier.align(Alignment.Center).padding(24.dp)) {
                        Txt("نمایش سه‌بعدی بالا نیومد", 17.sp, FontWeight.Bold, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Txt(ctl.errors.joinToString("\n"), 12.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth(), lineHeight = 18.sp)
                        if (ctl.webView.isNotEmpty() || ctl.info.isNotEmpty()) Txt(listOf(ctl.webView, ctl.info).filter { it.isNotEmpty() }.joinToString("\n"), 11.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), lineHeight = 16.sp)
                        Spacer(Modifier.height(12.dp))
                        BigButton("تلاش دوباره", { reloadKey++ }, Modifier.fillMaxWidth())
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
                                Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.Surface).padding(top = 14.dp),
                            ) {
                                when (panel) {
                                    HousePanel.Shop -> ShopPanel(vm, st, ctl) { panel = HousePanel.None }
                                    HousePanel.Bag -> BagPanel(vm, st, ctl) { panel = HousePanel.None }
                                    HousePanel.Missions -> MissionsPanel(st) { panel = HousePanel.None }
                                    HousePanel.None -> {}
                                }
                            }
                        }
                    }
                    if (panel == HousePanel.None && st != null) {
                        val sel = vm.houseSel
                        if (sel != null) SelectionBar(vm, ctl, vm.houseCatalog.item(sel.second)?.name ?: "")
                        else ActionBar(onShop = { panel = HousePanel.Shop }, onBag = { panel = HousePanel.Bag }, onMissions = { panel = HousePanel.Missions })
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

// ---------------------------------------------------------------------- the 3D view
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HouseWebView(vm: AppVM, ctl: HouseController, modifier: Modifier) {
    val ctx = LocalContext.current
    val catalogJs = remember { ctx.assets.open("house/catalog.json").bufferedReader().use { it.readText() } }
    val dark = C.dark
    AndroidView(
        modifier = modifier,
        factory = { c ->
            // assets are served from https://appassets.androidplatform.net/ (works on every WebView; file:// access is restricted on newer ones)
            ctl.webView = WebViewCompat.getCurrentWebViewPackage(c)?.let { "WebView ${it.versionName}" } ?: "WebView ?"
            val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(c)).build()
            WebView(c).apply {
                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                // Transparent, so the pink gradient behind shows (never a white block) while/if the page is not drawn.
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setLayerType(if (ctl.software) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                addJavascriptInterface(HouseBridge { handleMessage(vm, ctl, it) }, "Android")
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                        val where = "(${m.sourceId().substringAfterLast('/')}:${m.lineNumber()})"
                        when (m.messageLevel()) {
                            ConsoleMessage.MessageLevel.ERROR -> ctl.fail("${m.message()} $where")
                            ConsoleMessage.MessageLevel.WARNING -> if (ctl.warnings.size < 6) ctl.warnings.add("${m.message().take(90)} $where")
                            else -> {}
                        }
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        // the page has no icon; answering here keeps WebView from asking the (fake) host over the network
                        if (request.url.path?.endsWith("favicon.ico") == true) return WebResourceResponse("image/x-icon", null, java.io.ByteArrayInputStream(ByteArray(0)))
                        return loader.shouldInterceptRequest(request.url)
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) ctl.fail("load error ${error.errorCode}: ${error.description} ${request.url.lastPathSegment}")
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        ctl.fail("the WebView process stopped")
                        return true
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        val bg = if (dark) "linear-gradient(180deg,#2a1d26,#1b1b22)" else "linear-gradient(180deg,#ffeaf2,#fff4e8)"
                        view.evaluateJavascript(
                            "try{document.body.style.background='$bg';House.init($catalogJs)}catch(e){Android.post(JSON.stringify({t:'error',m:String(e)}))}",
                            null,
                        )
                    }
                }
                ctl.web = this
                loadUrl("https://appassets.androidplatform.net/assets/house/index.html")
            }
        },
        onRelease = { w ->
            w.removeJavascriptInterface("Android")
            ctl.web = null
            ctl.ready = false
            w.destroy()
        },
    )
}

// ---------------------------------------------------------------------- bottom bars
@Composable
private fun ActionBar(onShop: () -> Unit, onBag: () -> Unit, onMissions: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BarButton(Icons.Rounded.Storefront, "فروشگاه", Modifier.weight(1f), C.Pink, Color.White, onShop)
        BarButton(Icons.Rounded.Inventory2, "وسایل من", Modifier.weight(1f), C.Surface, C.Text, onBag)
        BarButton(Icons.Rounded.EmojiEvents, "سکه بگیر", Modifier.weight(1f), C.Surface, C.Text, onMissions)
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg).pressable { onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Txt(text, 14.sp, FontWeight.Bold, fg, Modifier.padding(start = 6.dp))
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
    val img = HouseThumbs.map[id]
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(16.dp)).background(C.SurfaceAlt), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun Price(price: Int, dim: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.MonetizationOn, null, tint = if (dim) C.Muted else CoinGold, modifier = Modifier.size(15.dp))
        Txt(if (price == 0) "رایگان" else Fa.n(price), 12.sp, FontWeight.Bold, if (dim) C.Muted else C.Text, Modifier.padding(start = 3.dp))
    }
}

@Composable
private fun ColumnScope.ShopPanel(vm: AppVM, st: HouseState, ctl: HouseController, onClose: () -> Unit) {
    val cat = vm.houseCatalog
    var current by remember { mutableStateOf(cat.cats.firstOrNull()?.id ?: "") }
    PanelHeader("فروشگاه", onClose)
    Spacer(Modifier.height(10.dp))
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(cat.cats) { c -> FilterChip(c.name, current == c.id) { current = c.id } }
    }
    Spacer(Modifier.height(10.dp))
    val list = cat.items.filter { it.cat == current }
    LazyVerticalGrid(
        GridCells.Fixed(3), modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list, key = { it.id }) { it2 -> ShopCard(vm, st, ctl, it2) }
    }
}

@Composable
private fun ShopCard(vm: AppVM, st: HouseState, ctl: HouseController, item: HouseItem) {
    val owned = st.inventory[item.id] ?: 0
    val themeActive = st.theme.values.contains(item.id)
    val usable = item.isTheme && (owned > 0 || item.price == 0)
    val canBuy = st.coins >= item.price && !(item.isTheme && owned > 0)
    val dim = !usable && !canBuy
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(C.Paper).pressable {
            when {
                usable -> if (!themeActive) vm.houseTheme(item.id)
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
    val spare = cat.items.filter { !it.isTheme && st.spare(it.id) > 0 }
    val themes = cat.items.filter { it.isTheme && ((st.inventory[it.id] ?: 0) > 0 || it.price == 0) }
    PanelHeader("وسایل من", onClose)
    Spacer(Modifier.height(10.dp))
    if (spare.isEmpty() && themes.size <= 2) {
        Txt("همه‌ی وسایلت تو خونه‌ست. از فروشگاه چیز جدید بگیر!", 14.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
    }
    LazyVerticalGrid(
        GridCells.Fixed(3), modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(spare, key = { "i" + it.id }) { item ->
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
        items(themes, key = { "t" + it.id }) { item ->
            val active = st.theme.values.contains(item.id)
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(C.Paper).pressable { if (!active) vm.houseTheme(item.id) }.padding(8.dp),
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
private fun ColumnScope.MissionsPanel(st: HouseState, onClose: () -> Unit) {
    PanelHeader("سکه بگیر", onClose)
    Spacer(Modifier.height(8.dp))
    LazyColumn(modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Txt("ماموریت‌های دونفره‌ی امروز", 13.sp, FontWeight.Bold, C.Muted) }
        items(st.missions()) { m ->
            TaskRow(m.title, "+${Fa.n(m.reward)} سکه", m.have, m.need, m.done)
        }
        item { Spacer(Modifier.height(2.dp)); Txt("کارهای خودت", 13.sp, FontWeight.Bold, C.Muted) }
        items(st.daily()) { t -> TaskRow(t.title, t.reward, t.have, t.need, t.done) }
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
