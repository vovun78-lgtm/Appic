package com.example.appic.preferences

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.example.appic.R
import java.io.File

class SplashImagePreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    init {
        setLayoutResource(R.layout.preference_splash_image)
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val imageView = holder.findViewById(R.id.iv_splash_thumbnail) as ImageView?
        if (imageView != null) {
            val customSplash = File(getContext().getFilesDir(), "custom_splash.png")

            if (customSplash.exists()) {
                // ИСПОЛЬЗУЕМ SIGNATURE, чтобы Glide не кэшировал старую картинку
                Glide.with(getContext())
                    .load(customSplash)
                    .signature(
                        ObjectKey(
                            customSplash.length().toString() + "_" + customSplash.lastModified()
                        )
                    )
                    .centerCrop()
                    .into(imageView)
            } else {
                Glide.with(getContext())
                    .load(R.drawable.ic_launcher)
                    .centerCrop()
                    .into(imageView)
            }
        }
    }
}