package com.example.appic.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.utils.calendar.CalendarDay
import com.example.appic.utils.calendar.CalendarEntry
import com.example.appic.utils.calendar.CalendarKeys
import com.example.appic.utils.calendar.CalendarRepository
import com.example.appic.utils.calendar.DateFieldOption
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class CalendarViewModel(app: Application) : AndroidViewModel(app) {

    class State(
        val loading: Boolean,
        val monthTitle: String,
        val optionTitle: String,
        val dayTitle: String,
        val optionCount: Int,
        val days: MutableList<CalendarDay>,
        val entries: MutableList<CalendarEntry>
    )

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<State?>()
    fun getState(): LiveData<State?> = state

    private var month: YearMonth = YearMonth.now()
    private var selectedKey: Int = keyOf(LocalDate.now())
    private var optionKey: String = CalendarKeys.CREATED
    private var options: MutableList<DateFieldOption> = mutableListOf()
    private var all: MutableList<CalendarEntry> = mutableListOf()

    private val monthNames = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )
    private val monthNamesGenitive = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )

    fun start() {
        if (state.value != null) return
        post(loading = true)
        run {
            options = CalendarRepository.dateFieldOptions(getApplication())
            optionKey = options.firstOrNull()?.key ?: CalendarKeys.CREATED
            all = CalendarRepository.entries(getApplication(), optionKey)
            recompute(false)
        }
    }

    fun setOption(index: Int) {
        val opt = options.getOrNull(index) ?: return
        if (opt.key == optionKey) return
        optionKey = opt.key
        post(loading = true)
        run {
            all = CalendarRepository.entries(getApplication(), optionKey)
            recompute(false)
        }
    }

    fun options(): List<DateFieldOption> = options

    fun shiftMonth(delta: Int) {
        month = month.plusMonths(delta.toLong())
        selectedKey = CalendarKeys.dayKey(month.year, month.monthValue, 1)
        run { recompute(false) }
    }

    fun goToday() {
        val today = LocalDate.now()
        month = YearMonth.of(today.year, today.month)
        selectedKey = keyOf(today)
        run { recompute(false) }
    }

    fun selectDay(key: Int) {
        selectedKey = key
        run { recompute(false) }
    }

    private fun run(task: () -> Unit) {
        try {
            executor.execute {
                try { task() } catch (e: Exception) { post(loading = false) }
            }
        } catch (e: RejectedExecutionException) {
            post(loading = false)
        }
    }

    private fun recompute(loading: Boolean) {
        val counts = HashMap<Int, Int>()
        for (e in all) counts[e.dayKey] = (counts[e.dayKey] ?: 0) + 1

        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val total = ((offset + month.lengthOfMonth() + 6) / 7) * 7
        val todayKey = keyOf(LocalDate.now())

        val days = mutableListOf<CalendarDay>()
        for (i in 0 until total) {
            val date = first.minusDays(offset.toLong()).plusDays(i.toLong())
            val k = keyOf(date)
            val inMonth = date.monthValue == month.monthValue && date.year == month.year
            days.add(
                CalendarDay(
                    date.dayOfMonth, k, counts[k] ?: 0,
                    inMonth, k == todayKey
                )
            )
        }

        val dayEntries = all.filter { it.dayKey == selectedKey }
            .sortedWith(compareBy({ it.timeText ?: "99:99" }, { it.title }))
            .toMutableList()

        val sel = LocalDate.of(
            selectedKey / 10000,
            (selectedKey / 100) % 100,
            selectedKey % 100
        )
        val dayTitle = "${sel.dayOfMonth} ${monthNamesGenitive[sel.monthValue - 1]} ${sel.year}"

        state.postValue(
            State(
                loading,
                "${monthNames[month.monthValue - 1]} ${month.year}",
                options.firstOrNull { it.key == optionKey }?.title ?: "Дата создания",
                dayTitle,
                options.size,
                days,
                dayEntries
            )
        )
    }

    private fun post(loading: Boolean) {
        val cur = state.value
        state.postValue(
            State(
                loading,
                cur?.monthTitle ?: "${monthNames[month.monthValue - 1]} ${month.year}",
                cur?.optionTitle ?: "Дата создания",
                cur?.dayTitle ?: "",
                cur?.optionCount ?: 1,
                cur?.days ?: mutableListOf(),
                cur?.entries ?: mutableListOf()
            )
        )
    }

    private fun keyOf(d: LocalDate): Int =
        CalendarKeys.dayKey(d.year, d.monthValue, d.dayOfMonth)

    override fun onCleared() {
        super.onCleared()
        executor.shutdownNow()
    }
}