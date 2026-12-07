package com.example.medreminder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = 6.2831855f
private fun Float.rad() = this * 0.017453292f
private fun dir(deg: Float) = Offset(cos(deg.rad()), sin(deg.rad()))

private data class P(
    val x: Float, val y: Float, val s: Float,
    val sp: Float, val ph: Float, val r: Float, val v: Int
)

// Безопасные обёртки, которые 100% работают в любой версии Compose
private inline fun DrawScope.withRotation(degrees: Float, pivot: Offset, block: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.rotate(degrees, pivot.x, pivot.y)
    block()
    drawContext.canvas.restore()
}

private inline fun DrawScope.withClip(path: Path, block: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.clipPath(path)
    block()
    drawContext.canvas.restore()
}

@Composable
fun HolidayOverlay(type: String, color: Int) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // Анимация ~30 кадров/с вместо 60: заметно меньше нагрузки и расхода батареи
        // (каждый кадр создаёт много Path и Brush), а на глаз разницы почти нет.
        var start = -1L
        var last = 0L
        while (true) withFrameNanos { now ->
            if (start < 0L) start = now
            if (now - last >= 33_000_000L) {
                last = now
                t = (now - start) / 1_000_000_000f
            }
        }
    }
    // type может быть составным: "easter+cosmos" — тогда рисуются все праздники сразу
    val types = remember(type) { type.split('+').filter { it.isNotBlank() } }
    val parts = remember(type) {
        // При совпадении праздников частиц меньше, чтобы экран не превращался в кашу
        val share = when (types.size) { 1 -> 1f; 2 -> .65f; else -> .5f }
        types.map { ty ->
            val rnd = Random(ty.hashCode())
            ty to List((pCount(ty) * share).toInt().coerceAtLeast(6)) {
                P(rnd.nextFloat(), rnd.nextFloat(), 0.55f + rnd.nextFloat() * 0.9f,
                    0.35f + rnd.nextFloat() * 0.8f, rnd.nextFloat(), rnd.nextFloat() * 360f, rnd.nextInt(5))
            }
        }
    }
    val fronts = remember(type) { types.filter { it in FRONT_TYPES } }
    Canvas(Modifier.fillMaxSize()) {
        val base = Color(color)
        drawRect(Brush.verticalGradient(listOf(base.copy(alpha = .34f), Color.Transparent, base.copy(alpha = .26f))))
        types.forEach { scene(it, t, base) }
        parts.forEach { (ty, list) -> list.forEach { part(ty, it, t, base) } }
        if (fronts.size <= 1) {
            fronts.forEach { front(it, t, base) }
        } else {
            // Нижние украшения нескольких праздников делим на «слоты» по ширине экрана,
            // чтобы ёлки, свечи, куличи и костры не рисовались друг на друге
            val n = fronts.size.toFloat()
            fronts.forEachIndexed { k, ty ->
                drawContext.canvas.save()
                drawContext.canvas.translate(size.width * k / n, size.height * (1f - 1f / n))
                drawContext.canvas.scale(1f / n, 1f / n)
                front(ty, t, base)
                drawContext.canvas.restore()
            }
        }
    }
}

/** Праздники, у которых есть нижнее украшение в front(). */
private val FRONT_TYPES = setOf(
    "newyear", "maslenitsa", "midsummer", "kupala", "walpurgis", "yule",
    "sretenie", "alfablot", "christmas", "march8", "family", "halloween", "easter", "yarilo"
)

private fun pCount(type: String) = when (type) {
    "newyear", "oldnew", "christmas", "gromnitsa", "sretenie", "ilya", "perun", "cosmos" -> 30
    "valentine", "march8", "family", "redhill", "easter" -> 18
    "honey", "knowledge", "teacher", "halloween" -> 13
    "aids", "diabetes", "health", "earth", "may1", "victory" -> 14
    else -> 20
}

private fun DrawScope.scene(type: String, t: Float, base: Color) {
    val w = size.width; val h = size.height; val u = min(w, h)
    when (type) {
        "newyear" -> {
            val n = 12
            for (i in 0..n) {
                val x = w * i / n
                val y = h * .06f + sin(i * .8f) * u * .02f
                val on = ((t * 2f + i * .5f) % 3f) < 1.6f
                val c = listOf(Color(0xFFFF5252), Color(0xFFFFD54F), Color(0xFF69F0AE), Color(0xFF40C4FF))[i % 4]
                if (on) drawCircle(c.copy(alpha = .28f), u * .035f, Offset(x, y))
                drawCircle(c.copy(alpha = if (on) .95f else .3f), u * .012f, Offset(x, y))
            }
        }
        "christmas" -> bethlehemStar(Offset(w * .5f, h * .16f), u * .13f, t)
        "oldnew" -> clock(Offset(w * .5f, h * .18f), u * .13f, t)
        "ostara", "yarilo", "midsummer", "redhill" -> sun(Offset(w * .5f, h * .15f), u * .10f, t, Color(0xFFFFD54F))
        "yule" -> sunWheel(Offset(w * .5f, h * .17f), u * .13f, t)
        "patrick" -> {
            val cs = listOf(Color(0xFFEF5350), Color(0xFFFFA726), Color(0xFFFFEE58), Color(0xFF66BB6A), Color(0xFF42A5F5), Color(0xFF7E57C2))
            cs.forEachIndexed { i, c ->
                drawArc(c.copy(alpha = .22f), 180f, 180f, false,
                    topLeft = Offset(w * .5f - u * (.62f - i * .045f), h * .55f - u * (.62f - i * .045f)),
                    size = Size(u * (1.24f - i * .09f), u * (1.24f - i * .09f)),
                    style = Stroke(u * .035f))
            }
        }
        "earth" -> globe(Offset(w * .5f, h * .42f), u * .26f, t)
        "diabetes" -> {
            val pulse = 1f + .06f * sin(t * 2f)
            drawCircle(Color(0xFF42A5F5).copy(alpha = .16f), u * .30f * pulse, Offset(w * .5f, h * .42f))
            drawCircle(Color(0xFF1E88E5).copy(alpha = .75f), u * .24f * pulse, Offset(w * .5f, h * .42f), style = Stroke(u * .055f))
        }
        "aids" -> redRibbon(Offset(w * .5f, h * .40f), u * .30f, .92f)
        "health" -> {
            medCross(Offset(w * .5f, h * .34f), u * .17f, Color(0xFF66BB6A), .30f)
            ecg(h * .60f, w, u, t)
        }
        "may1" -> hammerSickle(Offset(w * .5f, h * .34f), u * .17f, .30f)
        "victory" -> georgiev(h * .30f, w, u, t, .55f)
        "honey" -> {
            val r = u * .075f
            val cols = (w / (r * 1.74f)).toInt() + 1
            val rows = (h / (r * 1.5f)).toInt() + 1
            for (row in 0..rows) for (col in 0..cols) {
                val cx = col * r * 1.74f + (if (row % 2 == 0) 0f else r * .87f)
                val cy = row * r * 1.5f
                val fill = ((sin(t * .7f + row * .5f + col * .3f) + 1f) / 2f)
                hex(Offset(cx, cy), r, Color(0xFFFFB300), .07f + fill * .16f)
            }
        }
        "halloween" -> {
            drawCircle(Color(0xFFFFF59D).copy(alpha = .18f), u * .18f, Offset(w * .82f, h * .14f))
            drawCircle(Color(0xFFFFF9C4).copy(alpha = .85f), u * .10f, Offset(w * .82f, h * .14f))
            drawCircle(base.copy(alpha = .9f), u * .085f, Offset(w * .86f, h * .115f))
        }
        "walpurgis" -> crescent(Offset(w * .82f, h * .14f), u * .09f)
        "gromnitsa", "ilya", "perun" -> {
            val f = (t * .8f) % 4f
            if (f < .12f) drawRect(Color.White.copy(alpha = .22f * (1f - f / .12f)))
            for (i in 0..3) cloud(Offset(w * (.15f + i * .26f), h * (.10f + (i % 2) * .05f)), u * .12f)
        }
        "pokrov" -> veil(h * .12f, w, u, t)
        "cosmos" -> {
            drawCircle(Color(0xFF5C6BC0).copy(alpha = .5f), u * .09f, Offset(w * .80f, h * .20f))
            drawArc(Color(0xFFB39DDB).copy(alpha = .6f), 200f, 140f, false,
                topLeft = Offset(w * .80f - u * .15f, h * .20f - u * .05f), size = Size(u * .30f, u * .10f), style = Stroke(u * .012f))
            // Космонавт в оранжевом скафандре плавает и машет рукой: «Поехали!»
            cosmonaut(Offset(w * .24f + sin(t * .5f) * u * .03f, h * .17f + sin(t * .8f) * u * .02f), u * .06f, t)
        }
    }
}

