package com.example.appic.adapters

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.example.appic.fragments.MediaItemFragment

class MediaPagerAdapter(
    private val fragmentActivity: FragmentActivity,
    private val mediaPaths: ArrayList<String>,
    private val mediaTypes: ArrayList<String?>?
) : FragmentStateAdapter(fragmentActivity) {

    override fun createFragment(position: Int): Fragment {
        val path = mediaPaths[position]
        val type = if (mediaTypes != null && position < mediaTypes.size) mediaTypes[position] else null
        return MediaItemFragment.newInstance(path, type)
    }

    override fun getItemCount(): Int = mediaPaths.size

    fun getFragmentAt(position: Int): MediaItemFragment? {
        if (position < 0 || position >= mediaPaths.size) return null
        val expectedPath = mediaPaths[position]
        // Способ 1: внутренний тег FragmentStateAdapter
        val byTag = fragmentActivity.supportFragmentManager
            .findFragmentByTag("f" + getItemId(position))
        if (byTag is MediaItemFragment) return byTag
        // Способ 2: fallback
        for (f in fragmentActivity.supportFragmentManager.fragments) {
            if (f is MediaItemFragment) {
                if (expectedPath == f.mediaPath) return f
            }
        }
        return null
    }
}