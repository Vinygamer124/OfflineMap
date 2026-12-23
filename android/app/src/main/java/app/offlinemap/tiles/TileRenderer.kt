package app.offlinemap.tiles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF

/**
 * Vẽ một ô 512x512 kiểu sáng (màu gần style/apple_style.py). Đơn giản hơn nhiều so với bộ vẽ của app:
 * không có icon, không tránh chồng nhãn giữa hai ô. Bên nhận tự đảo màu khi cần nền tối.
 */
object TileRenderer {
    private const val SIZE = 512

    private class Area(val order: Int, val color: Int)
    private class Line(val order: Int, val color: Int, val width: Float, val casing: Int = 0, val minZ: Int = 0, val dash: Boolean = false)

    private fun area(t: String): Area? = when {
        t.startsWith("natural-coastline") -> Area(0, 0xFF9BD3F5.toInt())
        t.startsWith("natural-land") || t.startsWith("place-islet") -> Area(1, 0xFFF5F4EF.toInt())
        t.startsWith("natural-water") || t.startsWith("waterway") || t.startsWith("landuse-reservoir") -> Area(4, 0xFF9BD3F5.toInt())
        t.startsWith("landuse-forest") || t.startsWith("natural-wood") -> Area(2, 0xFFB4E0A0.toInt())
        t.startsWith("leisure-park") || t.startsWith("leisure-garden") || t.startsWith("landuse-grass") ||
            t.startsWith("landuse-meadow") || t.startsWith("natural-grassland") -> Area(3, 0xFFC5EBB0.toInt())
        t.startsWith("natural-beach") || t.startsWith("natural-sand") -> Area(3, 0xFFF7ECC6.toInt())
        t.startsWith("building") -> Area(5, 0xFFE0DCD4.toInt())
        else -> null
    }

    private fun line(t: String): Line? {
        val casing = 0xFFD9D6CF.toInt()
        return when {
            t.startsWith("highway-motorway") || t.startsWith("highway-trunk") -> Line(9, 0xFFFFD36B.toInt(), 9f, 0xFFD9A93F.toInt())
            t.startsWith("highway-primary") -> Line(8, 0xFFFFE391.toInt(), 8f, casing)
            t.startsWith("highway-secondary") || t.startsWith("highway-tertiary") -> Line(7, -1, 7f, casing, 10)
            t.startsWith("highway-residential") || t.startsWith("highway-unclassified") ||
                t.startsWith("highway-living_street") || t.startsWith("highway-road") -> Line(6, -1, 5f, casing, 13)
            t.startsWith("highway-service") -> Line(5, -1, 3f, casing, 15)
            t.startsWith("highway-") -> Line(4, 0xFFB9B2A6.toInt(), 1.5f, minZ = 15, dash = true)
            t.startsWith("railway-rail") -> Line(3, 0xFF9A9A9A.toInt(), 2f, minZ = 10, dash = true)
            t.startsWith("waterway-river") -> Line(2, 0xFF9BD3F5.toInt(), 3f)
            t.startsWith("waterway-") -> Line(1, 0xFF9BD3F5.toInt(), 1.5f, minZ = 13)
            t.startsWith("boundary-administrative-2") -> Line(10, 0xFFA58AAE.toInt(), 2f)
            else -> null
        }
    }