private fun DrawScope.part(type: String, p: P, t: Float, base: Color) {
    val w = size.width; val h = size.height; val u = min(w, h)
    fun fall(k: Float = 1f) = ((p.y + t * p.sp * .07f * k) % 1.2f - .1f) * h
    fun rise(k: Float = 1f) = (1.1f - ((p.y + t * p.sp * .07f * k) % 1.2f)) * h
    fun sway() = (p.x + .05f * sin(t * p.sp + p.ph * TAU)) * w
    val rot = p.r + t * p.sp * 26f
    // Короткая яркая вспышка: ~12% времени цикла, остальное время 0
    fun flash(): Float { val k = (t * .45f + p.ph * 5f) % 1f; return if (k < .12f) 1f - k / .12f else 0f }

    when (type) {
        "newyear" -> {
            if (p.v == 0) firework(Offset(p.x * w, p.y * h * .55f + h * .05f), u * .22f, t * .55f + p.ph)
            else snowflake(Offset(sway(), fall()), u * .022f * p.s, rot, .85f)
        }
        "oldnew" -> {
            if (p.v == 0) confetti(Offset(sway(), fall(1.3f)), u * .016f * p.s, rot, p.v)
            else snowflake(Offset(sway(), fall()), u * .018f * p.s, rot, .7f)
        }
        "christmas" -> {
            if (p.v < 2) sparkle(Offset(p.x * w, p.y * h), u * .016f * p.s, .5f + .5f * sin(t * 2f + p.ph * TAU))
            else snowflake(Offset(sway(), fall(.7f)), u * .016f * p.s, rot, .6f)
        }
        "gromnitsa", "perun" -> {
            if (p.v == 0) { val f = flash(); if (f > 0f) bolt(Offset(p.x * w, p.y * h * .45f + h * .12f), u * .12f * p.s, f) }
            else if (type == "perun") oakLeaf(Offset(sway(), fall()), u * .026f * p.s, rot, .8f)
            else snowflake(Offset(sway(), fall()), u * .018f * p.s, rot, .7f)
        }
        "ilya" -> {
            if (p.v == 0) { val f = flash(); if (f > 0f) bolt(Offset(p.x * w, h * .22f), u * .10f, f * .8f) }
            else drawLine(Color(0xFF90CAF9).copy(alpha = .5f), Offset(p.x * w, fall(3.5f)),
                Offset(p.x * w + u * .006f, fall(3.5f) + u * .05f), u * .006f, StrokeCap.Round)
        }
        "veles" -> {
            when (p.v) {
                0, 1 -> paw(Offset(p.x * w, fall(.5f)), u * .026f * p.s, p.r, .75f)
                2 -> oakLeaf(Offset(sway(), fall(.8f)), u * .028f * p.s, rot, .8f)
                else -> rune(Offset(p.x * w, p.y * h), u * .040f * p.s, runeOf(p), .4f + .3f * sin(t + p.ph * TAU))
            }
        }
        "sretenie" -> sparkle(Offset(sway(), rise(.5f)), u * .012f * p.s, .6f)   // христианский праздник: без рун
        "alfablot" -> {
            if (p.v < 3) rune(Offset(p.x * w, p.y * h), u * .040f * p.s, runeOf(p), .35f + .35f * sin(t * 1.5f + p.ph * TAU))
            else sparkle(Offset(sway(), rise(.5f)), u * .012f * p.s, .6f)
        }
        "valentine" -> heart(Offset(sway(), rise()), u * .028f * p.s, Color(0xFFE53970), .9f, sin(t + p.ph * TAU) * 12f)
        "march8" -> {
            if (p.v == 0) heart(Offset(sway(), rise(.8f)), u * .018f * p.s, Color(0xFFF06292), .7f)
            else petal(Offset(sway(), fall(.8f)), u * .022f * p.s, rot, Color(0xFFF48FB1), .85f)
        }
        "maslenitsa" -> {
            if (p.v == 0) pancake(Offset(sway(), fall(.6f)), u * .035f * p.s, .9f)
            else ember(Offset(sway(), rise(1.6f)), u * .010f * p.s, .8f)
        }
        "patrick" -> clover(Offset(sway(), fall()), u * .024f * p.s, rot, .9f)
        "ostara" -> {
            if (p.v < 3) egg(Offset(sway(), rise(.7f)), u * .030f * p.s, p.v, rot * .3f, .95f)
            else sprout(Offset(p.x * w, h * .92f), u * .035f * p.s, .8f)
        }
        "fools" -> smiley(Offset(sway(), (p.y + .12f * sin(t * p.sp * 1.6f + p.ph * TAU)) * h), u * .032f * p.s, t + p.ph * TAU, .95f)
        "health" -> medCross(Offset(sway(), rise(.6f)), u * .018f * p.s, Color(0xFF81C784), .8f)
        "cosmos" -> {
            if (p.v < 2) rocket(Offset(p.x * w, rise(1.3f)), u * .050f * p.s, t, .95f)
            else sparkle(Offset(p.x * w, p.y * h), u * .010f * p.s, .35f + .65f * abs(sin(t * 1.8f + p.ph * TAU)))
        }
        "earth" -> oakLeaf(Offset(sway(), fall(.6f)), u * .022f * p.s, rot, .7f)
        "walpurgis", "midsummer", "kupala", "yule" -> {
            if (type == "walpurgis" && p.v == 0) bat(Offset(sway(), (p.y * .6f + .1f) * h), u * .035f * p.s, t * 6f + p.ph * TAU, .85f)
            else if (type == "kupala" && p.v == 0) wreath(Offset(sway(), h * .84f + sin(t + p.ph * TAU) * u * .01f), u * .030f * p.s, .9f)
            else ember(Offset(sway(), rise(1.7f)), u * .011f * p.s, .85f)
        }
        "may1" -> {
            if (p.v == 0) flag(Offset(p.x * w, fall(.5f)), u * .045f * p.s, t + p.ph * TAU, .9f)
            else petal(Offset(sway(), fall(.8f)), u * .018f * p.s, rot, Color(0xFFEF9A9A), .8f)
        }
        "victory" -> {
            if (p.v == 0) firework(Offset(p.x * w, p.y * h * .5f), u * .20f, t * .5f + p.ph)
            else if (p.v == 1) carnation(Offset(sway(), fall(.5f)), u * .026f * p.s, .9f)
            else star5(Offset(p.x * w, p.y * h), u * .014f * p.s, Color(0xFFFFD54F), .3f + .4f * abs(sin(t + p.ph * TAU)))
        }
        "yarilo" -> wheat(Offset(sway(), fall(.5f)), u * .035f * p.s, rot * .2f, .85f)
        "family", "redhill" -> {
            if (p.v == 0) flower(Offset(sway(), rise(.6f)), u * .022f * p.s, rot, .9f)
            else heart(Offset(sway(), rise(.8f)), u * .020f * p.s, Color(0xFFF06292), .8f)
        }
        "honey" -> {
            if (p.v < 3) bee(Offset((p.x + .12f * sin(t * p.sp * 1.3f + p.ph * TAU)) * w, (p.y + .08f * cos(t * p.sp + p.ph * TAU)) * h), u * .026f * p.s, t * 18f, .95f)
            else honeyDrop(Offset(sway(), fall(.7f)), u * .018f * p.s, .9f)
        }
        "apple" -> {
            if (p.v < 3) apple(Offset(sway(), fall()), u * .026f * p.s, rot * .2f, .95f)
            else oakLeaf(Offset(sway(), fall()), u * .024f * p.s, rot, .8f)
        }
        "teacher" -> {
            if (p.v < 3) book(Offset(sway(), fall(.55f)), u * .034f * p.s, sin(t + p.ph * TAU) * 10f, .95f)
            else pencil(Offset(sway(), fall(.8f)), u * .035f * p.s, rot * .3f, .9f)
        }
        "nut" -> {
            if (p.v < 3) nut(Offset(sway(), fall()), u * .024f * p.s, rot, .95f)
            else maple(Offset(sway(), fall(.8f)), u * .026f * p.s, rot, Color(0xFFA1662F), .8f)
        }
        "knowledge" -> {
            when (p.v) {
                0, 1 -> book(Offset(sway(), fall(.55f)), u * .032f * p.s, sin(t + p.ph * TAU) * 8f, .95f)
                2, 3 -> bell(Offset(sway(), fall(.55f)), u * .030f * p.s, sin(t * 2.4f + p.ph * TAU) * 20f, t, .95f)
                else -> pencil(Offset(sway(), fall(.7f)), u * .034f * p.s, rot * .3f, .9f)
            }
        }
        "mabon", "pokrov" -> maple(Offset(sway(), fall()), u * .030f * p.s, rot,
            listOf(Color(0xFFE65100), Color(0xFFBF360C), Color(0xFFF9A825), Color(0xFF8D6E63), Color(0xFFD84315))[p.v], .9f)
        "halloween" -> {
            when (p.v) {
                0 -> ghost(Offset(sway(), (p.y * .7f + .1f) * h), u * .034f * p.s, t + p.ph * TAU, .85f)
                1, 2 -> bat(Offset(sway(), (p.y * .6f + .08f) * h), u * .034f * p.s, t * 7f + p.ph * TAU, .9f)
                else -> sparkle(Offset(p.x * w, p.y * h), u * .010f * p.s, .4f)
            }
        }
        "diabetes" -> {
            if (p.v == 0) medCross(Offset(sway(), rise(.6f)), u * .016f * p.s, Color(0xFF90CAF9), .8f)
            else honeyDrop(Offset(sway(), fall(.7f)), u * .014f * p.s, .7f, Color(0xFF64B5F6))
        }
        "aids" -> redRibbon(Offset(sway(), rise(.55f)), u * .030f * p.s, .85f)
        "easter" -> {
            if (p.v < 4) egg(Offset(sway(), rise(.6f)), u * .032f * p.s, p.v, sin(t + p.ph * TAU) * 10f, .95f)
            else confetti(Offset(sway(), fall()), u * .012f * p.s, rot, p.v)
        }
        else -> sparkle(Offset(sway(), fall()), u * .014f * p.s, .6f)
    }
}

