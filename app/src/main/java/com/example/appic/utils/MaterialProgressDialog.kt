package com.example.appic.utils

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.example.appic.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MaterialProgressDialog(private val context: Context) {
    private var dialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var messageView: TextView? = null

    private var message: String? = null
    private var style: Int = STYLE_SPINNER
    private var max = 100
    private var progress = 0
    private var cancelable = false

    fun setMessage(m: String?) {
        this.message = m
        if (messageView != null) {
            messageView!!.setText(m)
            messageView!!.setVisibility(if (m == null || m.isEmpty()) View.GONE else View.VISIBLE)
        }
    }

    fun setCancelable(c: Boolean) {
        this.cancelable = c
        if (dialog != null) dialog!!.setCancelable(c)
    }

    fun setProgressStyle(s: Int) {
        this.style = s
    }

    fun setMax(m: Int) {
        this.max = m
        if (progressBar != null) progressBar!!.setMax(m)
    }

    fun setProgress(p: Int) {
        this.progress = p
        if (progressBar != null && style == STYLE_HORIZONTAL) progressBar!!.setProgress(p)
    }

    fun show() {
        if (dialog != null && dialog!!.isShowing()) return
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_progress, null)
        messageView = view.findViewById<TextView?>(R.id.progress_message)
        progressBar = view.findViewById<ProgressBar?>(R.id.progress_bar)

        if (style == STYLE_HORIZONTAL) {
            progressBar!!.setIndeterminate(false)
            progressBar!!.setMax(max)
            progressBar!!.setProgress(progress)
        } else {
            progressBar!!.setIndeterminate(true)
        }
        if (message != null && !message!!.isEmpty()) {
            messageView!!.setText(message)
            messageView!!.setVisibility(View.VISIBLE)
        } else {
            messageView!!.setVisibility(View.GONE)
        }

        dialog = MaterialAlertDialogBuilder(context)
            .setView(view)
            .setCancelable(cancelable)
            .create()
        try {
            dialog!!.show()
        } catch (ignored: Exception) {
        }
    }

    fun dismiss() {
        if (dialog != null && dialog!!.isShowing()) {
            try {
                dialog!!.dismiss()
            } catch (ignored: Exception) {
            }
        }
        dialog = null
    }

    val isShowing: Boolean
        get() = dialog != null && dialog!!.isShowing()

    companion object {
        const val STYLE_SPINNER: Int = 0
        const val STYLE_HORIZONTAL: Int = 1
    }
}