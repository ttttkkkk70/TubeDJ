package com.example.tubedj

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** 選んだ曲を Brave で連続再生する */
object BravePlayer {

    private const val BRAVE = "com.brave.browser"
    const val MAX_TRACKS = 50

    fun buildUrl(ids: List<String>): String =
        "https://www.youtube.com/watch_videos?video_ids=" + ids.take(MAX_TRACKS).joinToString(",")

    fun play(context: Context, ids: List<String>) {
        if (ids.isEmpty()) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildUrl(ids))).apply {
            setPackage(BRAVE) // 必ず Brave で開く
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Brave がインストールされていません", Toast.LENGTH_LONG).show()
            openStore(context)
        }
    }

    private fun openStore(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$BRAVE"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$BRAVE"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
