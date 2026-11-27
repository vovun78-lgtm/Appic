package com.example.appic.activities

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.example.appic.R
import com.example.appic.utils.TermsHelper
import java.io.File

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Appic_Splash)
        super.onCreate(savedInstanceState)


        // ВОЗВРАЩАЕМ СИСТЕМНЫЕ КНОПКИ НАВИГАЦИИ
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.setDecorFitsSystemWindows(getWindow(), true)

        setContentView(R.layout.activity_splash)

        val ivSplash = findViewById<ImageView>(R.id.iv_splash)

        val customSplash = File(getFilesDir(), "custom_splash.png")
        if (customSplash.exists()) {
            Glide.with(this)
                .load(customSplash)
                .signature(
                    ObjectKey(
                        customSplash.length().toString() + "_" + customSplash.lastModified()
                    )
                )
                .centerCrop()
                .into(ivSplash)
        } else {
            ivSplash.setImageResource(R.drawable.ic_launcher)
            ivSplash.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
        }

        Handler(Looper.getMainLooper()).postDelayed(
            Runnable { this.navigateNext() },
            SPLASH_DELAY_MS
        )
    }

    private fun navigateNext() {
        if (isFinishing() || isDestroyed()) return

        val intent: Intent?
        if (!TermsHelper.isOnboardingDone(this)) {
            intent = Intent(this, OnboardingActivity::class.java)
        } else {
            intent = Intent(this, MainActivity::class.java)
        }
        startActivity(intent)
        finish()
    }

    companion object {
        private const val SPLASH_DELAY_MS = 1000L
    }
}