package nl.constantdynamics.geschiedenis.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import nl.constantdynamics.geschiedenis.data.WorldAsset
import nl.constantdynamics.geschiedenis.model.Country
import nl.constantdynamics.geschiedenis.model.EqualEarth
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.MapView
import nl.constantdynamics.geschiedenis.model.Place
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.model.World
import kotlin.math.max

/** The colours of a map, and whether its land is drawn as outlines or as a grid of dots. */
@Immutable
data class MapStyle(
    val sea: Color,
    val land: Color,
    val border: Color?,
    val lit: Color,
    val litBorder: Color?,
    val graticule: Color?,
    val pin: Color,
    val pinRing: Color,
    val dots: Boolean = false,
) {
    companion object {
        /** Tep: an old atlas, parchment on dark brown with a dashed graticule. */
        val Atlas = MapStyle(
            sea = Color(0xFF231D13), land = Color(0xFF2E271B), border = Color(0xFF5A4C33), lit = Color(0xFF4D3D22),
            litBorder = Color(0xFF8A6E40), graticule = Color(0xFF3A3122), pin = Color(0xFFE3A94B), pinRing = Color(0xFFF2E6CC),
        )

        /** The phone: land as dots on the night, the region in dim gold. */
        val Night = MapStyle(
            sea = Color.Transparent, land = Color(0xFF262633), border = null, lit = Color(0xFF7A5E31), litBorder = null,
            graticule = null, pin = Color(0xFFF0B85C), pinRing = Color(0xFFFFF4DD), dots = true,
        )

        /** The web app's slate. */
        val Classic = MapStyle(
            sea = Slate.Bg, land = Color(0xFF243247), border = Slate.Bg, lit = Color(0xFF35507A), litBorder = null,
            graticule = null, pin = Slate.Blue, pinRing = Color(0xFFE2E8F0),
        )
    }
}

/** The world map, read once; null while it loads. */
@Composable
fun rememberWorld(): World? {
    val context = LocalContext.current
    val world by produceState(WorldAsset.peek(), context) {
        if (value == null) value = WorldAsset.load(context)
    }
    return world
}

/**
 * A map of where [event] happened, from Natural Earth in the Equal Earth projection: Europe for events there, else the
 * world. The event's region is lit (Russia only on its side of the Urals); on the map of Europe, an event in a city
 * lights its country instead. A city or a spot gets a pin, a region (a front, a migration) a soft glow. The map fills
 * the box and is cut off at its edges.
 */
@Composable
fun WorldMap(event: Event, style: MapStyle, modifier: Modifier = Modifier, view: MapView = MapView.of(event)) {
    val world = if (LocalInspectionMode.current) WorldAsset.peek() else rememberWorld()
    Spacer(
        modifier.clipToBounds().drawWithCache {
            if (world == null) onDrawBehind { drawRect(style.sea) } else drawMap(world, event, style, view)
        },
    )
}

/** "Florence, Italië" for a city; for a region, or when the place already names its country, the place alone. */
fun placeLabel(place: Place, world: World?): String {
    if (!place.precise) return place.name
    val country = world?.countryAt(place.lon, place.lat)?.name ?: return place.name
    return if (place.name.contains(country)) place.name else "${place.name}, $country"
}