private fun DrawScope.front(type: String, t: Float, base: Color) {
    val w = size.width; val h = size.height; val u = min(w, h)
    when (type) {
        "newyear" -> {
            tree(Offset(w * .16f, h * .93f), u * .17f, t, .9f)
            tree(Offset(w * .84f, h * .96f), u * .21f, t + 1f, .9f)
            tree(Offset(w * .50f, h * 1.0f), u * .14f, t + 2f, .75f)
        }
        "maslenitsa", "midsummer", "kupala", "walpurgis", "yule" -> {
            bonfire(Offset(w * .5f, h * .95f), u * .20f, t)
            if (type == "kupala") waves(h * .90f, w, u, t)
            if (type == "maslenitsa") pancakeStack(Offset(w * .16f, h * .93f), u * .09f, t)
            if (type == "yule") { candle(Offset(w * .14f, h * .95f), u * .07f, t); candle(Offset(w * .86f, h * .95f), u * .07f, t + 1f) }
        }
        "sretenie", "alfablot", "christmas" -> {
            candle(Offset(w * .18f, h * .96f), u * .08f, t)
            candle(Offset(w * .50f, h * .98f), u * .10f, t + .7f)
            candle(Offset(w * .82f, h * .96f), u * .08f, t + 1.4f)
        }
        "march8" -> {
            for (i in 0..4) tulip(Offset(w * (.12f + i * .19f), h * .97f), u * .085f, t + i, .9f)
        }
        "family" -> {
            house(Offset(w * .20f, h * .95f), u * .12f, .85f)
            house(Offset(w * .78f, h * .97f), u * .14f, .85f)
        }
        "halloween" -> {
            pumpkin(Offset(w * .18f, h * .95f), u * .12f, t, .95f)
            pumpkin(Offset(w * .82f, h * .97f), u * .14f, t + 1f, .95f)
        }
        "easter" -> kulich(Offset(w * .5f, h * .97f), u * .13f, .95f)
        "yarilo" -> { for (i in 0..5) wheat(Offset(w * (.08f + i * .17f), h * .98f), u * .10f, sin(t + i) * 6f, .8f) }
    }
}

private fun poly(c: Offset, s: Float, pts: List<Pair<Float, Float>>) = Path().apply {
    pts.forEachIndexed { i, (x, y) ->
        val X = c.x + x * s; val Y = c.y + y * s
        if (i == 0) moveTo(X, Y) else lineTo(X, Y)
    }
    close()
}

private fun DrawScope.snowflake(c: Offset, r: Float, rot: Float, a: Float) {
    val col = Color.White.copy(alpha = a)
    withRotation(degrees = rot, pivot = c) {
        for (i in 0 until 6) {
            val d = dir(i * 60f)
            drawLine(col, c, Offset(c.x + d.x * r, c.y + d.y * r), r * .13f, StrokeCap.Round)
            listOf(.5f, .78f).forEach { f ->
                val b = Offset(c.x + d.x * r * f, c.y + d.y * r * f)
                listOf(55f, -55f).forEach { ang ->
                    val bd = dir(i * 60f + ang)
                    drawLine(col, b, Offset(b.x + bd.x * r * .3f, b.y + bd.y * r * .3f), r * .10f, StrokeCap.Round)
                }
            }
        }
        drawCircle(col, r * .16f, c)
    }
}

private fun DrawScope.heart(c: Offset, s: Float, col: Color, a: Float, rot: Float = 0f) {
    withRotation(degrees = rot, pivot = c) {
        val p = Path().apply {
            moveTo(c.x, c.y + s * .78f)
            cubicTo(c.x - s * 1.15f, c.y - s * .10f, c.x - s * .58f, c.y - s * 1.0f, c.x, c.y - s * .34f)
            cubicTo(c.x + s * .58f, c.y - s * 1.0f, c.x + s * 1.15f, c.y - s * .10f, c.x, c.y + s * .78f)
            close()
        }
        drawPath(p, Brush.verticalGradient(listOf(col.copy(alpha = a), col.copy(alpha = a * .6f)), c.y - s, c.y + s))
        drawCircle(Color.White.copy(alpha = a * .40f), s * .15f, Offset(c.x - s * .34f, c.y - s * .34f))
    }
}

private fun DrawScope.maple(c: Offset, s: Float, rot: Float, col: Color, a: Float) {
    val pts = listOf(0f to .95f, -.14f to .34f, -.55f to .45f, -.44f to .14f, -.95f to .04f,
        -.60f to -.26f, -.85f to -.50f, -.40f to -.45f, -.45f to -.86f, -.15f to -.60f,
        0f to -1.05f, .15f to -.60f, .45f to -.86f, .40f to -.45f, .85f to -.50f,
        .60f to -.26f, .95f to .04f, .44f to .14f, .55f to .45f, .14f to .34f)
    withRotation(degrees = rot, pivot = c) {
        drawPath(poly(c, s, pts), col.copy(alpha = a))
        drawLine(Color(0xFF4E342E).copy(alpha = a), Offset(c.x, c.y + s * .30f), Offset(c.x, c.y + s * 1.15f), s * .09f, StrokeCap.Round)
        listOf(-.7f to -.35f, .7f to -.35f, 0f to -.9f).forEach { (x, y) ->
            drawLine(Color.Black.copy(alpha = a * .18f), Offset(c.x, c.y + s * .2f), Offset(c.x + x * s, c.y + y * s), s * .05f)
        }
    }
}

private fun DrawScope.oakLeaf(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        val p = Path().apply {
            moveTo(c.x, c.y + s)
            cubicTo(c.x - s * .85f, c.y + s * .45f, c.x - s * .35f, c.y + s * .15f, c.x - s * .70f, c.y - s * .10f)
            cubicTo(c.x - s * .30f, c.y - s * .25f, c.x - s * .60f, c.y - s * .60f, c.x - s * .22f, c.y - s * .70f)
            cubicTo(c.x - s * .10f, c.y - s * 1.05f, c.x + s * .10f, c.y - s * 1.05f, c.x + s * .22f, c.y - s * .70f)
            cubicTo(c.x + s * .60f, c.y - s * .60f, c.x + s * .30f, c.y - s * .25f, c.x + s * .70f, c.y - s * .10f)
            cubicTo(c.x + s * .35f, c.y + s * .15f, c.x + s * .85f, c.y + s * .45f, c.x, c.y + s)
            close()
        }
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFF66BB6A).copy(alpha = a), Color(0xFF2E7D32).copy(alpha = a)), c.y - s, c.y + s))
        drawLine(Color(0xFF1B5E20).copy(alpha = a * .7f), Offset(c.x, c.y - s * .8f), Offset(c.x, c.y + s * 1.1f), s * .07f)
    }
}

private fun DrawScope.petal(c: Offset, s: Float, rot: Float, col: Color, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        drawOval(col.copy(alpha = a), Offset(c.x - s * .5f, c.y - s), Size(s, s * 2f))
        drawOval(Color.White.copy(alpha = a * .25f), Offset(c.x - s * .2f, c.y - s * .8f), Size(s * .3f, s * .8f))
    }
}

private fun DrawScope.sparkle(c: Offset, s: Float, a: Float) {
    val col = Color.White.copy(alpha = a.coerceIn(0f, 1f))
    drawPath(poly(c, s, listOf(0f to -1f, .22f to -.22f, 1f to 0f, .22f to .22f, 0f to 1f, -.22f to .22f, -1f to 0f, -.22f to -.22f)), col)
}

private fun DrawScope.star5(c: Offset, r: Float, col: Color, a: Float) {
    val pts = (0 until 10).map { i ->
        val d = dir(-90f + i * 36f); val rr = if (i % 2 == 0) 1f else .45f
        d.x * rr to d.y * rr
    }
    drawPath(poly(c, r, pts), col.copy(alpha = a))
}

private fun DrawScope.firework(c: Offset, r: Float, phase: Float) {
    val k = phase % 1f
    if (k > .85f) return
    val a = (1f - k / .85f)
    val cols = listOf(Color(0xFFFF5252), Color(0xFFFFD54F), Color(0xFF69F0AE), Color(0xFF40C4FF), Color(0xFFE040FB))
    val col = cols[((phase * 7).toInt()) % cols.size]
    for (i in 0 until 16) {
        val d = dir(i * 22.5f)
        val e = Offset(c.x + d.x * r * k, c.y + d.y * r * k)
        val s = Offset(c.x + d.x * r * k * .72f, c.y + d.y * r * k * .72f)
        drawLine(col.copy(alpha = a * .8f), s, e, r * .035f, StrokeCap.Round)
        drawCircle(col.copy(alpha = a), r * .028f, e)
    }
    drawCircle(Color.White.copy(alpha = a * .35f), r * k * .35f, c)
}

private fun DrawScope.confetti(c: Offset, s: Float, rot: Float, v: Int) {
    val cols = listOf(Color(0xFFFF5252), Color(0xFFFFD54F), Color(0xFF69F0AE), Color(0xFF40C4FF), Color(0xFFE040FB))
    withRotation(degrees = rot, pivot = c) { drawRect(cols[v % 5].copy(alpha = .9f), Offset(c.x - s, c.y - s * .45f), Size(s * 2f, s * .9f)) }
}

private fun DrawScope.tree(c: Offset, s: Float, t: Float, a: Float) {
    drawRoundRect(Color(0xFF4E342E).copy(alpha = a), Offset(c.x - s * .10f, c.y - s * .18f), Size(s * .20f, s * .22f), CornerRadius(s * .03f))
    for (i in 0..2) {
        val top = c.y - s * (1.55f - i * .42f)
        val half = s * (.42f + i * .22f)
        val bot = c.y - s * (.55f - i * .40f)
        drawPath(poly(Offset.Zero, 1f, listOf(c.x to top, c.x - half to bot, c.x + half to bot)),
            Brush.verticalGradient(listOf(Color(0xFF2E7D32).copy(alpha = a), Color(0xFF14421A).copy(alpha = a)), top, bot))
    }
    star5(Offset(c.x, c.y - s * 1.62f), s * .17f, Color(0xFFFFD54F), a)
    for (i in 0..7) {
        val on = ((t * 2.2f + i * .7f) % 2.4f) < 1.3f
        val col = listOf(Color(0xFFFF5252), Color(0xFFFFD54F), Color(0xFF40C4FF))[i % 3]
        val px = c.x + sin(i * 2.1f) * s * (.20f + (i % 3) * .18f)
        val py = c.y - s * (.35f + (i % 4) * .30f)
        if (on) drawCircle(col.copy(alpha = a * .3f), s * .10f, Offset(px, py))
        drawCircle(col.copy(alpha = a), s * .045f, Offset(px, py))
    }
}

