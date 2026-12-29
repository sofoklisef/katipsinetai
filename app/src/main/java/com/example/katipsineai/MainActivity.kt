package com.example.katipsineai

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.katipsineai.ui.theme.KatipsinetaiTheme
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MealInfo(
    val firstMeal: String,
    val mainMeals: List<String>,
    val sideDishes: List<String>,
    val salads: List<String>,
    val dessert: String
)

data class DayMeals(
    val date: String,
    val lunch: MealInfo,
    val dinner: MealInfo
)

data class WeekMenu(
    val weekRange: String,
    val days: Map<String, DayMeals>
)

fun getTodayShortDay(): String {
    val calendar = Calendar.getInstance()
    val day = calendar.get(Calendar.DAY_OF_WEEK)

    return when (day) {
        Calendar.MONDAY -> "Δευ"
        Calendar.TUESDAY -> "Τρι"
        Calendar.WEDNESDAY -> "Τετ"
        Calendar.THURSDAY -> "Πεμ"
        Calendar.FRIDAY -> "Παρ"
        Calendar.SATURDAY -> "Σαβ"
        Calendar.SUNDAY -> "Κυρ"
        else -> "Δευ"
    }
}

fun parseDate(dateString: String): Date {
    val format = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    return format.parse(dateString)!!
}

fun parseWeeks(jsonString: String): List<WeekMenu> {
    val jsonObject = JSONObject(jsonString)
    val weeksArray = jsonObject.getJSONArray("weeks")

    val weeks = mutableListOf<WeekMenu>()
    val dayKeys = listOf("Δευ", "Τρι", "Τετ", "Πεμ", "Παρ", "Σαβ", "Κυρ")

    fun parseMeal(mealObj: JSONObject): MealInfo {
        val firstMeal = mealObj.getString("firstMeal")

        val mainMeals = mutableListOf<String>()
        val mainArray = mealObj.getJSONArray("mainMeals")
        for (i in 0 until mainArray.length()) {
            mainMeals.add(mainArray.getString(i))
        }

        val sideDishes = mutableListOf<String>()
        val sideArray = mealObj.getJSONArray("sideDishes")
        for (i in 0 until sideArray.length()) {
            sideDishes.add(sideArray.getString(i))
        }

        val salads = mutableListOf<String>()
        val saladArray = mealObj.getJSONArray("salads")
        for (i in 0 until saladArray.length()) {
            salads.add(saladArray.getString(i))
        }

        val dessert = mealObj.getString("dessert")

        return MealInfo(
            firstMeal = firstMeal,
            mainMeals = mainMeals,
            sideDishes = sideDishes,
            salads = salads,
            dessert = dessert
        )
    }

    for (i in 0 until weeksArray.length()) {
        val weekObj = weeksArray.getJSONObject(i)
        val weekRange = weekObj.getString("weekRange")
        val daysObj = weekObj.getJSONObject("days")

        val daysMap = mutableMapOf<String, DayMeals>()

        for (day in dayKeys) {
            if (daysObj.has(day)) {
                val dayObj = daysObj.getJSONObject(day)
                val date = dayObj.getString("date")
                val lunch = parseMeal(dayObj.getJSONObject("lunch"))
                val dinner = parseMeal(dayObj.getJSONObject("dinner"))

                daysMap[day] = DayMeals(
                    date = date,
                    lunch = lunch,
                    dinner = dinner
                )
            }
        }

        weeks.add(
            WeekMenu(
                weekRange = weekRange,
                days = daysMap
            )
        )
    }

    return weeks
}

fun findCurrentWeek(weeks: List<WeekMenu>): WeekMenu? {
    // Σήμερα στις 00:00, ώστε η Κυριακή να μετράει στην εβδομάδα της
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time

    for (week in weeks) {
        val parts = week.weekRange.split(" - ")
        if (parts.size == 2) {
            val startDate = parseDate(parts[0].trim())
            val endDate = parseDate(parts[1].trim())

            if (!today.before(startDate) && !today.after(endDate)) {
                return week
            }
        }
    }

    return null
}

private val Purple = Color(0xFF5E35B1)
private val TextDark = Color(0xFF1F1B2E)
private val TextMuted = Color(0xFF5B5470)

