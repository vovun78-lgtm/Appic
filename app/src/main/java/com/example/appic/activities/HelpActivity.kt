package com.example.appic.activities

import android.graphics.Paint
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.widget.NestedScrollView
import com.example.appic.R
import com.example.appic.utils.ThemeHelper
import com.google.android.material.floatingactionbutton.FloatingActionButton

class HelpActivity : BaseActivity() {

    private var scrollView: NestedScrollView? = null
    private var contentsCard: View? = null
    private var btnUp: FloatingActionButton? = null

    private var upVisible = false
    private var showThresholdPx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Помощь"
            it.setDisplayHomeAsUpEnabled(true)
        }

        scrollView = findViewById(R.id.help_scroll)
        contentsCard = findViewById(R.id.section_contents)
        btnUp = findViewById(R.id.btn_scroll_up)

        // Кнопка появляется, когда прокрутили дальше половины экрана
        showThresholdPx = resources.displayMetrics.heightPixels / 2

        setupContentsLinks()
        setupScrollUpButton()
    }

    /** Превращает пункты содержания в подчёркнутые ссылки на разделы. */
    private fun setupContentsLinks() {
        val links = listOf(
            R.id.toc_01 to R.id.section_01,
            R.id.toc_02 to R.id.section_02,
            R.id.toc_03 to R.id.section_03,
            R.id.toc_04 to R.id.section_04,
            R.id.toc_05 to R.id.section_05,
            R.id.toc_06 to R.id.section_06,
            R.id.toc_07 to R.id.section_07,
            R.id.toc_08 to R.id.section_08,
            R.id.toc_09 to R.id.section_09,
            R.id.toc_10 to R.id.section_10,
            R.id.toc_11 to R.id.section_11,
            R.id.toc_12 to R.id.section_12,
            R.id.toc_13 to R.id.section_13,
            R.id.toc_14 to R.id.section_14,
            R.id.toc_15 to R.id.section_15,
            R.id.toc_16 to R.id.section_16,
            R.id.toc_17 to R.id.section_17,
            R.id.toc_18 to R.id.section_18,
            R.id.toc_19 to R.id.section_19
        )
        for ((linkId, sectionId) in links) {
            val link = findViewById<TextView>(linkId)
            val target = findViewById<View>(sectionId)
            if (link != null && target != null) {
                link.paintFlags = link.paintFlags or Paint.UNDERLINE_TEXT_FLAG
                link.setOnClickListener { scrollToSection(target) }
            }
        }
    }

    /** Кнопка «Вверх»: возврат к содержанию + автопоказ при прокрутке. */
    private fun setupScrollUpButton() {
        btnUp?.setOnClickListener {
            val target = contentsCard
            if (target != null) {
                scrollToSection(target)
            } else {
                scrollView?.smoothScrollTo(0, 0)
            }
        }

        scrollView?.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            updateUpButton(scrollY)
        }

        updateUpButton(scrollView?.scrollY ?: 0)
    }

    private fun updateUpButton(scrollY: Int) {
        val shouldShow = scrollY > showThresholdPx
        if (shouldShow == upVisible) return
        upVisible = shouldShow
        if (shouldShow) btnUp?.show() else btnUp?.hide()
    }

    /**
     * Плавно прокручивает к нужной карточке.
     * Смещение — сумма top по всем родителям до NestedScrollView,
     * поэтому переход точный при любой вложенности и отступах.
     */
    private fun scrollToSection(target: View) {
        val sv = scrollView ?: return
        var offset = 0
        var current: View? = target
        while (current != null && current !== sv) {
            offset += current.top
            current = current.parent as? View
        }
        sv.smoothScrollTo(0, offset)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}