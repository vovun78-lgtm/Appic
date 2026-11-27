package com.example.appic.activities

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.SearchResultsAdapter
import com.example.appic.database.DatabaseHelper
import com.example.appic.utils.ThemeHelper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class GlobalSearchActivity : BaseActivity() {

    private var recyclerView: RecyclerView? = null
    private var adapter: SearchResultsAdapter? = null
    private var progressBar: ProgressBar? = null
    private var emptyView: TextView? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private var searchView: SearchView? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var pendingSearch: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_global_search)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        supportActionBar?.let { ab ->
            ab.setDisplayHomeAsUpEnabled(true)
            ab.setTitle(R.string.global_search)
        }

        recyclerView = findViewById(R.id.recycler_search_results)
        progressBar = findViewById(R.id.progress_bar)
        emptyView = findViewById(R.id.empty_view)

        recyclerView?.layoutManager = LinearLayoutManager(this)

        // ✅ mutableListOf() вместо ArrayList<SearchResult?>()
        // ✅ object : OnItemClickListener вместо лямбды-конструктора
        adapter = SearchResultsAdapter(
            mutableListOf(),
            object : SearchResultsAdapter.OnItemClickListener {
                override fun onItemClick(result: SearchResultsAdapter.SearchResult?) {
                    result?.let { onResultClicked(it) }
                }
            }
        )
        recyclerView?.adapter = adapter

        searchView = findViewById(R.id.search_view)
        searchView?.setQueryHint(getString(R.string.search_hint))

        val searchMagIcon = searchView?.findViewById<ImageView>(androidx.appcompat.R.id.search_mag_icon)
        searchMagIcon?.setImageResource(R.drawable.ic_search)

        searchView?.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                // ✅ Локальная val — снимает "Smart cast to 'Runnable' is impossible"
                val pending = pendingSearch
                if (pending != null) {
                    uiHandler.removeCallbacks(pending)
                    pendingSearch = null
                }
                performSearch(query)
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                // ✅ Локальная val — снимает "Smart cast to 'Runnable' is impossible"
                val pending = pendingSearch
                if (pending != null) {
                    uiHandler.removeCallbacks(pending)
                }
                // ✅ Правильный синтаксис: Runnable { ... } (без ?)
                val searchRunnable = Runnable { performSearch(newText) }
                pendingSearch = searchRunnable
                uiHandler.postDelayed(searchRunnable, SEARCH_DEBOUNCE_MS)
                return true
            }
        })

        searchView?.requestFocus()
        uiHandler.postDelayed({
            if (searchView != null && searchView!!.isAttachedToWindow) {
                searchView?.isIconified = false
                searchView?.requestFocusFromTouch()
            }
        }, 200)
    }

    override fun onResume() {
        super.onResume()
        progressBar?.visibility = View.GONE
        // ✅ Убран лишний adapter?.notifyDataSetChanged() — lint предупреждение.
        // Список результатов не меняется при возврате на экран,
        // а реальное обновление идёт через adapter.updateResults(...),
        // который сам вызывает notifyDataSetChanged().
        findViewById<Toolbar>(R.id.toolbar)?.let { ThemeHelper.applyToToolbar(it) }
    }

    private fun performSearch(query: String?) {
        if (query == null || query.trim().isEmpty()) {
            adapter?.updateResults(mutableListOf())
            emptyView?.visibility = View.GONE
            progressBar?.visibility = View.GONE
            return
        }

        progressBar?.visibility = View.VISIBLE
        emptyView?.visibility = View.GONE

        try {
            executor.execute {
                val results = DatabaseHelper.globalSearch(this, query.trim())
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    progressBar?.visibility = View.GONE
                    if (results.isEmpty()) {
                        emptyView?.visibility = View.VISIBLE
                        recyclerView?.visibility = View.GONE
                    } else {
                        emptyView?.visibility = View.GONE
                        recyclerView?.visibility = View.VISIBLE
                        adapter?.updateResults(results)
                    }
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "search rejected: executor shutdown", e)
            progressBar?.visibility = View.GONE
        }
    }

    private fun onResultClicked(result: SearchResultsAdapter.SearchResult) {
        var intent: Intent? = null
        when (result.type) {
            SearchResultsAdapter.TYPE_MACHINE -> intent =
                MachineDetailsActivity.newIntent(this, result.machineId)
            SearchResultsAdapter.TYPE_GROUP -> intent = GroupFieldsActivity.newIntent(
                this,
                result.machineId,
                result.groupId,
                result.title
            )
            SearchResultsAdapter.TYPE_FIELD -> intent = AddEditFieldActivity.newIntent(
                this,
                result.fieldId,
                result.machineId,
                result.groupId
            )
        }
        if (intent != null) {
            startActivity(intent)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
    }

    companion object {
        private const val TAG = "GlobalSearchActivity"
        private const val SEARCH_DEBOUNCE_MS: Long = 300
    }
}