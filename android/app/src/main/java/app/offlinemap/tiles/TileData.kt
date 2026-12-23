package app.offlinemap.tiles

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class Geom { POINT, LINE, AREA }

/** [xy] là toạ độ pixel trong ô: x0, y0, x1, y1, ... */
class TileFeature(val geom: Geom, val types: List<String>, val name: String, val xy: FloatArray)

class TileData(val hasCountryData: Boolean, val features: List<TileFeature>) {
    companion object {
        /** Định dạng mô tả trong native/OfflineTiles.cpp. */
        fun parse(bytes: ByteArray): TileData {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val country = b.get().toInt() != 0
            fun str(): String {
                val s = ByteArray(b.int)
                b.get(s)
                return String(s, Charsets.UTF_8)
            }
            val out = ArrayList<TileFeature>()
            while (b.hasRemaining()) {
                val geom = Geom.entries[b.get().toInt()]
                val types = str().split(';')
                val name = str()
                val xy = FloatArray(b.int * 2) { b.float }
                out.add(TileFeature(geom, types, name, xy))
            }
            return TileData(country, out)
        }
    }
}