private fun DrawScope.bethlehemStar(c: Offset, r: Float, t: Float) {
    val pulse = .85f + .15f * sin(t * 1.6f)
    drawCircle(Color(0xFFFFF59D).copy(alpha = .18f), r * 2.4f * pulse, c)
    for (i in 0 until 8) {
        val d = dir(i * 45f)
        drawLine(Color(0xFFFFF9C4).copy(alpha = .35f), c, Offset(c.x + d.x * r * 2.2f * pulse, c.y + d.y * r * 2.2f * pulse), r * .07f, StrokeCap.Round)
    }
    drawPath(poly(c, r, listOf(0f to -1.6f, .22f to -.22f, 1.1f to 0f, .22f to .22f, 0f to 1.9f, -.22f to .22f, -1.1f to 0f, -.22f to -.22f)),
        Color(0xFFFFFDE7).copy(alpha = .95f))
}

private fun DrawScope.clock(c: Offset, r: Float, t: Float) {
    drawCircle(Color(0xFFECEFF1).copy(alpha = .92f), r, c)
    drawCircle(Color(0xFF37474F).copy(alpha = .9f), r, c, style = Stroke(r * .09f))
    for (i in 0 until 12) {
        val d = dir(i * 30f - 90f)
        drawLine(Color(0xFF37474F).copy(alpha = .8f), Offset(c.x + d.x * r * .74f, c.y + d.y * r * .74f),
            Offset(c.x + d.x * r * .88f, c.y + d.y * r * .88f), r * .06f, StrokeCap.Round)
    }
    val mA = -90f + (t * 12f) % 360f
    val hA = -95f + sin(t * .3f) * 6f
    val md = dir(mA); val hd = dir(hA)
    drawLine(Color(0xFFB71C1C).copy(alpha = .95f), c, Offset(c.x + md.x * r * .78f, c.y + md.y * r * .78f), r * .06f, StrokeCap.Round)
    drawLine(Color(0xFF263238).copy(alpha = .95f), c, Offset(c.x + hd.x * r * .52f, c.y + hd.y * r * .52f), r * .09f, StrokeCap.Round)
    drawCircle(Color(0xFF263238).copy(alpha = .95f), r * .09f, c)
}

private fun DrawScope.sun(c: Offset, r: Float, t: Float, col: Color) {
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .45f), Color.Transparent), c, r * 3f), r * 3f, c)
    withRotation(degrees = t * 8f, pivot = c) {
        for (i in 0 until 12) {
            val d = dir(i * 30f)
            val p1 = Offset(c.x + d.x * r * 1.25f, c.y + d.y * r * 1.25f)
            val p2 = Offset(c.x + d.x * r * (1.9f + .12f * sin(t * 2f + i)), c.y + d.y * r * (1.9f + .12f * sin(t * 2f + i)))
            drawLine(col.copy(alpha = .75f), p1, p2, r * .16f, StrokeCap.Round)
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFDE7), col), c, r), r, c)
}

private fun DrawScope.sunWheel(c: Offset, r: Float, t: Float) {
    val col = Color(0xFFFFC107)
    drawCircle(col.copy(alpha = .16f), r * 2f, c)
    withRotation(degrees = t * 10f, pivot = c) {
        drawCircle(col.copy(alpha = .85f), r, c, style = Stroke(r * .13f))
        drawCircle(col.copy(alpha = .85f), r * .34f, c, style = Stroke(r * .10f))
        for (i in 0 until 8) {
            val d = dir(i * 45f)
            drawLine(col.copy(alpha = .85f), Offset(c.x + d.x * r * .34f, c.y + d.y * r * .34f),
                Offset(c.x + d.x * r, c.y + d.y * r), r * .10f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.candle(c: Offset, s: Float, t: Float) {
    drawRoundRect(Color(0xFFFFF3E0).copy(alpha = .95f), Offset(c.x - s * .28f, c.y - s * 1.5f), Size(s * .56f, s * 1.5f), CornerRadius(s * .10f))
    drawRoundRect(Color(0xFFE0C9A6).copy(alpha = .6f), Offset(c.x + s * .06f, c.y - s * 1.5f), Size(s * .22f, s * 1.5f), CornerRadius(s * .10f))
    flame(Offset(c.x, c.y - s * 1.55f), s * .55f, t)
}

private fun DrawScope.flame(c: Offset, s: Float, t: Float) {
    val fl = 1f + .16f * sin(t * 9f) + .08f * sin(t * 17f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB300).copy(alpha = .35f), Color.Transparent), c, s * 3.2f), s * 3.2f, c)
    val outer = Path().apply {
        moveTo(c.x, c.y + s * .35f)
        cubicTo(c.x - s * .60f, c.y - s * .20f, c.x - s * .30f, c.y - s * .95f * fl, c.x, c.y - s * 1.65f * fl)
        cubicTo(c.x + s * .30f, c.y - s * .95f * fl, c.x + s * .60f, c.y - s * .20f, c.x, c.y + s * .35f)
        close()
    }
    drawPath(outer, Brush.verticalGradient(listOf(Color(0xFFFF7043).copy(alpha = .95f), Color(0xFFFFC107).copy(alpha = .95f)), c.y - s * 1.6f, c.y + s * .3f))
    val inner = Path().apply {
        moveTo(c.x, c.y + s * .20f)
        cubicTo(c.x - s * .26f, c.y - s * .15f, c.x - s * .14f, c.y - s * .60f * fl, c.x, c.y - s * .95f * fl)
        cubicTo(c.x + s * .14f, c.y - s * .60f * fl, c.x + s * .26f, c.y - s * .15f, c.x, c.y + s * .20f)
        close()
    }
    drawPath(inner, Color(0xFFFFFDE7).copy(alpha = .95f))
}

private fun DrawScope.bonfire(c: Offset, s: Float, t: Float) {
    listOf(-28f, 26f).forEach { ang ->
        withRotation(degrees = ang, pivot = c) {
            drawRoundRect(Color(0xFF5D4037).copy(alpha = .95f), Offset(c.x - s * .85f, c.y - s * .10f), Size(s * 1.7f, s * .22f), CornerRadius(s * .11f))
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF6F00).copy(alpha = .40f), Color.Transparent), Offset(c.x, c.y - s * .5f), s * 2.6f), s * 2.6f, Offset(c.x, c.y - s * .5f))
    flame(Offset(c.x - s * .34f, c.y - s * .05f), s * .60f, t + .5f)
    flame(Offset(c.x + s * .34f, c.y - s * .05f), s * .55f, t + 1.2f)
    flame(Offset(c.x, c.y - s * .10f), s * .95f, t)
}

private fun DrawScope.ember(c: Offset, s: Float, a: Float) {
    drawCircle(Color(0xFFFF7043).copy(alpha = a * .35f), s * 2.6f, c)
    drawCircle(Color(0xFFFFC107).copy(alpha = a), s, c)
}

private fun DrawScope.pancake(c: Offset, s: Float, a: Float) {
    drawOval(Color(0xFFE8A33D).copy(alpha = a), Offset(c.x - s, c.y - s * .45f), Size(s * 2f, s * .9f))
    drawOval(Color(0xFFFFCC80).copy(alpha = a), Offset(c.x - s * .88f, c.y - s * .40f), Size(s * 1.76f, s * .66f))
}

private fun DrawScope.pancakeStack(c: Offset, s: Float, t: Float) {
    for (i in 0..3) drawOval(Color(0xFFE8A33D).copy(alpha = .95f), Offset(c.x - s, c.y - s * .30f - i * s * .26f), Size(s * 2f, s * .55f))
    drawRoundRect(Color(0xFFFFF59D).copy(alpha = .95f), Offset(c.x - s * .22f, c.y - s * 1.30f), Size(s * .44f, s * .26f), CornerRadius(s * .06f))
    for (i in 0..2) {
        val x = c.x - s * .5f + i * s * .5f
        val p = Path().apply {
            moveTo(x, c.y - s * 1.4f)
            cubicTo(x + s * .25f, c.y - s * 1.9f, x - s * .25f, c.y - s * 2.2f, x + s * .1f, c.y - s * 2.7f - sin(t * 2f + i) * s * .2f)
        }
        drawPath(p, Color.White.copy(alpha = .30f), style = Stroke(s * .09f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.tulip(c: Offset, s: Float, t: Float, a: Float) {
    val bend = sin(t * 1.2f) * s * .10f
    drawLine(Color(0xFF2E7D32).copy(alpha = a), Offset(c.x, c.y), Offset(c.x + bend, c.y - s * 1.1f), s * .10f, StrokeCap.Round)
    drawPath(Path().apply {
        moveTo(c.x, c.y - s * .45f)
        cubicTo(c.x - s * .55f, c.y - s * .55f, c.x - s * .60f, c.y - s * .95f, c.x - s * .12f, c.y - s * .80f)
        close()
    }, Color(0xFF388E3C).copy(alpha = a))
    val h = Offset(c.x + bend, c.y - s * 1.1f)
    val p = Path().apply {
        moveTo(h.x - s * .38f, h.y)
        cubicTo(h.x - s * .46f, h.y - s * .70f, h.x - s * .16f, h.y - s * .82f, h.x - s * .12f, h.y - s * .35f)
        cubicTo(h.x - s * .04f, h.y - s * .90f, h.x + s * .04f, h.y - s * .90f, h.x + s * .12f, h.y - s * .35f)
        cubicTo(h.x + s * .16f, h.y - s * .82f, h.x + s * .46f, h.y - s * .70f, h.x + s * .38f, h.y)
        cubicTo(h.x + s * .20f, h.y + s * .28f, h.x - s * .20f, h.y + s * .28f, h.x - s * .38f, h.y)
        close()
    }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFF06292).copy(alpha = a), Color(0xFFAD1457).copy(alpha = a)), h.y - s, h.y + s * .3f))
}

