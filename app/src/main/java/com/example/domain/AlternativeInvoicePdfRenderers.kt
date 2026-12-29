package com.example.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders optional alternative A4 vector PDF templates (Modern Clean Ledger and Minimal Executive)
 * for both GST Invoices and GST/Non-GST Quotations.
 */
internal object AlternativeInvoicePdfRenderers {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private val dateFormatter = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)

    fun renderModernLedger(
        document: PdfDocument,
        doc: PdfBillDocument,
        logoBitmap: Bitmap?,
        watermarkEnabled: Boolean
    ) {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val charcoal = Color.rgb(31, 36, 43)
        val warmPaper = Color.rgb(247, 245, 240)
        val ruleColor = Color.rgb(214, 210, 202)
        val mutedSlate = Color.rgb(88, 96, 106)
        val inkDark = Color.rgb(22, 26, 31)

        val bgFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = charcoal }
        val softFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = warmPaper }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ruleColor; strokeWidth = 0.9f
        }
        val strongRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = charcoal; strokeWidth = 1.4f
        }

        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 222, 228); textSize = 8.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val whiteMetaBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val whiteMetaSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 222, 228); textSize = 8.8f
            textAlign = Paint.Align.RIGHT
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedSlate; textSize = 8.0f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark; textSize = 9.4f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark; textSize = 9.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyRight = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val bodyBoldRight = Paint(bodyBold).apply { textAlign = Paint.Align.RIGHT }
        val bodyCenter = Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER }

        // 1. Matte Charcoal Header Band
        val headerBottom = 116f
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerBottom, bgFill)

        var titleLeft = 36f
        if (logoBitmap != null) {
            val box = RectF(36f, 26f, 82f, 72f)
            canvas.drawRoundRect(box, 6f, 6f, Paint().apply { color = Color.WHITE })
            val scaled = RectF(40f, 30f, 78f, 68f)
            canvas.drawBitmap(logoBitmap, null, scaled, Paint(Paint.FILTER_BITMAP_FLAG))
            titleLeft = 94f
        }

        val bizName = doc.businessName.ifBlank { "YOUR BUSINESS NAME" }.uppercase(Locale.ENGLISH)
        canvas.drawText(bizName.take(36), titleLeft, 44f, whiteTitle)
        if (!doc.isNonGst && doc.businessGst.isNotBlank()) {
            canvas.drawText("GSTIN: ${doc.businessGst}", titleLeft, 60f, whiteSub)
        }
        if (doc.businessAddress.isNotBlank()) {
            canvas.drawText(doc.businessAddress.take(66), titleLeft, 74f, whiteSub)
        }
        val contactLine = listOfNotNull(
            doc.businessEmail.takeIf { it.isNotBlank() },
            doc.businessPhones.takeIf { it.isNotBlank() }
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine.take(70), titleLeft, 89f, whiteSub)
        }

        // Right-aligned Document Meta in Header
        val docTag = when {
            doc.isQuotation && doc.isNonGst -> "QUOTATION (NON-GST)"
            doc.isQuotation -> "GST QUOTATION"
            doc.isNonGst -> "INVOICE"
            else -> "TAX INVOICE"
        }
        canvas.drawText(docTag, PAGE_WIDTH - 36f, 36f, whiteMetaSub)
        canvas.drawText(doc.documentNumber, PAGE_WIDTH - 36f, 54f, whiteMetaBold)
        canvas.drawText(
            "Date: ${dateFormatter.format(Date(doc.issueDateMillis))}",
            PAGE_WIDTH - 36f,
            72f,
            whiteMetaSub
        )
        if (doc.isQuotation && doc.secondaryDateMillis > 0L) {
            canvas.drawText(
                "Valid Until: ${dateFormatter.format(Date(doc.secondaryDateMillis))}",
                PAGE_WIDTH - 36f,
                86f,
                whiteMetaSub
            )
            canvas.drawText("Currency: ${doc.currencyCode}", PAGE_WIDTH - 36f, 100f, whiteMetaSub)
        } else {
            canvas.drawText("Currency: ${doc.currencyCode}", PAGE_WIDTH - 36f, 88f, whiteMetaSub)
        }

        // 2. Client & Shipping Two-Column Band
        val clientBlock = doc.clientBlock
        var cursorY = headerBottom + 22f
        val leftX = 36f
        val midX = 320f
        val rightX = PAGE_WIDTH - 36f

        canvas.drawText(if (doc.isQuotation) "QUOTED FOR" else "BILLED TO", leftX, cursorY, labelPaint)
        canvas.drawText(
            if (doc.isNonGst) "SHIPPING DETAILS" else "SHIPPING & TAX DETAILS",
            midX,
            cursorY,
            labelPaint
        )
        cursorY += 15f

        canvas.drawText(clientBlock.displayName.ifBlank { doc.fallbackCustomerName.ifBlank { "Client Name" } }, leftX, cursorY, bodyBold)
        var leftY = cursorY + 13f
        for (line in wrapText(clientBlock.registeredAddress, bodyPaint, 260f).take(3)) {
            canvas.drawText(line, leftX, leftY, bodyPaint)
            leftY += 12f
        }
        if (doc.notes.isNotBlank()) {
            for (line in wrapText("Note: ${doc.notes}", bodyPaint, 260f).take(2)) {
                canvas.drawText(line, leftX, leftY, Paint(bodyPaint).apply { color = mutedSlate })
                leftY += 12f
            }
        }

        var rightY = cursorY
        if (!doc.isNonGst && clientBlock.gst.isNotBlank()) {
            canvas.drawText("GSTIN: ${clientBlock.gst}", midX, rightY, bodyBold)
            rightY += 13f
        }
        if (clientBlock.pan.isNotBlank()) {
            canvas.drawText("PAN: ${clientBlock.pan}", midX, rightY, bodyPaint)
            rightY += 13f
        }
        val distinctShipping = clientBlock.distinctShippingAddress
        if (!distinctShipping.isNullOrBlank()) {
            for (line in wrapText("Ship to: $distinctShipping", bodyPaint, 235f).take(3)) {
                canvas.drawText(line, midX, rightY, bodyPaint)
                rightY += 12f
            }
        } else if (clientBlock.registeredAddress.isNotBlank()) {
            canvas.drawText(
                "Same as registered address",
                midX,
                rightY,
                Paint(bodyPaint).apply { color = mutedSlate }
            )
            rightY += 13f
        }

        cursorY = maxOf(leftY, rightY) + 14f

        if (watermarkEnabled) {
            drawSubtleWatermark(canvas, doc.businessName, logoBitmap, centerY = 430f)
        }

        // 3. Clean Table Header
        val tableHeaderTop = cursorY
        canvas.drawRoundRect(RectF(leftX, tableHeaderTop, rightX, tableHeaderTop + 24f), 4f, 4f, softFill)
        canvas.drawLine(leftX, tableHeaderTop + 24f, rightX, tableHeaderTop + 24f, strongRulePaint)

        val colNoX = leftX + 16f
        val colDescX = leftX + 38f
        val colQtyX = 355f
        val colPriceX = 450f
        val colAmtX = rightX - 8f

        val thY = tableHeaderTop + 15.5f
        canvas.drawText("#", colNoX, thY, Paint(labelPaint).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("DESCRIPTION", colDescX, thY, labelPaint)
        canvas.drawText("QTY", colQtyX, thY, Paint(labelPaint).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("UNIT PRICE", colPriceX, thY, Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText("AMOUNT", colAmtX, thY, Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT })

        cursorY = tableHeaderTop + 38f
        doc.items.take(18).forEachIndexed { idx, item ->
            val descLines = wrapText(item.description, bodyPaint, 275f).ifEmpty { listOf("-") }
            canvas.drawText("${idx + 1}", colNoX, cursorY, bodyCenter)
            descLines.take(2).forEachIndexed { lineIdx, line ->
                canvas.drawText(line, colDescX, cursorY + lineIdx * 12f, bodyPaint)
            }
            canvas.drawText(MoneyFormatter.formatTableValue(item.quantity), colQtyX, cursorY, bodyCenter)
            canvas.drawText(MoneyFormatter.formatTableValue(item.unitPrice), colPriceX, cursorY, bodyRight)
            canvas.drawText(MoneyFormatter.formatTableValue(item.amount), colAmtX, cursorY, bodyBoldRight)

            val rowHeight = maxOf(22f, descLines.take(2).size * 13f + 8f)
            canvas.drawLine(leftX, cursorY + rowHeight - 10f, rightX, cursorY + rowHeight - 10f, rulePaint)
            cursorY += rowHeight
        }

        // 4. Summary Card & Amount in Words
        val summaryTop = maxOf(cursorY + 18f, 520f)
        val summaryBoxLeft = 328f
        val summaryBoxHeight = when {
            doc.isNonGst -> 76f
            doc.useDualTax -> 114f
            else -> 94f
        }
        val summaryBoxBottom = summaryTop + summaryBoxHeight

        canvas.drawText("AMOUNT IN WORDS", leftX, summaryTop + 14f, labelPaint)
        var wordsY = summaryTop + 29f
        for (line in wrapText(doc.amountInWords, bodyBold, 272f).take(4)) {
            canvas.drawText(line, leftX, wordsY, bodyBold)
            wordsY += 13f
        }

        canvas.drawRoundRect(
            RectF(summaryBoxLeft, summaryTop, rightX, summaryBoxBottom),
            6f,
            6f,
            softFill
        )
        canvas.drawRoundRect(
            RectF(summaryBoxLeft, summaryTop, rightX, summaryBoxBottom),
            6f,
            6f,
            rulePaint
        )

        var sy = summaryTop + 20f
        canvas.drawText("Subtotal", summaryBoxLeft + 12f, sy, bodyPaint)
        canvas.drawText(MoneyFormatter.formatNumber(doc.subtotal, doc.currencyCode), rightX - 12f, sy, bodyRight)
        sy += 18f

        if (!doc.isNonGst) {
            canvas.drawText(
                "${doc.tax1Label} @ ${MoneyFormatter.formatRate(doc.tax1Rate)}",
                summaryBoxLeft + 12f,
                sy,
                bodyPaint
            )
            canvas.drawText(MoneyFormatter.formatNumber(doc.tax1Amount, doc.currencyCode), rightX - 12f, sy, bodyRight)
            sy += 18f

            if (doc.useDualTax && doc.tax2Label.isNotBlank()) {
                canvas.drawText(
                    "${doc.tax2Label} @ ${MoneyFormatter.formatRate(doc.tax2Rate)}",
                    summaryBoxLeft + 12f,
                    sy,
                    bodyPaint
                )
                canvas.drawText(MoneyFormatter.formatNumber(doc.tax2Amount, doc.currencyCode), rightX - 12f, sy, bodyRight)
                sy += 18f
            }
        }

        canvas.drawLine(summaryBoxLeft + 10f, sy - 6f, rightX - 10f, sy - 6f, strongRulePaint)
        sy += 12f
        val grandLabelPaint = Paint(bodyBold).apply { textSize = 10.5f }
        val grandValPaint = Paint(bodyBoldRight).apply { textSize = 11.5f }
        val totalCaption = when {
            doc.isQuotation -> "Quoted Total"
            doc.isNonGst -> "Total Amount"
            else -> "Total Incl. Tax"
        }
        canvas.drawText(totalCaption, summaryBoxLeft + 12f, sy, grandLabelPaint)
        canvas.drawText(
            MoneyFormatter.formatCurrency(doc.grandTotal, doc.currencyCode),
            rightX - 12f,
            sy,
            grandValPaint
        )

        drawFooterTermsAndSignature(
            canvas = canvas,
            doc = doc,
            leftX = leftX,
            rightX = rightX,
            topY = 678f,
            rulePaint = rulePaint,
            labelPaint = labelPaint,
            mutedColor = mutedSlate,
            inkColor = inkDark
        )

        drawVoidStampIfNeeded(canvas, doc)
        document.finishPage(page)
    }

    fun renderMinimalExecutive(
        document: PdfDocument,
        doc: PdfBillDocument,
        logoBitmap: Bitmap?,
        watermarkEnabled: Boolean
    ) {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val inkDark = Color.rgb(20, 22, 26)
        val mutedSlate = Color.rgb(95, 102, 112)
        val hairline = Color.rgb(220, 218, 212)

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = hairline; strokeWidth = 0.85f
        }
        val boldRule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = inkDark; strokeWidth = 1.6f
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark; textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val docTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedSlate; textSize = 9.0f; letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val docNoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark; textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedSlate; textSize = 7.8f; letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark; textSize = 9.4f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyBold = Paint(bodyPaint).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val bodyRight = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val bodyBoldRight = Paint(bodyBold).apply { textAlign = Paint.Align.RIGHT }
        val bodyCenter = Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER }

        val leftX = 42f
        val rightX = PAGE_WIDTH - 42f

        canvas.drawLine(leftX, 34f, rightX, 34f, boldRule)

        var titleX = leftX
        if (logoBitmap != null) {
            canvas.drawBitmap(logoBitmap, null, RectF(leftX, 46f, leftX + 42f, 88f), Paint(Paint.FILTER_BITMAP_FLAG))
            titleX = leftX + 52f
        }

        val bizName = doc.businessName.ifBlank { "YOUR BUSINESS NAME" }
        canvas.drawText(bizName.take(32), titleX, 66f, headingPaint)
        val subLine = listOfNotNull(
            doc.businessGst.takeIf { !doc.isNonGst && it.isNotBlank() }?.let { "GSTIN $it" },
            doc.businessPhones.takeIf { it.isNotBlank() }
        ).joinToString("  |  ")
        if (subLine.isNotBlank()) {
            canvas.drawText(subLine, titleX, 82f, Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.4f })
        }
        if (doc.businessAddress.isNotBlank()) {
            canvas.drawText(
                doc.businessAddress.take(64),
                titleX,
                95f,
                Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.2f }
            )
        }

        val docTag = when {
            doc.isQuotation && doc.isNonGst -> "QUOTATION"
            doc.isQuotation -> "GST QUOTATION"
            doc.isNonGst -> "INVOICE"
            else -> "GST TAX INVOICE"
        }
        canvas.drawText(docTag, rightX, 54f, docTagPaint)
        canvas.drawText(doc.documentNumber, rightX, 72f, docNoPaint)
        canvas.drawText(
            dateFormatter.format(Date(doc.issueDateMillis)),
            rightX,
            87f,
            Paint(bodyRight).apply { color = mutedSlate; textSize = 8.8f }
        )
        if (doc.isQuotation && doc.secondaryDateMillis > 0L) {
            canvas.drawText(
                "Valid Until ${dateFormatter.format(Date(doc.secondaryDateMillis))}",
                rightX,
                100f,
                Paint(bodyRight).apply { color = mutedSlate; textSize = 8.2f }
            )
        }

        canvas.drawLine(leftX, 112f, rightX, 112f, rulePaint)

        // Client Details
        val clientBlock = doc.clientBlock
        var y = 132f
        canvas.drawText(if (doc.isQuotation) "QUOTE FOR" else "BILL TO", leftX, y, labelPaint)
        y += 14f
        canvas.drawText(clientBlock.displayName.ifBlank { doc.fallbackCustomerName.ifBlank { "Client Name" } }, leftX, y, bodyBold)
        y += 13f
        for (line in wrapText(clientBlock.registeredAddress, bodyPaint, 320f).take(3)) {
            canvas.drawText(line, leftX, y, bodyPaint)
            y += 12f
        }
        val taxMeta = listOfNotNull(
            clientBlock.gst.takeIf { !doc.isNonGst && it.isNotBlank() }?.let { "GSTIN: $it" },
            clientBlock.pan.takeIf { it.isNotBlank() }?.let { "PAN: $it" }
        ).joinToString("   •   ")
        if (taxMeta.isNotBlank()) {
            canvas.drawText(taxMeta, leftX, y, bodyBold)
            y += 13f
        }
        val distinctShipping = clientBlock.distinctShippingAddress
        if (!distinctShipping.isNullOrBlank()) {
            canvas.drawText("Shipping: ${distinctShipping.take(78)}", leftX, y, Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.6f })
            y += 13f
        }
        if (doc.notes.isNotBlank()) {
            canvas.drawText("Note: ${doc.notes.take(86)}", leftX, y, Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.4f })
            y += 13f
        }

        if (watermarkEnabled) {
            drawSubtleWatermark(canvas, doc.businessName, logoBitmap, centerY = 435f)
        }

        // Table Header
        y += 16f
        canvas.drawLine(leftX, y, rightX, y, boldRule)
        y += 16f
        val colNoX = leftX + 10f
        val colDescX = leftX + 32f
        val colQtyX = 352f
        val colRateX = 445f

        canvas.drawText("NO", colNoX, y, labelPaint)
        canvas.drawText("ITEM DESCRIPTION", colDescX, y, labelPaint)
        canvas.drawText("QTY", colQtyX, y, Paint(labelPaint).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("RATE", colRateX, y, Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText("AMOUNT", rightX, y, Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT })
        y += 8f
        canvas.drawLine(leftX, y, rightX, y, rulePaint)
        y += 16f

        doc.items.take(18).forEachIndexed { idx, item ->
            val descLines = wrapText(item.description, bodyPaint, 280f).ifEmpty { listOf("-") }
            canvas.drawText("${idx + 1}", colNoX, y, bodyPaint)
            descLines.take(2).forEachIndexed { lIdx, line ->
                canvas.drawText(line, colDescX, y + lIdx * 12f, bodyPaint)
            }
            canvas.drawText(MoneyFormatter.formatTableValue(item.quantity), colQtyX, y, bodyCenter)
            canvas.drawText(MoneyFormatter.formatTableValue(item.unitPrice), colRateX, y, bodyRight)
            canvas.drawText(MoneyFormatter.formatTableValue(item.amount), rightX, y, bodyBoldRight)

            val step = maxOf(22f, descLines.take(2).size * 13f + 8f)
            canvas.drawLine(leftX, y + step - 10f, rightX, y + step - 10f, rulePaint)
            y += step
        }

        // Totals Block
        val totalsTop = maxOf(y + 18f, 525f)
        val totalsLeft = 344f

        canvas.drawText("AMOUNT IN WORDS", leftX, totalsTop + 10f, labelPaint)
        var wy = totalsTop + 25f
        for (line in wrapText(doc.amountInWords, bodyPaint, 270f).take(4)) {
            canvas.drawText(line, leftX, wy, bodyPaint)
            wy += 13f
        }

        var ty = totalsTop + 10f
        canvas.drawText("Subtotal", totalsLeft, ty, bodyPaint)
        canvas.drawText(MoneyFormatter.formatNumber(doc.subtotal, doc.currencyCode), rightX, ty, bodyRight)
        ty += 17f

        if (!doc.isNonGst) {
            canvas.drawText("${doc.tax1Label} (${MoneyFormatter.formatRate(doc.tax1Rate)})", totalsLeft, ty, bodyPaint)
            canvas.drawText(MoneyFormatter.formatNumber(doc.tax1Amount, doc.currencyCode), rightX, ty, bodyRight)
            ty += 17f

            if (doc.useDualTax && doc.tax2Label.isNotBlank()) {
                canvas.drawText("${doc.tax2Label} (${MoneyFormatter.formatRate(doc.tax2Rate)})", totalsLeft, ty, bodyPaint)
                canvas.drawText(MoneyFormatter.formatNumber(doc.tax2Amount, doc.currencyCode), rightX, ty, bodyRight)
                ty += 17f
            }
        }

        canvas.drawLine(totalsLeft, ty - 5f, rightX, ty - 5f, boldRule)
        ty += 14f
        val grandLabel = when {
            doc.isQuotation -> "Quoted Total"
            doc.isNonGst -> "Total Amount"
            else -> "Grand Total"
        }
        canvas.drawText(grandLabel, totalsLeft, ty, Paint(bodyBold).apply { textSize = 11f })
        canvas.drawText(
            MoneyFormatter.formatCurrency(doc.grandTotal, doc.currencyCode),
            rightX,
            ty,
            Paint(bodyBoldRight).apply { textSize = 12f }
        )

        drawFooterTermsAndSignature(
            canvas = canvas,
            doc = doc,
            leftX = leftX,
            rightX = rightX,
            topY = 678f,
            rulePaint = rulePaint,
            labelPaint = labelPaint,
            mutedColor = mutedSlate,
            inkColor = inkDark
        )

        drawVoidStampIfNeeded(canvas, doc)
        document.finishPage(page)
    }

    private fun drawVoidStampIfNeeded(canvas: Canvas, doc: PdfBillDocument) {
        if (!doc.isVoid) return
        canvas.save()
        canvas.rotate(-28f, PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(48, 158, 42, 43)
            textSize = 54f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VOID / CANCELLED", PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f, paint)
        canvas.restore()
    }

    private fun drawSubtleWatermark(
        canvas: Canvas,
        businessName: String,
        logoBitmap: Bitmap?,
        centerY: Float
    ) {
        val centerX = PAGE_WIDTH / 2f
        if (logoBitmap != null) {
            val wmPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 22 }
            val wmW = 170f
            val ratio = logoBitmap.height.toFloat() / logoBitmap.width.coerceAtLeast(1).toFloat()
            val wmH = (wmW * ratio).coerceAtMost(130f)
            val rect = RectF(centerX - wmW / 2f, centerY - wmH / 2f, centerX + wmW / 2f, centerY + wmH / 2f)
            canvas.drawBitmap(logoBitmap, null, rect, wmPaint)
        } else if (businessName.isNotBlank()) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(18, 30, 36, 44)
                textSize = 36f
                typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(businessName.uppercase(Locale.ENGLISH).take(20), centerX, centerY, wmPaint)
        }
    }

    private fun drawFooterTermsAndSignature(
        canvas: Canvas,
        doc: PdfBillDocument,
        leftX: Float,
        rightX: Float,
        topY: Float,
        rulePaint: Paint,
        labelPaint: Paint,
        mutedColor: Int,
        inkColor: Int
    ) {
        canvas.drawLine(leftX, topY, rightX, topY, rulePaint)
        val termsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor; textSize = 7.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("TERMS & CONDITIONS", leftX, topY + 14f, labelPaint)
        var ty = topY + 25f
        doc.terms.take(5).forEachIndexed { idx, term ->
            val wrapped = wrapText("${idx + 1}. $term", termsPaint, 345f).take(2)
            wrapped.forEach { line ->
                canvas.drawText(line, leftX, ty, termsPaint)
                ty += 10f
            }
        }

        canvas.drawLine(rightX - 135f, topY + 62f, rightX, topY + 62f, rulePaint)
        canvas.drawText(
            doc.signatoryLabel.ifBlank { "Authorised Signature" },
            rightX,
            topY + 74f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor; textSize = 8.6f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
        )

        val footerY = 796f
        canvas.drawLine(leftX, footerY - 12f, rightX, footerY - 12f, rulePaint)
        val supportItems = buildList {
            if (doc.supportPhone.isNotBlank()) add("Phone: ${doc.supportPhone}")
            if (doc.supportEmail.isNotBlank()) add("Email: ${doc.supportEmail}")
        }
        val baseThanks = if (doc.isQuotation) {
            "Thank you for considering ${doc.businessName.ifBlank { "us" }}"
        } else {
            "Thank you for your business with ${doc.businessName.ifBlank { "us" }}"
        }
        val footerText = if (supportItems.isNotEmpty()) {
            "$baseThanks  •  ${supportItems.joinToString("  |  ")}"
        } else {
            baseThanks
        }
        canvas.drawText(
            footerText,
            PAGE_WIDTH / 2f,
            footerY + 4f,
            Paint(termsPaint).apply { textAlign = Paint.Align.CENTER }
        )
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }
}
