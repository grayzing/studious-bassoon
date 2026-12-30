package org.sidephone.clock

import android.icu.text.TimeZoneNames
import android.icu.util.TimeZone
import android.view.View
import org.sidephone.ui.MenuScreen
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity
import org.sidephone.ui.SideKey
import org.sidephone.ui.findBy
import org.sidephone.ui.lettersFor
import java.time.ZoneId
import java.util.Locale

/** A city and its time zone. Saved as "name|zone". */
class City(val name: String, val zone: String) {
  val saved get() = "$name|$zone"
  /** Null if this version of Android doesn't know the zone. */
  val rules: ZoneId? get() = runCatching { ZoneId.of(zone) }.getOrNull()

  companion object {
    fun from(saved: String) = City(saved.substringBefore('|'), saved.substringAfter('|'))

    /** Android's own list has one city or more for each zone, so large cities that share one are added here. */
    private const val MORE = """
America/Los_Angeles: San Francisco, San Diego, San Jose, Seattle, Portland, Las Vegas, Sacramento
America/Denver: Salt Lake City, Albuquerque
America/Chicago: Houston, Dallas, Austin, San Antonio, New Orleans, Minneapolis, Nashville, Kansas City, St. Louis, Milwaukee
America/New_York: Boston, Washington, Philadelphia, Miami, Atlanta, Pittsburgh, Cleveland, Charlotte, Orlando, Baltimore
America/Toronto: Montreal, Ottawa, Quebec
America/Edmonton: Calgary
America/Mexico_City: Guadalajara, Puebla
America/Sao_Paulo: Rio de Janeiro, Brasília, Belo Horizonte
America/Bogota: Medellín, Cali
Europe/London: Manchester, Edinburgh, Glasgow, Birmingham, Liverpool, Cardiff, Bristol, Leeds
Europe/Paris: Lyon, Marseille, Nice, Toulouse, Bordeaux
Europe/Berlin: Munich, Hamburg, Frankfurt, Cologne, Stuttgart, Leipzig, Düsseldorf
Europe/Madrid: Barcelona, Valencia, Seville, Bilbao
Europe/Rome: Milan, Naples, Turin, Florence, Venice, Bologna
Europe/Zurich: Geneva, Basel, Bern
Europe/Amsterdam: Rotterdam, The Hague, Utrecht
Europe/Brussels: Antwerp
Europe/Lisbon: Porto
Europe/Warsaw: Kraków, Gdańsk, Wrocław
Europe/Stockholm: Gothenburg, Malmö
Europe/Istanbul: Ankara, Izmir
Europe/Moscow: Saint Petersburg
Asia/Jerusalem: Tel Aviv, Haifa
Asia/Dubai: Abu Dhabi
Asia/Karachi: Islamabad, Lahore
Asia/Kolkata: Mumbai, Delhi, Bengaluru, Chennai, Hyderabad, Pune, Ahmedabad
Asia/Shanghai: Beijing, Shenzhen, Guangzhou, Chengdu, Wuhan, Tianjin
Asia/Tokyo: Osaka, Kyoto, Yokohama, Sapporo, Nagoya, Fukuoka
Asia/Seoul: Busan, Incheon
Asia/Ho_Chi_Minh: Hanoi, Da Nang
Africa/Johannesburg: Cape Town, Durban, Pretoria
Africa/Casablanca: Marrakesh, Rabat
Africa/Cairo: Alexandria
Australia/Sydney: Canberra
Pacific/Auckland: Wellington, Christchurch"""

    val all: List<City> by lazy {
      val names = TimeZoneNames.getInstance(Locale.getDefault())
      val zones = TimeZone.getAvailableIDs(TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, null, null).filter { '/' in it }
        .mapNotNull { id -> names.getExemplarLocationName(id)?.let { City(it, id) } }
      val more = MORE.trim().lines().flatMap { l -> l.substringAfter(": ").split(", ").map { City(it, l.substringBefore(':')) } }
      // Large cities come first where names match equally well.
      (more + zones).filter { it.rules != null }.distinctBy { it.name }
    }
  }
}