private fun DrawScope.clover(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        drawLine(Color(0xFF2E7D32).copy(alpha = a), Offset(c.x, c.y + s * .2f), Offset(c.x, c.y + s * 1.3f), s * .12f, StrokeCap.Round)
        listOf(-90f, 30f, 150f).forEach { ang ->
            val d = dir(ang)
            heart(Offset(c.x + d.x * s * .58f, c.y + d.y * s * .58f), s * .48f, Color(0xFF43A047), a, ang + 90f)
        }
    }
}

private fun DrawScope.smiley(c: Offset, s: Float, t: Float, a: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF176), Color(0xFFFBC02D)), c, s), s, c)
    val blink = if ((t * .8f) % 3f < .12f) .12f else 1f
    listOf(-.34f, .34f).forEach { dx ->
        drawOval(Color(0xFF4E342E).copy(alpha = a), Offset(c.x + dx * s - s * .11f, c.y - s * .30f - s * .16f * blink), Size(s * .22f, s * .32f * blink))
    }
    drawArc(Color(0xFF4E342E).copy(alpha = a), 20f, 140f, false,
        topLeft = Offset(c.x - s * .52f, c.y - s * .30f), size = Size(s * 1.04f, s * .82f), style = Stroke(s * .14f, cap = StrokeCap.Round))
}

private fun DrawScope.book(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        fun page(sign: Float) = Path().apply {
            moveTo(c.x, c.y - s * .52f)
            cubicTo(c.x + sign * s * .55f, c.y - s * .78f, c.x + sign * s * 1.0f, c.y - s * .60f, c.x + sign * s * 1.15f, c.y - s * .42f)
            lineTo(c.x + sign * s * 1.15f, c.y + s * .48f)
            cubicTo(c.x + sign * s * 1.0f, c.y + s * .30f, c.x + sign * s * .55f, c.y + s * .42f, c.x, c.y + s * .58f)
            close()
        }
        drawPath(poly(c, s, listOf(-1.25f to -.45f, 1.25f to -.45f, 1.25f to .68f, -1.25f to .68f)), Color(0xFF1565C0).copy(alpha = a))
        drawPath(page(-1f), Color(0xFFFDF6E3).copy(alpha = a))
        drawPath(page(1f), Color(0xFFF5EEDC).copy(alpha = a))
        for (i in 1..3) {
            val y = c.y - s * .22f + i * s * .22f
            drawLine(Color(0xFF9E9E9E).copy(alpha = a * .8f), Offset(c.x - s * 1.0f, y), Offset(c.x - s * .18f, y), s * .05f)
            drawLine(Color(0xFF9E9E9E).copy(alpha = a * .8f), Offset(c.x + s * .18f, y), Offset(c.x + s * 1.0f, y), s * .05f)
        }
        drawLine(Color(0xFF0D47A1).copy(alpha = a), Offset(c.x, c.y - s * .52f), Offset(c.x, c.y + s * .58f), s * .10f)
    }
}

private fun DrawScope.bell(c: Offset, s: Float, swing: Float, t: Float, a: Float) {
    withRotation(degrees = swing, pivot = Offset(c.x, c.y - s)) {
        val p = Path().apply {
            moveTo(c.x - s * .70f, c.y + s * .45f)
            cubicTo(c.x - s * .62f, c.y - s * .30f, c.x - s * .34f, c.y - s * .70f, c.x - s * .16f, c.y - s * .92f)
            cubicTo(c.x - s * .06f, c.y - s * 1.10f, c.x + s * .06f, c.y - s * 1.10f, c.x + s * .16f, c.y - s * .92f)
            cubicTo(c.x + s * .34f, c.y - s * .70f, c.x + s * .62f, c.y - s * .30f, c.x + s * .70f, c.y + s * .45f)
            close()
        }
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFF9A825)), c.y - s, c.y + s * .5f))
        drawOval(Color(0xFFFFCA28).copy(alpha = a), Offset(c.x - s * .78f, c.y + s * .32f), Size(s * 1.56f, s * .30f))
        drawCircle(Color(0xFF8D6E63).copy(alpha = a), s * .17f, Offset(c.x, c.y + s * .66f))
        drawCircle(Color(0xFFFFF8E1).copy(alpha = a), s * .13f, Offset(c.x, c.y - s * 1.06f))
    }
    val k = (t * 1.5f) % 1f
    for (i in 1..2) {
        drawArc(Color(0xFFFFF8E1).copy(alpha = a * (1f - k) * .5f), -40f, 80f, false,
            topLeft = Offset(c.x + s * (.8f + i * .3f + k), c.y - s * .6f), size = Size(s * .8f, s * 1.2f), style = Stroke(s * .07f))
    }
}

private fun DrawScope.pencil(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        drawRect(Color(0xFFFBC02D).copy(alpha = a), Offset(c.x - s * .18f, c.y - s * .70f), Size(s * .36f, s * 1.25f))
        drawPath(poly(c, s, listOf(-.18f to .55f, .18f to .55f, 0f to .95f)), Color(0xFFFFCC80).copy(alpha = a))
        drawPath(poly(c, s, listOf(-.07f to .78f, .07f to .78f, 0f to .95f)), Color(0xFF37474F).copy(alpha = a))
        drawRect(Color(0xFFEF9A9A).copy(alpha = a), Offset(c.x - s * .18f, c.y - s * .90f), Size(s * .36f, s * .20f))
    }
}

private fun DrawScope.apple(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        val p = Path().apply {
            moveTo(c.x, c.y - s * .55f)
            cubicTo(c.x - s * 1.05f, c.y - s * .95f, c.x - s * 1.15f, c.y + s * .70f, c.x, c.y + s * .95f)
            cubicTo(c.x + s * 1.15f, c.y + s * .70f, c.x + s * 1.05f, c.y - s * .95f, c.x, c.y - s * .55f)
            close()
        }
        drawPath(p, Brush.radialGradient(listOf(Color(0xFFEF5350), Color(0xFFB71C1C)), Offset(c.x - s * .3f, c.y - s * .3f), s * 1.6f))
        drawLine(Color(0xFF5D4037).copy(alpha = a), Offset(c.x, c.y - s * .55f), Offset(c.x + s * .10f, c.y - s * 1.05f), s * .12f, StrokeCap.Round)
        drawOval(Color(0xFF43A047).copy(alpha = a), Offset(c.x + s * .10f, c.y - s * 1.05f), Size(s * .55f, s * .30f))
        drawCircle(Color.White.copy(alpha = a * .35f), s * .16f, Offset(c.x - s * .38f, c.y - s * .28f))
    }
}

private fun DrawScope.nut(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        drawOval(Brush.radialGradient(listOf(Color(0xFFA1887F), Color(0xFF5D4037)), c, s * 1.3f), Offset(c.x - s * .8f, c.y - s), Size(s * 1.6f, s * 2f))
        drawLine(Color(0xFF3E2723).copy(alpha = a * .8f), Offset(c.x, c.y - s * .9f), Offset(c.x, c.y + s * .9f), s * .09f)
        drawOval(Color(0xFF8D6E63).copy(alpha = a), Offset(c.x - s * .55f, c.y - s * 1.15f), Size(s * 1.1f, s * .45f))
    }
}

private fun DrawScope.egg(c: Offset, s: Float, v: Int, rot: Float, a: Float) {
    val cols = listOf(Color(0xFFEF5350), Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFAB47BC), Color(0xFFFFCA28))
    val col = cols[v % 5]
    withRotation(degrees = rot, pivot = c) {
        val p = Path().apply {
            moveTo(c.x, c.y - s * 1.25f)
            cubicTo(c.x + s * .95f, c.y - s * .70f, c.x + s * .90f, c.y + s * 1.05f, c.x, c.y + s * 1.05f)
            cubicTo(c.x - s * .90f, c.y + s * 1.05f, c.x - s * .95f, c.y - s * .70f, c.x, c.y - s * 1.25f)
            close()
        }
        drawPath(p, Brush.verticalGradient(listOf(col.copy(alpha = a), col.copy(alpha = a * .65f)), c.y - s, c.y + s))
        withClip(path = p) {
            when (v % 4) {
                0 -> for (i in -2..2) drawLine(Color.White.copy(alpha = a * .85f),
                    Offset(c.x - s, c.y + i * s * .42f), Offset(c.x + s, c.y + i * s * .42f + s * .18f), s * .12f)
                1 -> for (i in -3..3) for (j in -2..2) drawCircle(Color.White.copy(alpha = a * .8f), s * .11f,
                    Offset(c.x + j * s * .42f + (if (i % 2 == 0) 0f else s * .21f), c.y + i * s * .34f))
                2 -> {
                    val zz = Path().apply {
                        moveTo(c.x - s, c.y - s * .1f)
                        for (i in 0..6) lineTo(c.x - s + i * s * .34f, c.y + (if (i % 2 == 0) -.1f else .28f) * s)
                    }
                    drawPath(zz, Color.White.copy(alpha = a * .85f), style = Stroke(s * .12f))
                }
                else -> for (i in -2..2) drawLine(Color(0xFFFFF59D).copy(alpha = a * .9f),
                    Offset(c.x + i * s * .38f, c.y - s * 1.3f), Offset(c.x + i * s * .38f, c.y + s * 1.1f), s * .13f)
            }
        }
        drawCircle(Color.White.copy(alpha = a * .35f), s * .16f, Offset(c.x - s * .32f, c.y - s * .55f))
    }
}

