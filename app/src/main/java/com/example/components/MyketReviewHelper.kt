package com.example.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.domain.activation.Tak1MyketConfig

/**
 * Resolves and launches the app's official Myket rating & comment page.
 * Prefers the installed Myket app deep link (`myket://comment?id=...`),
 * falling back cleanly to `myket://details?id=...` and the public web page `https://myket.ir/app/...`.
 */
object MyketReviewHelper {
    const val MYKET_PACKAGE = Tak1MyketConfig.MYKET_PACKAGE_NAME

    fun candidateIntents(context: Context): List<Intent> {
        val pkg = context.packageName.ifBlank { "com.aistudio.planyar.mvkzqr" }
        val commentAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse("myket://comment?id=$pkg")).apply {
            setPackage(MYKET_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val detailsAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse("myket://details?id=$pkg")).apply {
            setPackage(MYKET_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webFallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return listOf(commentAppIntent, detailsAppIntent, webFallbackIntent)
    }

    fun openMyketReview(context: Context): Boolean {
        for (intent in candidateIntents(context)) {
            val resolved = runCatching {
                intent.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)
            if (resolved) {
                val started = runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (started) return true
            }
        }
        // Final fallback attempt with web URL directly in case package manager query is restricted
        return runCatching {
            val pkg = context.packageName.ifBlank { "com.aistudio.planyar.mvkzqr" }
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }
}
