package com.android.calendar.settings

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.PreferenceFragmentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shared, user-initiated document export. Source-specific data loading stays outside the UI. */
internal class SourceExport(
    owner: PreferenceFragmentCompat,
    private val successMessage: Int,
    private val errorMessage: Int,
    private val sourceId: () -> Long,
    private val load: (Context, Long) -> String?
) {
    private val launcher = owner.registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val context = owner.context?.applicationContext ?: return@registerForActivityResult
        val id = sourceId()
        CoroutineScope(Dispatchers.IO).launch {
            val success = try {
                val content = requireNotNull(load(context, id))
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                }
                true
            } catch (e: Exception) {
                Log.e("SourceExport", "Document export failed", e)
                false
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(context, if (success) successMessage else errorMessage,
                    Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launch(name: String) {
        val filename = name.map {
            if (it == '/' || it == '\\' || it.isISOControl()) '_' else it
        }.joinToString("").trim().ifBlank { "export" }
        launcher.launch("$filename.ics")
    }
}