private fun DrawScope.kulich(c: Offset, s: Float, a: Float) {
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD7A86E), Color(0xFF8D6E63)), c.y - s, c.y + s),
        Offset(c.x - s * .75f, c.y - s * 1.25f), Size(s * 1.5f, s * 1.25f), CornerRadius(s * .12f))
    drawOval(Color(0xFFFFFDF7).copy(alpha = a), Offset(c.x - s * .82f, c.y - s * 1.62f), Size(s * 1.64f, s * .70f))
    for (i in 0..4) drawCircle(Color(0xFFFFFDF7).copy(alpha = a), s * .13f, Offset(c.x - s * .6f + i * s * .30f, c.y - s * 1.20f))
    val sp = listOf(Color(0xFFEF5350), Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFFFCA28))
    for (i in 0..9) drawCircle(sp[i % 4].copy(alpha = a), s * .055f,
        Offset(c.x - s * .65f + (i * s * .17f) % (s * 1.3f), c.y - s * 1.50f + (i % 3) * s * .12f))
}

private fun DrawScope.sprout(c: Offset, s: Float, a: Float) {
    drawLine(Color(0xFF43A047).copy(alpha = a), Offset(c.x, c.y), Offset(c.x, c.y - s), s * .10f, StrokeCap.Round)
    drawOval(Color(0xFF66BB6A).copy(alpha = a), Offset(c.x - s * .70f, c.y - s * 1.05f), Size(s * .70f, s * .34f))
    drawOval(Color(0xFF66BB6A).copy(alpha = a), Offset(c.x, c.y - s * 1.25f), Size(s * .70f, s * .34f))
}

private fun DrawScope.hex(c: Offset, r: Float, col: Color, a: Float) {
    val path = Path().apply {
        for (i in 0 until 6) {
            val d = dir(i * 60f - 30f)
            val px = c.x + d.x * r; val py = c.y + d.y * r
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    drawPath(path, col.copy(alpha = a))
    drawPath(path, Color(0xFFFF8F00).copy(alpha = (a + .18f).coerceAtMost(1f)), style = Stroke(r * .09f))
}

private fun DrawScope.bee(c: Offset, s: Float, wing: Float, a: Float) {
    val fl = .35f + .65f * abs(sin(wing))
    drawOval(Color.White.copy(alpha = a * .55f), Offset(c.x - s * .30f, c.y - s * .95f * fl), Size(s * .70f, s * .95f * fl))
    drawOval(Color.White.copy(alpha = a * .55f), Offset(c.x - s * .05f, c.y - s * .95f * fl), Size(s * .70f, s * .95f * fl))
    drawOval(Color(0xFFFBC02D).copy(alpha = a), Offset(c.x - s * .85f, c.y - s * .48f), Size(s * 1.7f, s * .96f))
    for (i in 0..2) drawRect(Color(0xFF3E2723).copy(alpha = a),
        Offset(c.x - s * .35f + i * s * .42f, c.y - s * .46f), Size(s * .18f, s * .92f))
    drawCircle(Color(0xFF3E2723).copy(alpha = a), s * .34f, Offset(c.x - s * .92f, c.y))
}

private fun DrawScope.honeyDrop(c: Offset, s: Float, a: Float, col: Color = Color(0xFFFFB300)) {
    val p = Path().apply {
        moveTo(c.x, c.y - s * 1.3f)
        cubicTo(c.x + s * .95f, c.y - s * .10f, c.x + s * .70f, c.y + s, c.x, c.y + s)
        cubicTo(c.x - s * .70f, c.y + s, c.x - s * .95f, c.y - s * .10f, c.x, c.y - s * 1.3f)
        close()
    }
    drawPath(p, col.copy(alpha = a))
    drawCircle(Color.White.copy(alpha = a * .45f), s * .16f, Offset(c.x - s * .25f, c.y + s * .25f))
}

private fun DrawScope.wheat(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        drawLine(Color(0xFFC8A415).copy(alpha = a), Offset(c.x, c.y), Offset(c.x, c.y - s * 1.6f), s * .07f, StrokeCap.Round)
        for (i in 0..5) {
            val y = c.y - s * (.45f + i * .24f)
            listOf(-1f, 1f).forEach { sg ->
                withRotation(degrees = sg * 32f, pivot = Offset(c.x, y)) {
                    drawOval(Color(0xFFE3B93C).copy(alpha = a), Offset(c.x, y - s * .10f), Size(s * .42f, s * .19f))
                }
            }
        }
    }
}

private fun DrawScope.paw(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        val col = Color(0xFF4E342E).copy(alpha = a)
        drawOval(col, Offset(c.x - s * .62f, c.y - s * .18f), Size(s * 1.24f, s * 1.0f))
        for (i in 0..3) {
            val d = dir(-140f + i * 33f)
            drawOval(col, Offset(c.x + d.x * s * .95f - s * .22f, c.y + d.y * s * .95f - s * .26f), Size(s * .44f, s * .52f))
        }
    }
}

// Старший футарк: каждая руна — набор ломаных линий в квадрате примерно -1..1
private val RUNES: List<List<List<Pair<Float, Float>>>> = listOf(
    /* ᚠ */ listOf(listOf(0f to -1f, 0f to 1f), listOf(0f to -.45f, .55f to -.95f), listOf(0f to .05f, .55f to -.45f)),
    /* ᚢ */ listOf(listOf(-.5f to 1f, -.5f to -1f, .5f to -.4f, .5f to 1f)),
    /* ᚦ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -.55f, .5f to 0f, -.4f to .55f)),
    /* ᚨ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -.9f, .5f to -.4f), listOf(-.4f to -.2f, .5f to .3f)),
    /* ᚱ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -1f, .5f to -.5f, -.4f to 0f, .5f to 1f)),
    /* ᚲ */ listOf(listOf(.5f to -.7f, -.4f to 0f, .5f to .7f)),
    /* ᚷ */ listOf(listOf(-.5f to -1f, .5f to 1f), listOf(.5f to -1f, -.5f to 1f)),
    /* ᚹ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -1f, .5f to -.5f, -.4f to 0f)),
    /* ᚺ */ listOf(listOf(-.5f to -1f, -.5f to 1f), listOf(.5f to -1f, .5f to 1f), listOf(-.5f to -.3f, .5f to .3f)),
    /* ᚾ */ listOf(listOf(0f to -1f, 0f to 1f), listOf(-.5f to -.4f, .5f to .4f)),
    /* ᛁ */ listOf(listOf(0f to -1f, 0f to 1f)),
    /* ᛃ */ listOf(listOf(.5f to -.9f, -.1f to -.45f, .5f to 0f), listOf(-.5f to 0f, .1f to .45f, -.5f to .9f)),
    /* ᛇ */ listOf(listOf(0f to -1f, 0f to 1f), listOf(0f to -1f, .45f to -.55f), listOf(0f to 1f, -.45f to .55f)),
    /* ᛈ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -1f, .5f to -.6f, .5f to .6f, -.4f to 1f)),
    /* ᛉ */ listOf(listOf(0f to -.2f, 0f to 1f), listOf(-.55f to -1f, 0f to -.2f, .55f to -1f)),
    /* ᛊ */ listOf(listOf(.4f to -1f, -.4f to -.3f, .4f to .3f, -.4f to 1f)),
    /* ᛏ */ listOf(listOf(0f to -1f, 0f to 1f), listOf(-.5f to -.4f, 0f to -1f, .5f to -.4f)),
    /* ᛒ */ listOf(listOf(-.4f to -1f, -.4f to 1f), listOf(-.4f to -1f, .4f to -.5f, -.4f to 0f, .4f to .5f, -.4f to 1f)),
    /* ᛖ */ listOf(listOf(-.5f to -1f, -.5f to 1f), listOf(.5f to -1f, .5f to 1f), listOf(-.5f to -1f, 0f to -.3f, .5f to -1f)),
    /* ᛗ */ listOf(listOf(-.5f to -1f, -.5f to 1f), listOf(.5f to -1f, .5f to 1f), listOf(-.5f to -1f, .5f to 0f), listOf(.5f to -1f, -.5f to 0f)),
    /* ᛚ */ listOf(listOf(-.3f to 1f, -.3f to -1f, .4f to -.5f)),
    /* ᛜ */ listOf(listOf(0f to -.85f, .5f to 0f, 0f to .85f, -.5f to 0f, 0f to -.85f)),
    /* ᛞ */ listOf(listOf(-.5f to -1f, -.5f to 1f, .5f to -1f, .5f to 1f, -.5f to -1f)),
    /* ᛟ */ listOf(listOf(0f to -1f, .5f to -.4f, 0f to .2f, -.5f to -.4f, 0f to -1f), listOf(-.5f to .9f, 0f to .2f, .5f to .9f))
)

/** Номер руны для частицы: у каждой частицы своя, поэтому руны на экране разные. */
private fun runeOf(p: P) = (p.ph * 977f).toInt() % RUNES.size

