package com.example.appic.activities

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.viewpager2.widget.ViewPager2
import com.example.appic.R
import com.example.appic.adapters.MediaPagerAdapter
import com.example.appic.utils.ThemeHelper

class MediaGalleryActivity : AppCompatActivity() {

    private var viewPager: ViewPager2? = null
    private var counterTextView: TextView? = null
    private var pagerAdapter: MediaPagerAdapter? = null

    // ✅ ИСПРАВЛЕНИЕ: ArrayList<String> вместо ArrayList<String?>?
    private var mediaPaths: ArrayList<String> = ArrayList()
    private var mediaTypes: ArrayList<String?>? = null
    private var lastVideoPosition = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeHelper.getThemeResId(this))
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_media_gallery)

        viewPager = findViewById(R.id.viewPager)
        counterTextView = findViewById(R.id.counterTextView)

        // ✅ ИСПРАВЛЕНИЕ: безопасное получение и фильтрация null значений
        val rawPaths = intent.getStringArrayListExtra(EXTRA_MEDIA_PATHS)
        if (rawPaths != null) {
            mediaPaths = rawPaths.filterNotNull() as ArrayList<String>
        }
        mediaTypes = intent.getStringArrayListExtra(EXTRA_MEDIA_TYPES)

        val startPosition = intent.getIntExtra(EXTRA_START_POSITION, 0)

        if (mediaPaths.isEmpty()) {
            finish()
            return
        }

        pagerAdapter = MediaPagerAdapter(this, mediaPaths, mediaTypes)
        viewPager?.adapter = pagerAdapter
        viewPager?.setCurrentItem(startPosition, false)
        updateCounter(startPosition + 1, mediaPaths.size)
        lastVideoPosition = startPosition

        viewPager?.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateCounter(position + 1, mediaPaths.size)
                controlVideoPlayback(position)
            }
        })

        val finalStart = startPosition
        viewPager?.post { controlVideoPlayback(finalStart) }
    }

    override fun onResume() {
        super.onResume()
        if (viewPager != null && pagerAdapter != null) {
            val current = viewPager?.currentItem ?: 0
            viewPager?.post { controlVideoPlayback(current) }
        }
    }

    private fun controlVideoPlayback(currentPosition: Int) {
        if (pagerAdapter == null) return
        val total = pagerAdapter?.itemCount ?: 0

        if (lastVideoPosition != -1 && lastVideoPosition != currentPosition) {
            val prev = pagerAdapter?.getFragmentAt(lastVideoPosition)
            if (prev != null) {
                prev.setCurrentPage(false)
                prev.pauseVideo()
            }
        }

        for (delta in -1..1) {
            val pos = currentPosition + delta
            if (pos < 0 || pos >= total) continue
            val f = pagerAdapter?.getFragmentAt(pos)
            if (f == null) continue
            if (pos == currentPosition) {
                f.setCurrentPage(true)
            } else {
                f.setCurrentPage(false)
                f.pauseVideo()
            }
        }
        lastVideoPosition = currentPosition
    }

    private fun updateCounter(current: Int, total: Int) {
        counterTextView?.text = getString(R.string.gallery_counter, current, total)
    }

    companion object {
        const val EXTRA_MEDIA_PATHS: String = "media_paths"
        const val EXTRA_MEDIA_TYPES: String = "media_types"
        const val EXTRA_START_POSITION: String = "start_position"
    }
}