package com.example.appic.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

class GetMixedMediaContract : ActivityResultContract<Void?, MutableList<Uri?>?>() {
    override fun createIntent(context: Context, input: Void?): Intent {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.setType("*/*")
        intent.putExtra(Intent.EXTRA_MIME_TYPES, ALLOWED_MIME_TYPES)
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        return intent
    }

    override fun parseResult(resultCode: Int, intent: Intent?): MutableList<Uri?>? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null

        val uris: MutableList<Uri?> = ArrayList<Uri?>()
        val clip = intent.getClipData()
        if (clip != null) {
            for (i in 0..<clip.getItemCount()) {
                val uri = clip.getItemAt(i).getUri()
                if (uri != null) uris.add(uri)
            }
        } else if (intent.getData() != null) {
            uris.add(intent.getData())
        }

        return if (uris.isEmpty()) null else uris
    }

    companion object {
        private val ALLOWED_MIME_TYPES = arrayOf<String?>("image/*", "video/*")
    }
}