    fun render(data: TileData, z: Int): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF5F4EF.toInt())
        drawAreas(c, data)
        drawLines(c, data, z)
        drawLabels(c, data, z)
        return bmp
    }

    private fun drawAreas(c: Canvas, data: TileData) {
        // Không khử răng cưa: các tam giác kề nhau sẽ không lộ đường nối.
        val paint = Paint().apply { style = Paint.Style.FILL }
        data.features.filter { it.geom == Geom.AREA }
            .mapNotNull { f -> f.types.firstNotNullOfOrNull(::area)?.let { it to f } }
            .sortedBy { it.first.order }
            .forEach { (a, f) ->
                val p = Path()
                val v = f.xy
                var i = 0
                while (i + 5 < v.size) {
                    p.moveTo(v[i], v[i + 1])
                    p.lineTo(v[i + 2], v[i + 3])
                    p.lineTo(v[i + 4], v[i + 5])
                    p.close()
                    i += 6
                }
                paint.color = a.color
                c.drawPath(p, paint)
            }
    }

    private fun path(v: FloatArray) = Path().apply {
        moveTo(v[0], v[1])
        for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
    }

    private fun widthScale(z: Int) = when {
        z >= 17 -> 1.8f
        z >= 15 -> 1.3f
        z >= 13 -> 1f
        else -> 0.6f
    }

    private fun drawLines(c: Canvas, data: TileData, z: Int) {
        val lines = data.features.filter { it.geom == Geom.LINE && it.xy.size >= 4 }
            .mapNotNull { f -> f.types.firstNotNullOfOrNull(::line)?.takeIf { z >= it.minZ }?.let { it to path(f.xy) } }
            .sortedBy { it.first.order }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val k = widthScale(z)
        // Vẽ toàn bộ viền trước để các giao lộ liền nhau.
        for ((s, p) in lines) if (s.casing != 0) {
            paint.color = s.casing
            paint.strokeWidth = s.width * k + 2.5f
            c.drawPath(p, paint)
        }
        val dashes = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f)
        for ((s, p) in lines) {
            paint.color = s.color
            paint.strokeWidth = s.width * k
            paint.pathEffect = if (s.dash) dashes else null
            c.drawPath(p, paint)
        }
    }

    private fun placeSize(types: List<String>, z: Int): Float? = types.firstNotNullOfOrNull { t ->
        when {
            t.startsWith("place-country") -> 30f
            t.startsWith("place-city") -> 28f
            t.startsWith("place-town") && z >= 9 -> 24f
            (t.startsWith("place-village") || t.startsWith("place-suburb")) && z >= 12 -> 22f
            (t.startsWith("place-hamlet") || t.startsWith("place-neighbourhood")) && z >= 14 -> 20f
            else -> null
        }
    }

    private fun drawLabels(c: Canvas, data: TileData, z: Int) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A3A3C.toInt() }
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = -1
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeJoin = Paint.Join.ROUND
        }
        val used = ArrayList<RectF>()
        fun free(r: RectF): Boolean {
            if (used.any { RectF.intersects(it, r) }) return false
            used.add(r)
            return true
        }

        // Tên địa danh: ô bên cạnh cũng nhận cùng điểm (nhờ lề truy vấn) nên chữ ghép liền qua mép.
        data.features.filter { it.geom == Geom.POINT && it.name.isNotEmpty() }
            .mapNotNull { f -> placeSize(f.types, z)?.let { it to f } }
            .sortedByDescending { it.first }
            .forEach { (size, f) ->
                fill.textSize = size; halo.textSize = size
                fill.textAlign = Paint.Align.CENTER; halo.textAlign = Paint.Align.CENTER
                val x = f.xy[0]
                val y = f.xy[1]
                val w = fill.measureText(f.name) / 2
                if (free(RectF(x - w, y - size, x + w, y + size / 3))) {
                    c.drawText(f.name, x, y, halo)
                    c.drawText(f.name, x, y, fill)
                }
            }

        if (z < 15) return
        fill.textSize = 20f; halo.textSize = 20f
        fill.textAlign = Paint.Align.LEFT; halo.textAlign = Paint.Align.LEFT
        val done = HashSet<String>()
        for (f in data.features) {
            if (f.geom != Geom.LINE || f.name.isEmpty() || f.xy.size < 4 || f.name in done) continue
            if (f.types.none { it.startsWith("highway-") }) continue
            // Chữ luôn đọc từ trái sang phải.
            var v = f.xy
            if (v[0] > v[v.size - 2]) v = FloatArray(v.size) { i -> f.xy[f.xy.size - 2 - (i / 2) * 2 + i % 2] }
            val p = path(v)
            val len = PathMeasure(p, false).length
            val w = fill.measureText(f.name)
            if (len < w + 8) continue
            val pos = FloatArray(2)
            PathMeasure(p, false).getPosTan(len / 2, pos, null)
            if (pos[0] !in 0f..SIZE.toFloat() || pos[1] !in 0f..SIZE.toFloat()) continue
            if (!free(RectF(pos[0] - w / 2, pos[1] - 12, pos[0] + w / 2, pos[1] + 12))) continue
            c.drawTextOnPath(f.name, p, (len - w) / 2, 7f, halo)
            c.drawTextOnPath(f.name, p, (len - w) / 2, 7f, fill)
            done.add(f.name)
        }
    }
}
