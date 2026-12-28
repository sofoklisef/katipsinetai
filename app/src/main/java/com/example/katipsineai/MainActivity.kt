package com.example.katipsineai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KatipsinetaiTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WeeklyMenuScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyMenuScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var weeks by remember { mutableStateOf(MenuRepository.loadLocal(context)) }
    val todayDay = getTodayShortDay()

    // Δείχνει αμέσως το αποθηκευμένο μενού και το ανανεώνει μόλις κατέβει το νέο
    LaunchedEffect(Unit) {
        MenuRepository.download(context)?.let { weeks = it }
    }

    val thisWeek = findCurrentWeek(weeks)

    var currentWeekIndex by remember(weeks) {
        mutableStateOf(
            weeks.indexOfFirst { it.weekRange == thisWeek?.weekRange }
                .let { if (it >= 0) it else weeks.lastIndex.coerceAtLeast(0) }
        )
    }

    val currentWeek = weeks.getOrNull(currentWeekIndex)

    if (currentWeek == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text("Δεν βρέθηκε διαθέσιμο μενού.")
        }
        return
    }

    var selectedDay by remember(weeks, currentWeekIndex) {
        mutableStateOf(
            if (currentWeek.days.containsKey(todayDay)) {
                todayDay
            } else {
                currentWeek.days.keys.firstOrNull() ?: "Δευ"
            }
        )
    }

    if (!currentWeek.days.containsKey(selectedDay)) {
        selectedDay = currentWeek.days.keys.firstOrNull() ?: "Δευ"
    }

    val selectedMeals = currentWeek.days[selectedDay]
    val dayList = currentWeek.days.keys.toList()
    val listState = rememberLazyListState()

    LaunchedEffect(selectedDay) {
        val index = dayList.indexOf(selectedDay)
        if (index >= 0) {
            listState.animateScrollToItem(index)
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.Top
        ) {
            Text(
                text = "Κάτι Ψήνεται",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1F1F1F)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Εβδομαδιαίο μενού λέσχης",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF333333)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = currentWeek.weekRange,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF666666)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Εβδομάδα ${currentWeekIndex + 1} από ${weeks.size}",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF777777)
            )

            if (thisWeek == null) {
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Δεν έχει βγει μενού για αυτή την εβδομάδα.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB00020)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                enabled = thisWeek != null,
                onClick = {
                    val todayWeek = findCurrentWeek(weeks)
                    val todayWeekIndex = weeks.indexOfFirst { it.weekRange == todayWeek?.weekRange }
                    if (todayWeekIndex >= 0) {
                        currentWeekIndex = todayWeekIndex
                        selectedDay = todayDay
                    }
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Today",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = {
                        if (currentWeekIndex > 0) {
                            currentWeekIndex -= 1
                        }
                    },
                    enabled = currentWeekIndex > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (currentWeekIndex > 0) Color(0xFF5E35B1) else Color(0xFFD9D9D9),
                        disabledContainerColor = Color(0xFFD6D6D6),
                        disabledContentColor = Color(0xFF424242)
                    )
                ) {
                    Text("Προηγούμενη εβδομάδα")
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        if (currentWeekIndex < weeks.lastIndex) {
                            currentWeekIndex += 1
                        }
                    },
                    enabled = currentWeekIndex < weeks.lastIndex,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (currentWeekIndex < weeks.lastIndex) Color(0xFF5E35B1) else Color(0xFFD9D9D9),
                        disabledContainerColor = Color(0xFFD6D6D6),
                        disabledContentColor = Color(0xFF424242)
                    )
                ) {
                    Text("Επόμενη εβδομάδα")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            LazyRow(state = listState) {
                itemsIndexed(dayList) { index, day ->
                    DayChip(
                        day = day,
                        selected = day == selectedDay,
                        onClick = { selectedDay = day }
                    )

                    if (index < dayList.lastIndex) {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (selectedMeals != null) {
                ExpandableMealCard(
                    title = "Μεσημεριανό",
                    dayText = "$selectedDay ${selectedMeals.date}",
                    meal = selectedMeals.lunch
                )

                Spacer(modifier = Modifier.height(16.dp))

                ExpandableMealCard(
                    title = "Βραδινό",
                    dayText = "$selectedDay ${selectedMeals.date}",
                    meal = selectedMeals.dinner
                )
            } else {
                Text(
                    text = "Δεν βρέθηκε μενού για αυτή τη μέρα.",
                    color = Color.Red,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
fun DayChip(
    day: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) Color(0xFF5E35B1) else Color(0xFFEDE7F6)
    val textColor = if (selected) Color.White else Color(0xFF5E35B1)

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bgColor)
    ) {
        Text(
            text = day,
            color = textColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ExpandableMealCard(
    title: String,
    dayText: String,
    meal: MealInfo
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF222222),
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                Text(
                    text = dayText,
                    color = Color(0xFF5E35B1),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Κυρίως",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF5E35B1)
            )

            Spacer(modifier = Modifier.height(8.dp))

            meal.mainMeals.forEach { mainDish ->
                Text(
                    text = mainDish,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2B2B2B)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            RowExpandIndicator(expanded = expanded)

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))

                    MenuSection(
                        label = "Πρώτο πιάτο",
                        content = meal.firstMeal
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MenuListSection(
                        label = "Κυρίως",
                        items = meal.mainMeals
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MenuListSection(
                        label = "Συνοδευτικά",
                        items = meal.sideDishes
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MenuListSection(
                        label = "Σαλάτες",
                        items = meal.salads
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MenuSection(
                        label = "Επιδόρπιο",
                        content = meal.dessert
                    )
                }
            }
        }
    }
}

@Composable
fun RowExpandIndicator(expanded: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = "Expand or collapse",
            tint = Color(0xFF5E35B1),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
fun MenuSection(label: String, content: String) {
    Column {
        SectionLabel(label = label)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = content,
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFF2B2B2B)
        )
    }
}

@Composable
fun MenuListSection(label: String, items: List<String>) {
    Column {
        SectionLabel(label = label)
        Spacer(modifier = Modifier.height(6.dp))
        items.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF2B2B2B)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
fun SectionLabel(label: String) {
    Box(
        modifier = Modifier
            .background(
                color = Color(0xFFEDE7F6),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF5E35B1)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun WeeklyMenuScreenPreview() {
    KatipsinetaiTheme {
        Surface {
            WeeklyMenuScreen()
        }
    }
}