private fun DrawScope.rune(c: Offset, s: Float, v: Int, a: Float) {
    val col = Color(0xFFD7CCC8).copy(alpha = a.coerceIn(0f, 1f))
    for (stroke in RUNES[((v % RUNES.size) + RUNES.size) % RUNES.size]) {
        val path = Path()
        stroke.forEachIndexed { i, (x, y) ->
            val px = c.x + x * s; val py = c.y + y * s
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, col, style = Stroke(s * .13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.bolt(c: Offset, s: Float, a: Float) {
    val pts = listOf(-.25f to -1.4f, .45f to -.25f, .05f to -.20f, .55f to 1.4f, -.35f to .05f, .05f to .0f)
    drawPath(poly(c, s, pts), Color(0xFFFFF176).copy(alpha = a * .35f))
    drawPath(poly(c, s * .82f, pts), Color(0xFFFFEE58).copy(alpha = a))
}

private fun DrawScope.cloud(c: Offset, s: Float) {
    val col = Color(0xFF546E7A).copy(alpha = .45f)
    drawCircle(col, s * .55f, Offset(c.x - s * .5f, c.y))
    drawCircle(col, s * .72f, c)
    drawCircle(col, s * .52f, Offset(c.x + s * .55f, c.y + s * .05f))
    drawRoundRect(col, Offset(c.x - s, c.y), Size(s * 2f, s * .5f), CornerRadius(s * .25f))
}

private fun DrawScope.cosmonaut(c: Offset, s: Float, t: Float) {
    val orange = Color(0xFFFF6D00); val dark = Color(0xFFE65100); val white = Color(0xFFF5F5F5)
    fun pt(x: Float, y: Float) = Offset(c.x + x * s, c.y + y * s)
    withRotation(degrees = sin(t * .45f) * 9f, pivot = c) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE0B2).copy(alpha = .25f), Color.Transparent), c, s * 3f), s * 3f, c)
        // ноги и ботинки
        drawLine(dark, pt(-.28f, .95f), pt(-.40f, 1.85f), s * .42f, StrokeCap.Round)
        drawLine(dark, pt(.28f, .95f), pt(.42f, 1.80f), s * .42f, StrokeCap.Round)
        drawRoundRect(Color(0xFF37474F), pt(-.62f, 1.78f), Size(s * .46f, s * .26f), CornerRadius(s * .12f))
        drawRoundRect(Color(0xFF37474F), pt(.20f, 1.73f), Size(s * .46f, s * .26f), CornerRadius(s * .12f))
        // левая рука вниз
        drawLine(orange, pt(-.50f, -.15f), pt(-.88f, .75f), s * .36f, StrokeCap.Round)
        drawCircle(white, s * .20f, pt(-.90f, .80f))
        // торс и панель на груди
        drawRoundRect(orange, pt(-.55f, -.50f), Size(s * 1.10f, s * 1.55f), CornerRadius(s * .32f))
        drawRoundRect(white.copy(alpha = .9f), pt(-.28f, -.12f), Size(s * .56f, s * .36f), CornerRadius(s * .06f))
        drawCircle(Color(0xFFE53935), s * .07f, pt(-.12f, .06f))
        drawCircle(Color(0xFF43A047), s * .07f, pt(.12f, .06f))
        // правая рука машет
        val d = dir(-62f + 16f * sin(t * 4f))
        val shoulder = pt(.50f, -.15f)
        val hand = Offset(shoulder.x + d.x * s, shoulder.y + d.y * s)
        drawLine(orange, shoulder, hand, s * .36f, StrokeCap.Round)
        drawCircle(white, s * .20f, hand)
        // шея, шлем, стекло и красная полоса со звездой
        drawOval(Color(0xFFB0BEC5), pt(-.36f, -.62f), Size(s * .72f, s * .22f))
        drawCircle(white, s * .66f, pt(0f, -1.18f))
        drawCircle(Color(0xFFB0BEC5), s * .66f, pt(0f, -1.18f), style = Stroke(s * .05f))
        drawOval(Brush.verticalGradient(listOf(Color(0xFF1A237E), Color(0xFF3949AB)), pt(0f, -1.45f).y, pt(0f, -.83f).y),
            pt(-.44f, -1.45f), Size(s * .88f, s * .62f))
        drawOval(Color.White.copy(alpha = .35f), pt(-.30f, -1.38f), Size(s * .30f, s * .14f))
        drawRoundRect(Color(0xFFD32F2F), pt(-.42f, -.80f), Size(s * .84f, s * .20f), CornerRadius(s * .05f))
        star5(pt(0f, -.70f), s * .08f, Color.White, 1f)
    }
}

private fun DrawScope.rocket(c: Offset, s: Float, t: Float, a: Float) {
    drawPath(poly(c, s, listOf(0f to -1.5f, .40f to -.55f, -.40f to -.55f)), Color(0xFFE53935).copy(alpha = a))
    drawRoundRect(Color(0xFFECEFF1).copy(alpha = a), Offset(c.x - s * .40f, c.y - s * .60f), Size(s * .80f, s * 1.5f), CornerRadius(s * .18f))
    drawPath(poly(c, s, listOf(-.40f to .35f, -.85f to 1.0f, -.40f to .90f)), Color(0xFFE53935).copy(alpha = a))
    drawPath(poly(c, s, listOf(.40f to .35f, .85f to 1.0f, .40f to .90f)), Color(0xFFE53935).copy(alpha = a))
    drawCircle(Color(0xFF42A5F5).copy(alpha = a), s * .22f, Offset(c.x, c.y - s * .15f))
    val fl = 1f + .35f * sin(t * 22f)
    drawPath(poly(c, s, listOf(-.26f to .90f, .26f to .90f, 0f to (1.5f * fl))), Color(0xFFFFA726).copy(alpha = a))
    drawPath(poly(c, s, listOf(-.13f to .90f, .13f to .90f, 0f to (1.2f * fl))), Color(0xFFFFF176).copy(alpha = a))
}

private fun DrawScope.globe(c: Offset, r: Float, t: Float) {
    drawCircle(Color(0xFF64B5F6).copy(alpha = .20f), r * 1.22f, c)
    val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
    drawPath(circle, Brush.radialGradient(listOf(Color(0xFF1E88E5), Color(0xFF0D47A1)), Offset(c.x - r * .3f, c.y - r * .3f), r * 1.6f))
    withClip(path = circle) {
        val shift = ((t * .06f) % 1f) * r * 2.4f
        val blobs = listOf(
            listOf(-.55f to -.30f, -.20f to -.48f, .06f to -.20f, -.10f to .12f, -.38f to .16f, -.58f to -.05f),
            listOf(.16f to -.42f, .52f to -.30f, .62f to .02f, .30f to .22f, .10f to .0f),
            listOf(-.22f to .32f, .10f to .36f, .0f to .68f, -.26f to .56f)
        )
        for (rep in -1..1) blobs.forEach { b ->
            val pts = b.map { (x, y) -> (c.x + x * r + shift + rep * r * 2.4f) to (c.y + y * r) }
            drawPath(Path().apply {
                pts.forEachIndexed { i, (X, Y) -> if (i == 0) moveTo(X, Y) else lineTo(X, Y) }; close()
            }, Color(0xFF43A047).copy(alpha = .92f))
        }
    }
    drawCircle(Color(0xFFBBDEFB).copy(alpha = .35f), r, c, style = Stroke(r * .05f))
}

private fun DrawScope.flag(c: Offset, s: Float, t: Float, a: Float) {
    drawLine(Color(0xFF8D6E63).copy(alpha = a), Offset(c.x - s, c.y - s * 1.1f), Offset(c.x - s, c.y + s * 1.2f), s * .10f, StrokeCap.Round)
    val p = Path().apply {
        moveTo(c.x - s, c.y - s * 1.05f)
        for (i in 0..10) { val f = i / 10f; lineTo(c.x - s + f * s * 2f, c.y - s * 1.05f + sin(t * 4f + f * 6f) * s * .16f) }
        for (i in 10 downTo 0) { val f = i / 10f; lineTo(c.x - s + f * s * 2f, c.y - s * .15f + sin(t * 4f + f * 6f) * s * .16f) }
        close()
    }
    drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFE53935).copy(alpha = a), Color(0xFFB71C1C).copy(alpha = a)), c.x - s, c.x + s))
}

private fun DrawScope.hammerSickle(c: Offset, s: Float, a: Float) {
    val col = Color(0xFFFFD54F).copy(alpha = a)
    drawArc(col, 300f, 200f, false, topLeft = Offset(c.x - s * .9f, c.y - s * .95f),
        size = Size(s * 1.6f, s * 1.6f), style = Stroke(s * .17f, cap = StrokeCap.Round))
    drawLine(col, Offset(c.x + s * .48f, c.y + s * .40f), Offset(c.x + s * .95f, c.y + s * 1.0f), s * .17f, StrokeCap.Round)
    withRotation(degrees = -38f, pivot = c) {
        drawLine(col, Offset(c.x - s * .1f, c.y - s * .2f), Offset(c.x + s * .55f, c.y + s * 1.05f), s * .16f, StrokeCap.Round)
        drawRoundRect(col, Offset(c.x - s * .75f, c.y - s * .60f), Size(s * 1.0f, s * .40f), CornerRadius(s * .07f))
    }
}

