package com.cyberbits.defcon.ui.common

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Opens a URL in the external browser. Callers only pass feed-derived article/CVE links. */
fun openUrl(context: Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
}
