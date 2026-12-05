package com.nitroboard.keyboard.core

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

/** Klavyenin etkin/varsayılan durumunu okur ve ilgili Android ayar ekranlarını açar. */
object ImeHelper {

    fun isEnabled(context: Context): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == context.packageName }
    }

    fun isDefault(context: Context): Boolean {
        val id = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: return false
        return ComponentName.unflattenFromString(id)?.packageName == context.packageName
    }

    /** Klavye listesi: buradan NitroBoard anahtarı açılır. */
    fun openInputMethodSettings(context: Context): Boolean {
        if (start(context, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))) return true
        return start(context, Intent(Settings.ACTION_SETTINGS))
    }

    fun openAppDetails(context: Context): Boolean = start(
        context,
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
    )

    /** Android'in klavye seçici penceresini gösterir (yalnızca etkin klavyeleri listeler). */
    fun showPicker(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