private fun DrawScope.georgiev(y: Float, w: Float, u: Float, t: Float, a: Float) {
    val band = u * .10f
    for (i in 0..4) {
        val col = if (i % 2 == 0) Color(0xFFE65100) else Color(0xFF212121)
        val p = Path().apply {
            for (k in 0..24) {
                val f = k / 24f
                val X = f * w
                val Y = y + sin(t * 1.6f + f * 5f) * u * .05f + (i - 2) * band * .55f
                if (k == 0) moveTo(X, Y) else lineTo(X, Y)
            }
        }
        drawPath(p, col.copy(alpha = a), style = Stroke(band * .55f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.carnation(c: Offset, s: Float, a: Float) {
    drawLine(Color(0xFF2E7D32).copy(alpha = a), Offset(c.x, c.y + s * .2f), Offset(c.x, c.y + s * 1.4f), s * .10f, StrokeCap.Round)
    for (i in 0..6) {
        val d = dir(i * 51f)
        drawCircle(Color(0xFFD32F2F).copy(alpha = a), s * .34f, Offset(c.x + d.x * s * .40f, c.y + d.y * s * .40f))
    }
    drawCircle(Color(0xFFB71C1C).copy(alpha = a), s * .34f, c)
}

private fun DrawScope.redRibbon(c: Offset, s: Float, a: Float) {
    val p = Path().apply {
        moveTo(c.x - s * .40f, c.y + s * 1.05f)
        cubicTo(c.x - s * .16f, c.y + s * .34f, c.x + s * .38f, c.y + s * .10f, c.x + s * .30f, c.y - s * .46f)
        cubicTo(c.x + s * .24f, c.y - s * 1.0f, c.x - s * .24f, c.y - s * 1.0f, c.x - s * .30f, c.y - s * .46f)
        cubicTo(c.x - s * .38f, c.y + s * .10f, c.x + s * .16f, c.y + s * .34f, c.x + s * .40f, c.y + s * 1.05f)
    }
    drawPath(p, Color(0xFF7F0000).copy(alpha = a * .5f), style = Stroke(s * .30f, cap = StrokeCap.Round))
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFEF5350), Color(0xFFC62828)), c.y - s, c.y + s),
        style = Stroke(s * .24f, cap = StrokeCap.Round))
}

private fun DrawScope.medCross(c: Offset, s: Float, col: Color, a: Float) {
    drawRoundRect(col.copy(alpha = a), Offset(c.x - s * .22f, c.y - s), Size(s * .44f, s * 2f), CornerRadius(s * .10f))
    drawRoundRect(col.copy(alpha = a), Offset(c.x - s, c.y - s * .22f), Size(s * 2f, s * .44f), CornerRadius(s * .10f))
}

private fun DrawScope.ecg(y: Float, w: Float, u: Float, t: Float) {
    val p = Path()
    val shift = (t * .35f) % 1f
    for (i in 0..120) {
        val f = i / 120f
        val X = f * w
        val k = (f + shift) % .34f
        val spike = when {
            k < .04f -> -u * .02f
            k < .07f -> u * .03f
            k < .10f -> -u * .16f
            k < .13f -> u * .07f
            else -> 0f
        }
        if (i == 0) p.moveTo(X, y + spike) else p.lineTo(X, y + spike)
    }
    drawPath(p, Color(0xFF69F0AE).copy(alpha = .75f), style = Stroke(u * .010f, cap = StrokeCap.Round))
}

private fun DrawScope.pumpkin(c: Offset, s: Float, t: Float, a: Float) {
    val glow = .55f + .25f * sin(t * 3f)
    drawCircle(Color(0xFFFFB300).copy(alpha = .18f * glow), s * 2.2f, c)
    drawRoundRect(Color(0xFF33691E).copy(alpha = a), Offset(c.x - s * .10f, c.y - s * 1.15f), Size(s * .20f, s * .35f), CornerRadius(s * .06f))
    for (i in -2..2) {
        val rw = s * (1.05f - abs(i) * .16f)
        drawOval(Brush.verticalGradient(listOf(Color(0xFFFF9800), Color(0xFFE65100)), c.y - s, c.y + s),
            Offset(c.x + i * s * .32f - rw * .5f, c.y - s * .88f), Size(rw, s * 1.76f))
    }
    val dark = Color(0xFF3E2723).copy(alpha = a)
    drawPath(poly(Offset(c.x - s * .38f, c.y - s * .22f), s * .26f, listOf(0f to -.6f, .6f to .5f, -.6f to .5f)), dark)
    drawPath(poly(Offset(c.x + s * .38f, c.y - s * .22f), s * .26f, listOf(0f to -.6f, .6f to .5f, -.6f to .5f)), dark)
    drawPath(poly(Offset(c.x, c.y + s * .34f), s, listOf(-.55f to -.10f, -.30f to .18f, -.10f to -.05f, .10f to .18f, .30f to -.05f, .55f to .10f, .40f to .35f, -.40f to .35f)), dark)
}

private fun DrawScope.bat(c: Offset, s: Float, wing: Float, a: Float) {
    val fl = .45f + .55f * abs(sin(wing))
    val col = Color(0xFF1A1A1A).copy(alpha = a)
    listOf(-1f, 1f).forEach { sg ->
        val p = Path().apply {
            moveTo(c.x, c.y)
            cubicTo(c.x + sg * s * .70f, c.y - s * .80f * fl, c.x + sg * s * 1.5f, c.y - s * .50f * fl, c.x + sg * s * 1.75f, c.y + s * .10f)
            cubicTo(c.x + sg * s * 1.35f, c.y + s * .05f, c.x + sg * s * 1.20f, c.y + s * .40f, c.x + sg * s * .95f, c.y + s * .22f)
            cubicTo(c.x + sg * s * .70f, c.y + s * .45f, c.x + sg * s * .45f, c.y + s * .25f, c.x, c.y + s * .35f)
            close()
        }
        drawPath(p, col)
    }
    drawOval(col, Offset(c.x - s * .22f, c.y - s * .30f), Size(s * .44f, s * .80f))
}

private fun DrawScope.ghost(c: Offset, s: Float, t: Float, a: Float) {
    val p = Path().apply {
        moveTo(c.x - s * .80f, c.y + s * .70f)
        cubicTo(c.x - s * .95f, c.y - s * .80f, c.x + s * .95f, c.y - s * .80f, c.x + s * .80f, c.y + s * .70f)
        for (i in 0..3) {
            val x0 = c.x + s * .80f - i * s * .40f
            cubicTo(x0 - s * .10f, c.y + s * (.95f + .12f * sin(t * 3f + i)), x0 - s * .30f, c.y + s * .45f, x0 - s * .40f, c.y + s * .70f)
        }
        close()
    }
    drawPath(p, Color.White.copy(alpha = a * .82f))
    drawCircle(Color(0xFF37474F).copy(alpha = a), s * .13f, Offset(c.x - s * .26f, c.y - s * .18f))
    drawCircle(Color(0xFF37474F).copy(alpha = a), s * .13f, Offset(c.x + s * .26f, c.y - s * .18f))
}

private fun DrawScope.crescent(c: Offset, r: Float) {
    val p = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
    drawPath(p, Color(0xFFFFF9C4).copy(alpha = .85f))
    drawCircle(Color(0xFF3E1A6E).copy(alpha = .92f), r * .92f, Offset(c.x + r * .42f, c.y - r * .18f))
}

private fun DrawScope.waves(y: Float, w: Float, u: Float, t: Float) {
    for (l in 0..2) {
        val p = Path().apply {
            for (i in 0..40) {
                val f = i / 40f
                val Y = y + l * u * .035f + sin(t * 2f + f * 8f + l) * u * .014f
                if (i == 0) moveTo(f * w, Y) else lineTo(f * w, Y)
            }
        }
        drawPath(p, Color(0xFF4FC3F7).copy(alpha = .35f - l * .08f), style = Stroke(u * .012f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.wreath(c: Offset, s: Float, a: Float) {
    drawCircle(Color(0xFF2E7D32).copy(alpha = a), s, c, style = Stroke(s * .26f))
    for (i in 0 until 8) {
        val d = dir(i * 45f)
        drawCircle(listOf(Color(0xFFF06292), Color(0xFFFFF176), Color.White)[i % 3].copy(alpha = a),
            s * .17f, Offset(c.x + d.x * s, c.y + d.y * s))
    }
}

private fun DrawScope.flower(c: Offset, s: Float, rot: Float, a: Float) {
    withRotation(degrees = rot, pivot = c) {
        for (i in 0 until 6) {
            val d = dir(i * 60f)
            drawOval(Color.White.copy(alpha = a), Offset(c.x + d.x * s * .60f - s * .30f, c.y + d.y * s * .60f - s * .30f), Size(s * .60f, s * .60f))
        }
        drawCircle(Color(0xFFFFC107).copy(alpha = a), s * .30f, c)
    }
}

private fun DrawScope.house(c: Offset, s: Float, a: Float) {
    drawRect(Color(0xFF8D6E63).copy(alpha = a), Offset(c.x - s * .70f, c.y - s * .70f), Size(s * 1.4f, s * .70f))
    drawPath(poly(c, s, listOf(-.90f to -.70f, .90f to -.70f, 0f to -1.40f)), Color(0xFFC62828).copy(alpha = a))
    drawRect(Color(0xFFFFF59D).copy(alpha = a), Offset(c.x - s * .45f, c.y - s * .52f), Size(s * .34f, s * .30f))
    drawRect(Color(0xFF5D4037).copy(alpha = a), Offset(c.x + s * .12f, c.y - s * .45f), Size(s * .32f, s * .45f))
}

private fun DrawScope.veil(y: Float, w: Float, u: Float, t: Float) {
    val p = Path().apply {
        moveTo(0f, y - u * .10f)
        for (i in 0..30) { val f = i / 30f; lineTo(f * w, y + sin(t * 1.2f + f * 5f) * u * .045f) }
        for (i in 30 downTo 0) { val f = i / 30f; lineTo(f * w, y + u * .16f + sin(t * 1.2f + f * 5f + .6f) * u * .045f) }
        close()
    }
    drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFECEFF1).copy(alpha = .30f), Color(0xFFCFD8DC).copy(alpha = .18f)), 0f, w))
}