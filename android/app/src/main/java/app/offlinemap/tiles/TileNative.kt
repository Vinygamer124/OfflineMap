package app.offlinemap.tiles

/** Cài đặt ở native/OfflineTiles.cpp, nằm trong liborganicmaps.so. */
object TileNative {
    @JvmStatic
    external fun nativeQuery(z: Int, x: Int, y: Int): ByteArray?
}
