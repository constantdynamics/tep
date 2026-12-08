package nl.constantdynamics.geschiedenis.model

import androidx.compose.runtime.Immutable
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Where an event happened (assets/geschiedenis/places.json). */
@Immutable
data class Place(val name: String, val lat: Double, val lon: Double, val precision: Precision) {
    /** A city or a spot gets a pin; a region (a war front, a migration) a soft glow. */
    val precise: Boolean get() = precision != Precision.REGION

    /** 43°46′ N · 11°15′ O. */
    val coordinates: String get() = "${dms(lat, "N", "Z")} · ${dms(lon, "O", "W")}"

    private fun dms(v: Double, pos: String, neg: String): String {
        val a = kotlin.math.abs(v)
        var d = a.toInt()
        var m = Math.round((a - d) * 60).toInt()
        if (m == 60) { d += 1; m = 0 }
        return "$d°${m.toString().padStart(2, '0')}′ ${if (v >= 0) pos else neg}"
    }
}

enum class Precision(val id: String) {
    EXACT("exact"), CITY("city"), REGION("region");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: REGION
    }
}

/** The views of the map: the whole world, and Europe for events there. */
enum class MapView(val id: Int, val lon0: Int, val lon1: Int, val lat0: Int, val lat1: Int) {
    WORLD(0, -180, 180, -58, 84),
    EUROPE(1, -14, 40, 34, 62);

    fun contains(lon: Double, lat: Double) = lon in lon0.toDouble()..lon1.toDouble() && lat in lat0.toDouble()..lat1.toDouble()

    companion object {
        /** Europe for an event there (unless its place lies outside it), the world for all others. */
        fun of(event: Event): MapView {
            val p = event.place
            return if (event.region == Region.EUROPA && (p == null || EUROPE.contains(p.lon, p.lat))) EUROPE else WORLD
        }
    }
}

/**
 * Equal Earth (Šavrič, Patterson and Jenny 2018), an equal-area projection that keeps the continents in their true
 * shape and size; on the unit sphere, with y up.
 */
object EqualEarth {
    private const val A1 = 1.340264
    private const val A2 = -0.081106
    private const val A3 = 0.000893
    private const val A4 = 0.003796
    private val M = sqrt(3.0) / 2

    fun x(lon: Double, lat: Double): Double {
        val t = theta(lat)
        val t2 = t * t
        val t6 = t2 * t2 * t2
        return 2 * sqrt(3.0) * lon * PI / 180 * cos(t) / (3 * (9 * A4 * t6 * t2 + 7 * A3 * t6 + 3 * A2 * t2 + A1))
    }

    fun y(lat: Double): Double {
        val t = theta(lat)
        val t2 = t * t
        val t6 = t2 * t2 * t2
        return t * (A1 + A2 * t2 + t6 * (A3 + A4 * t2))
    }

    private fun theta(lat: Double) = asin(M * sin(lat * PI / 180))
}