private fun CacheDrawScope.drawMap(world: World, event: Event, style: MapStyle, view: MapView): DrawResult {
    val g = world.grid(view)
    val vw = g.x1 - g.x0
    val vh = g.y1 - g.y0
    val s = max(size.width / vw, size.height / vh)
    val ox = (size.width - vw * s) / 2 - g.x0 * s
    val oy = (size.height - vh * s) / 2 - g.y0 * s
    fun px(lon: Double, lat: Double) = (EqualEarth.x(lon, lat) * s + ox).toFloat()
    fun py(lat: Double) = (-EqualEarth.y(lat) * s + oy).toFloat()
    // One unit of the designs, which were drawn 600 (world) or 640 (Europe) wide.
    val k = vw * s / if (view == MapView.WORLD) 600f else 640f

    val place = event.place
    val country = if (view == MapView.EUROPE && place?.precise == true) world.countryAt(place.lon, place.lat) else null
    val splitRegion = country == null && (event.region == Region.EUROPA || event.region == Region.AZIE)
    fun lit(c: Country, east: Boolean) = if (country != null) c === country else c.lit(event.region, east)

    // Land: outlines, or dots.
    val outlines = ArrayList<Pair<Country, Path>>()
    val landDots = ArrayList<Offset>()
    val litDots = ArrayList<Offset>()
    if (!style.dots) {
        val x0 = (view.lon0 - 25) * 100; val x1 = (view.lon1 + 25) * 100
        val y0 = (view.lat0 - 12) * 100; val y1 = (view.lat1 + 12) * 100
        for (c in world.countries) {
            val path = Path()
            for ((i, ring) in c.rings.withIndex()) {
                val b = c.boxes[i]
                if (b[1] < x0 || b[0] > x1 || b[3] < y0 || b[2] > y1) continue
                for (j in ring.indices step 2) {
                    val lon = ring[j] / 100.0
                    val lat = ring[j + 1] / 100.0
                    if (j == 0) path.moveTo(px(lon, lat), py(lat)) else path.lineTo(px(lon, lat), py(lat))
                }
                path.close()
            }
            if (!path.isEmpty) outlines += c to path
        }
    } else {
        val p = vw / g.cols
        val r = p * s * 0.32f
        for (row in 0 until g.rows) {
            val y = (g.y0 + (row + 0.5f) * p) * s + oy
            if (y < -r || y > size.height + r) continue
            for (col in 0 until g.cols) {
                val i = g.country(col, row)
                if (i < 0) continue
                val x = (g.x0 + (col + 0.5f) * p) * s + ox
                if (x < -r || x > size.width + r) continue
                if (lit(world.countries[i], g.east(col, row))) litDots += Offset(x, y) else landDots += Offset(x, y)
            }
        }
    }
    val dotWidth = vw / g.cols * s * 0.64f

    // Russia's half on the side of the Urals (60° E) of the event's region.
    val urals = if (splitRegion) Path().apply {
        val east = event.region == Region.AZIE
        val edge = if (east) 180.0 else -180.0
        moveTo(px(60.0, 85.0), py(85.0))
        for (lat in 85 downTo -60) lineTo(px(60.0, lat.toDouble()), py(lat.toDouble()))
        for (lat in -60..85) lineTo(px(edge, lat.toDouble()), py(lat.toDouble()))
        close()
    } else null

    // Graticule: every 30° on the world, every 10° on Europe.
    val graticule = style.graticule?.let {
        val step = if (view == MapView.WORLD) 30 else 10
        Path().apply {
            val latA = max(view.lat0 - 10, -60); val latB = minOf(view.lat1 + 10, 85)
            val lonA = max(view.lon0 - 30, -180); val lonB = minOf(view.lon1 + 30, 180)
            for (lon in -180..180 step step) {
                if (lon < lonA || lon > lonB) continue
                for (lat in latA..latB) if (lat == latA) moveTo(px(lon.toDouble(), lat.toDouble()), py(lat.toDouble())) else lineTo(px(lon.toDouble(), lat.toDouble()), py(lat.toDouble()))
            }
            for (lat in -60..80 step step) {
                if (lat < latA || lat > latB) continue
                for (lon in lonA..lonB) if (lon == lonA) moveTo(px(lon.toDouble(), lat.toDouble()), py(lat.toDouble())) else lineTo(px(lon.toDouble(), lat.toDouble()), py(lat.toDouble()))
            }
        }
    }

    // The place: a pin for a city, a glow for a region, or a glow on the region when the place is not known.
    val (lon, lat) = place?.let { it.lon to it.lat } ?: CENTERS.getValue(event.region)
    val at = Offset(px(lon, lat), py(lat))
    val pinR = (if (view == MapView.WORLD) 4f else 5f) * k
    val glowR = vw * s * if (view == MapView.WORLD) 0.07f else 0.075f

    val hair = Stroke(width = 0.6f * k, join = StrokeJoin.Round)
    val dash = graticule?.let { Stroke(width = 0.6f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * k, 3 * k))) }
    return onDrawBehind {
        drawRect(style.sea)
        if (graticule != null && dash != null) drawPath(graticule, style.graticule, style = dash)
        if (style.dots) {
            drawPoints(landDots, PointMode.Points, style.land, strokeWidth = dotWidth, cap = StrokeCap.Round)
            drawPoints(litDots, PointMode.Points, style.lit, strokeWidth = dotWidth, cap = StrokeCap.Round)
        } else {
            val litOnes = ArrayList<Path>()
            for ((c, path) in outlines) {
                val whole = if (splitRegion && c.splitAtUrals) false else lit(c, false)
                if (whole) { litOnes += path; continue }
                drawPath(path, style.land)
                style.border?.let { drawPath(path, it, style = hair) }
                if (urals != null && c.splitAtUrals && event.region in c.regions) {
                    clipPath(urals) {
                        drawPath(path, style.lit)
                        style.litBorder?.let { drawPath(path, it, style = hair) }
                    }
                }
            }
            for (path in litOnes) {
                drawPath(path, style.lit)
                (style.litBorder ?: style.border)?.let { drawPath(path, it, style = hair) }
            }
        }
        if (place?.precise == true) {
            drawCircle(style.pin.copy(alpha = 0.16f), pinR * 4, at)
            drawCircle(style.pin.copy(alpha = 0.7f), pinR * 2.2f, at, style = Stroke(1.2f * k))
            drawCircle(style.pin, pinR, at)
            drawCircle(style.pinRing, pinR, at, style = Stroke(1.5f * k))
        } else {
            drawCircle(
                Brush.radialGradient(
                    0f to style.pin.copy(alpha = 0.55f), 0.45f to style.pin.copy(alpha = 0.22f), 1f to style.pin.copy(alpha = 0f),
                    center = at, radius = glowR,
                ),
                glowR, at,
            )
        }
    }
}

/** Where each region lies (longitude, latitude), for an event whose place is not known. */
private val CENTERS = mapOf(
    Region.EUROPA to (15.0 to 50.0),
    Region.AZIE to (95.0 to 40.0),
    Region.AFRIKA to (22.0 to 2.0),
    Region.AMERIKA to (-98.0 to 42.0),
    Region.OCEANIE to (135.0 to -25.0),
    Region.MIDDEN_OOSTEN to (45.0 to 30.0),
    Region.CENTRAAL_AZIE to (66.0 to 43.0),
    Region.ZUIDOOST_AZIE to (105.0 to 12.0),
    Region.LATIJNS_AMERIKA to (-62.0 to -12.0),
    Region.CARAIBEN to (-75.0 to 19.0),
    Region.NOORD_AFRIKA to (12.0 to 27.0),
)