class WorldScreen(host: ScreenActivity) : PagedScreen<City>(host) {
  override val items get() = Clock.cities.map(City::from)
  override val rows = 4

  override fun build(): View {
    fit()
    val now = System.currentTimeMillis()
    val list = shown().mapIndexed { i, city ->
      val zone = city.rules
      look.row(108, null, city.name, "${i + 1}", sub = zone?.let { away(it, now) } ?: "This phone doesn’t know its time", value = zone?.let { host.timeOfDay(now, it) }) { open(city) }
    }
    val middle = if (list.isEmpty()) look.para("No cities yet. Press 0 to add one.") else look.card(list)
    return look.column(look.status(time = true), look.header("World clock", { back() }), look.space(if (list.isEmpty()) 0 else 8), middle, look.gap(),
      look.bar(0, *listOfNotNull(look.button(R.drawable.ic_plus, "Add a city", "0", main = true) { add() }, pager()).toTypedArray()))
  }

  private fun add() = host.push(FindCityScreen(host))
  override fun open(item: City) = host.push(CityScreen(host, item))
  override fun onKey(key: SideKey): Boolean { if (key == SideKey.K0) add() else return super.onKey(key); return true }
}

class CityScreen(host: ScreenActivity, private val city: City) : MenuScreen(host, city.name) {
  override fun rows() {
    if (Clock.cities.firstOrNull() != city.saved) row(R.drawable.ic_up, "Move to the top") { Clock.setCities(listOf(city.saved) + Clock.cities); back() }
    row(R.drawable.ic_delete, "Remove", danger = true) { host.push(RemoveCityScreen(host, city)) }
  }
}

class RemoveCityScreen(host: ScreenActivity, private val city: City) : MenuScreen(host, "Remove ${city.name}?") {
  override fun rows() {
    row(R.drawable.ic_check, "Keep it") { back() }
    row(R.drawable.ic_delete, "Remove", danger = true) { Clock.setCities(Clock.cities - city.saved); host.popAll(); host.push(WorldScreen(host)) }
  }
}

/** Finds a city by the keys of its name, like Find in the launcher. */
class FindCityScreen(host: ScreenActivity) : Screen(host) {
  private val typed = mutableListOf<String>()
  private fun results() = if (typed.isEmpty()) emptyList() else findBy(City.all, typed) { it.name }

  override fun build(): View {
    val now = System.currentTimeMillis()
    val name = if (typed.isEmpty()) "Find a city" else typed.joinToString(" ") { k -> (k.firstOrNull { it.isDigit() } ?: k.first().uppercaseChar()).toString() }
    val rows = results().take(3).mapIndexed { i, city ->
      look.row(80, null, city.name, if (i == 0) "#" else null, value = host.timeOfDay(now, city.rules!!), lit = i == 0, bold = i == 0) { add(city) }
    }
    val middle = when {
      rows.isNotEmpty() -> look.card(rows)
      typed.isEmpty() -> look.para("Press the keys that spell its name. For Tokyo, press 8\u00a06\u00a05.")
      else -> look.para("No city matches. Erase a key to try again.")
    }
    val erase = if (typed.isEmpty()) null else look.button(R.drawable.ic_erase, null, "*", "Erase", height = 52) { erase() }
    return look.column(look.status(time = true), look.header(name, { back() }, erase, if (typed.isEmpty()) "*" else null), look.space(8), middle, look.gap(), look.letterPad(::type))
  }

  private fun type(letters: String) { typed += letters; host.redraw() }
  private fun erase() { typed.removeLastOrNull(); host.redraw() }
  private fun add(city: City) { Clock.setCities(Clock.cities + city.saved); back() }

  override fun onLetters(letters: String): Boolean { type(letters); return true }
  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.STAR -> if (typed.isEmpty()) back() else erase()
      SideKey.POUND -> results().firstOrNull()?.let(::add)
      else -> type(lettersFor(key.digit!!))
    }
    return true
  }
}