/** A country of Natural Earth: its Dutch name, the regions of the web app it lies in, and its outline. */
class Country(
    val index: Int,
    val name: String,
    val regions: Set<Region>,
    /** Russia: Europe up to the Urals (60° E), Asia beyond. */
    val splitAtUrals: Boolean,
    /** Each ring as longitude, latitude, longitude, … in hundredths of a degree. */
    val rings: List<ShortArray>,
) {
    /** Per ring: west, east, south, north, in hundredths of a degree. */
    internal val boxes: List<IntArray> = rings.map { r ->
        var x0 = Int.MAX_VALUE; var x1 = Int.MIN_VALUE; var y0 = Int.MAX_VALUE; var y1 = Int.MIN_VALUE
        for (i in r.indices step 2) {
            x0 = minOf(x0, r[i].toInt()); x1 = maxOf(x1, r[i].toInt())
            y0 = minOf(y0, r[i + 1].toInt()); y1 = maxOf(y1, r[i + 1].toInt())
        }
        intArrayOf(x0, x1, y0, y1)
    }

    fun contains(lon: Double, lat: Double): Boolean {
        val x = lon * 100
        val y = lat * 100
        for ((k, r) in rings.withIndex()) {
            val b = boxes[k]
            if (x < b[0] || x > b[1] || y < b[2] || y > b[3]) continue
            var inside = false
            var j = r.size - 2
            for (i in r.indices step 2) {
                val x1 = r[j].toDouble(); val y1 = r[j + 1].toDouble()
                val x2 = r[i].toDouble(); val y2 = r[i + 1].toDouble()
                if ((y1 > y) != (y2 > y) && x < (x2 - x1) * (y - y1) / (y2 - y1) + x1) inside = !inside
                j = i
            }
            if (inside) return true
        }
        return false
    }

    /** Whether this country is part of [region]; for Russia only the half on that side of the Urals. */
    fun lit(region: Region, east: Boolean): Boolean = region in regions && (!splitAtUrals || when (region) {
        Region.EUROPA -> !east
        Region.AZIE -> east
        else -> true
    })

    override fun toString() = name
}

/** For one [MapView]: its Equal Earth bounds (y down) and a grid of dots that says which country lies under each. */
class DotGrid(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val cols: Int, val rows: Int, private val cells: ShortArray) {
    /** The country under the dot, or -1 for sea. */
    fun country(col: Int, row: Int): Int = cells[row * cols + col].toInt().let { if (it == -1) -1 else it and 0x7FFF }

    /** East of 60° E (for Russia). */
    fun east(col: Int, row: Int): Boolean = cells[row * cols + col].toInt() and 0x8000 != 0
}

/** The world map of tools/tijdlijn-map.mjs (assets/geschiedenis/world.bin), from Natural Earth. */
@Immutable
class World(val countries: List<Country>, val grids: Map<MapView, DotGrid>) {
    /** The smallest country under the point, so an enclave (San Marino, Lesotho) wins over the country around it. */
    fun countryAt(lon: Double, lat: Double): Country? = countries.lastOrNull { it.contains(lon, lat) }

    fun grid(view: MapView): DotGrid = grids.getValue(view)

    companion object {
        fun read(input: InputStream): World {
            val d = DataInputStream(input.buffered())
            fun str(): String = ByteArray(d.readUnsignedShort()).also { d.readFully(it) }.decodeToString()
            val magic = ByteArray(4).also { d.readFully(it) }.decodeToString()
            require(magic == "TLKM") { "Not a Tijdlijn map: $magic" }
            require(d.readUnsignedByte() == 1) { "Unknown map version" }
            val regionIds = List(d.readUnsignedByte()) { str() }
            val countries = List(d.readUnsignedShort()) { index ->
                val name = str()
                val bits = d.readUnsignedShort()
                val flags = d.readUnsignedByte()
                val rings = List(d.readUnsignedShort()) {
                    val n = d.readUnsignedShort()
                    ShortArray(n * 2) { d.readShort() }
                }
                val regions = regionIds.withIndex().filter { (i, _) -> bits and (1 shl i) != 0 }.mapNotNull { Region.of(it.value) }.toSet()
                Country(index, name, regions, flags and 1 != 0, rings)
            }
            val grids = HashMap<MapView, DotGrid>()
            repeat(d.readUnsignedByte()) {
                val id = d.readUnsignedByte()
                val x0 = d.readFloat(); val y0 = d.readFloat(); val x1 = d.readFloat(); val y1 = d.readFloat()
                val cols = d.readUnsignedShort(); val rows = d.readUnsignedShort()
                val cells = ShortArray(cols * rows) { d.readShort() }
                MapView.entries.firstOrNull { it.id == id }?.let { grids[it] = DotGrid(x0, y0, x1, y1, cols, rows, cells) }
            }
            return World(countries, grids)
        }
    }
}
