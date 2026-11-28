package com.shsakib.miu.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import com.shsakib.miu.brain.Bn
import java.net.URLEncoder

/** Things Miu can do on the phone by voice. Each returns a short Bengali result line, or null if it failed. */
object Phone {
    private fun names(spec: String) = spec.split('/', '|', ',').map { it.trim() }.filter { it.isNotBlank() }

    fun openApp(ctx: Context, spec: String): String? {
        val pm = ctx.packageManager
        val apps = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList())
        for (n in names(spec)) {
            val q = Bn.nukta(n).lowercase()
            val hit = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
                ?: apps.firstOrNull { it.activityInfo.packageName.lowercase().contains(q.replace(" ", "")) }
            if (hit != null) {
                val i = pm.getLaunchIntentForPackage(hit.activityInfo.packageName) ?: continue
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return hit.loadLabel(pm).toString()
            }
        }
        return null
    }

    fun hasContacts(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Finds a phone number by contact name (Bengali or English spelling). */
    fun findNumber(ctx: Context, spec: String): Pair<String, String>? {
        if (!hasContacts(ctx)) return null
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        for (n in names(spec)) {
            runCatching {
                ctx.contentResolver.query(uri, cols, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$n%"), null)?.use { c ->
                    if (c.moveToFirst()) return c.getString(0) to c.getString(1)
                }
            }
        }
        return null
    }

    fun dial(ctx: Context, number: String) {
        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun whatsapp(ctx: Context, number: String, text: String) {
        var d = number.filter { it.isDigit() }
        if (d.startsWith("0") && d.length == 11) d = "88$d"
        val url = "https://wa.me/$d?text=" + URLEncoder.encode(text, "UTF-8")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun play(ctx: Context, query: String) {
        val url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun torch(ctx: Context, on: Boolean): Boolean = runCatching {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        cm.setTorchMode(id, on); true
    }.getOrDefault(false)

    fun volume(ctx: Context, how: String) {
        val am = ctx.getSystemService(AudioManager::class.java)
        val h = how.lowercase()
        when {
            h.contains("mute") || h.contains("বন্ধ") -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            h.contains("down") || h.contains("কম") -> repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, if (it == 0) AudioManager.FLAG_SHOW_UI else 0) }
            h.contains("max") || h.contains("পুরো") -> am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI)
            else -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, if (it == 0) AudioManager.FLAG_SHOW_UI else 0) }
            }
        }
    }
}