private val dayKeys = listOf("Δευ", "Τρι", "Τετ", "Πεμ", "Παρ", "Σαβ", "Κυρ")

private val monthNames = listOf(
    "Ιανουαρίου", "Φεβρουαρίου", "Μαρτίου", "Απριλίου", "Μαΐου", "Ιουνίου",
    "Ιουλίου", "Αυγούστου", "Σεπτεμβρίου", "Οκτωβρίου", "Νοεμβρίου", "Δεκεμβρίου"
)

/** Η ημερομηνία κάθε μέρας της εβδομάδας, από Δευτέρα έως Κυριακή. */
private fun datesOf(week: WeekMenu): List<Calendar> {
    val monday = parseDate(week.weekRange.substringBefore(" - ").trim())
    return dayKeys.indices.map { offset ->
        Calendar.getInstance().apply {
            time = monday
            add(Calendar.DAY_OF_MONTH, offset)
        }
    }
}

private fun dayNumber(date: Calendar): Int = date.get(Calendar.DAY_OF_MONTH)

private fun monthName(date: Calendar): String = monthNames[date.get(Calendar.MONTH)]

/** Π.χ. «21 – 27 Δεκεμβρίου» ή «28 Δεκεμβρίου – 3 Ιανουαρίου». */
private fun weekTitle(dates: List<Calendar>): String {
    val first = dates.first()
    val last = dates.last()
    val start = if (first.get(Calendar.MONTH) == last.get(Calendar.MONTH)) {
        "${dayNumber(first)}"
    } else {
        "${dayNumber(first)} ${monthName(first)}"
    }
    return "$start – ${dayNumber(last)} ${monthName(last)}"
}

private fun isToday(date: Calendar): Boolean {
    val now = Calendar.getInstance()
    return now.get(Calendar.YEAR) == date.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Το φόντο είναι πάντα ανοιχτόχρωμο, άρα θέλει πάντα σκούρα εικονίδια πάνω
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            KatipsinetaiTheme(darkTheme = false) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WeeklyMenuScreen(contentPadding = innerPadding)
                }
            }
        }
    }
}

