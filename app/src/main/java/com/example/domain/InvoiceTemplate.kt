package com.example.domain

import android.content.Context

enum class InvoiceTemplate(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    CLASSIC_BORDERED(
        id = "classic_bordered",
        displayName = "Classic Bordered GST",
        subtitle = "Exact bordered A4 GST invoice grid (Default)"
    ),
    MODERN_LEDGER(
        id = "modern_ledger",
        displayName = "Modern Clean Ledger",
        subtitle = "Matte charcoal header & structured GST summary"
    ),
    MINIMAL_EXECUTIVE(
        id = "minimal_executive",
        displayName = "Minimal Executive",
        subtitle = "Spacious editorial layout with crisp hairline rules"
    );

    companion object {
        fun fromId(raw: String?): InvoiceTemplate =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: CLASSIC_BORDERED
    }
}

object InvoiceTemplatePreferences {
    private const val PREFS_NAME = "mas_billcraft_ui_prefs"
    private const val KEY_DEFAULT_TEMPLATE = "default_invoice_template"

    fun getDefaultTemplate(context: Context): InvoiceTemplate {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return InvoiceTemplate.fromId(prefs.getString(KEY_DEFAULT_TEMPLATE, null))
    }

    fun setDefaultTemplate(context: Context, template: InvoiceTemplate) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DEFAULT_TEMPLATE, template.id).apply()
    }
}