@Composable
fun WeeklyMenuScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val context = LocalContext.current
    var weeks by remember { mutableStateOf(MenuRepository.loadLocal(context)) }

    // Δείχνει αμέσως το αποθηκευμένο μενού και το ανανεώνει μόλις κατέβει το νέο
    LaunchedEffect(Unit) {
        MenuRepository.download(context)?.let { weeks = it }
    }

    // Η τρέχουσα εβδομάδα ή, αν δεν έχει βγει μενού, η τελευταία διαθέσιμη
    val thisWeek = findCurrentWeek(weeks)
    val homeIndex = weeks.indexOfFirst { it.weekRange == thisWeek?.weekRange }
        .let { if (it >= 0) it else weeks.lastIndex.coerceAtLeast(0) }

    var weekIndex by remember(weeks) { mutableStateOf(homeIndex) }
    var selectedDay by remember { mutableStateOf(getTodayShortDay()) }

    val moveDay: (Int) -> Unit = { step ->
        val next = dayKeys.indexOf(selectedDay) + step
        if (next in dayKeys.indices) {
            selectedDay = dayKeys[next]
        } else if (next < 0 && weekIndex > 0) {
            weekIndex -= 1
            selectedDay = dayKeys.last()
        } else if (next > dayKeys.lastIndex && weekIndex < weeks.lastIndex) {
            weekIndex += 1
            selectedDay = dayKeys.first()
        }
    }
    val currentMoveDay by rememberUpdatedState(moveDay)

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_lesxi),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = 0.78f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // Σύρσιμο αριστερά ή δεξιά: επόμενη ή προηγούμενη μέρα
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            val limit = 60.dp.toPx()
                            if (dragged <= -limit) {
                                currentMoveDay(1)
                            } else if (dragged >= limit) {
                                currentMoveDay(-1)
                            }
                        },
                        onHorizontalDrag = { _, amount -> dragged += amount }
                    )
                }
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Header(
                onToday = {
                    weekIndex = homeIndex
                    selectedDay = getTodayShortDay()
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            val week = weeks.getOrNull(weekIndex)

            if (week == null) {
                NoticeBox(text = "Δεν βρέθηκε διαθέσιμο μενού. Έλεγξε τη σύνδεσή σου.")
            } else {
                val dates = datesOf(week)
                val dayIndex = dayKeys.indexOf(selectedDay).coerceAtLeast(0)
                val date = dates[dayIndex]
                val meals = week.days[selectedDay]

                WeekSelector(
                    title = weekTitle(dates),
                    hasPrevious = weekIndex > 0,
                    hasNext = weekIndex < weeks.lastIndex,
                    onPrevious = { weekIndex -= 1 },
                    onNext = { weekIndex += 1 }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    dayKeys.forEachIndexed { index, key ->
                        DayCell(
                            name = key,
                            number = dayNumber(dates[index]),
                            selected = index == dayIndex,
                            today = isToday(dates[index]),
                            onClick = { selectedDay = key },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (thisWeek == null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NoticeBox(text = "Δεν έχει βγει ακόμα το νέο μενού.")
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (meals == null) {
                    NoticeBox(text = "Δεν υπάρχει μενού για αυτή τη μέρα. Ίσως η λέσχη είναι κλειστή.")
                } else {
                    // Μόνο για σήμερα: μέχρι τις 16:00 τονίζεται το μεσημεριανό, μετά το βραδινό
                    val beforeFour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 16
                    val today = isToday(date)

                    MealCard(
                        title = "☀️  Μεσημεριανό",
                        meal = meals.lunch,
                        highlighted = today && beforeFour
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    MealCard(
                        title = "🌙  Βραδινό",
                        meal = meals.dinner,
                        highlighted = today && !beforeFour
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Header(onToday: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "My Lesxi",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = TextDark,
            modifier = Modifier.weight(1f)
        )

        Button(
            onClick = onToday,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Purple,
                contentColor = Color.White
            )
        ) {
            Text(text = "Σήμερα", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WeekSelector(
    title: String,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.9f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, enabled = hasPrevious) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Προηγούμενη εβδομάδα",
                    tint = if (hasPrevious) Purple else Color(0xFFCFC8DD)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onNext, enabled = hasNext) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Επόμενη εβδομάδα",
                    tint = if (hasNext) Purple else Color(0xFFCFC8DD)
                )
            }
        }
    }
}

@Composable
private fun DayCell(
    name: String,
    number: Int,
    selected: Boolean,
    today: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Purple else Color.White.copy(alpha = 0.9f),
        border = if (today) BorderStroke(2.dp, Purple) else null
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else TextMuted,
                maxLines = 1
            )
            Text(
                text = "$number",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else TextDark,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NoticeBox(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFF4DC)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF6B4A00),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun MealCard(title: String, meal: MealInfo, highlighted: Boolean) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = if (highlighted) BorderStroke(2.dp, Purple) else null
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Purple,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) "Λιγότερα" else "Περισσότερα",
                    tint = Purple,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Πάντα ορατά: μόνο τα κυρίως πιάτα, με μεγάλα γράμματα
            meal.mainMeals.forEach { dish ->
                Text(
                    text = dish,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            // Με πάτημα στην κάρτα: όλα τα υπόλοιπα
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    DishSection(label = "Πρώτο πιάτο", dishes = listOf(meal.firstMeal))
                    DishSection(label = "Συνοδευτικά", dishes = meal.sideDishes)
                    DishSection(label = "Σαλάτα", dishes = meal.salads)
                    DishSection(label = "Επιδόρπιο", dishes = listOf(meal.dessert))
                }
            }
        }
    }
}

@Composable
private fun DishSection(label: String, dishes: List<String>) {
    val shown = dishes.filter { it.isNotBlank() }
    if (shown.isEmpty()) return

    Column(modifier = Modifier.padding(top = 14.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted
        )
        shown.forEach { dish ->
            Text(
                text = dish,
                style = MaterialTheme.typography.bodyLarge,
                color = TextDark,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun WeeklyMenuScreenPreview() {
    KatipsinetaiTheme(darkTheme = false) {
        WeeklyMenuScreen()
    }
}
