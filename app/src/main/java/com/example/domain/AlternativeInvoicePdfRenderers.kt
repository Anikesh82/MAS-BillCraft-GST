package com.example.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders optional alternative A4 vector PDF templates (Modern Clean Ledger and Minimal Executive)
 * while keeping InvoicePdfGenerator's Classic Bordered GST renderer 100% untouched as the default.
 */
internal object AlternativeInvoicePdfRenderers {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private val dateFormatter = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)

    fun renderModernLedger(
        document: PdfDocument,
        invoice: Invoice,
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

        val bizName = invoice.businessName.ifBlank { "YOUR BUSINESS NAME" }.uppercase(Locale.ENGLISH)
        canvas.drawText(bizName.take(36), titleLeft, 44f, whiteTitle)
        if (!invoice.isNonGst && invoice.businessGst.isNotBlank()) {
            canvas.drawText("GSTIN: ${invoice.businessGst}", titleLeft, 60f, whiteSub)
        }
        if (invoice.businessAddress.isNotBlank()) {
            canvas.drawText(invoice.businessAddress.take(66), titleLeft, 74f, whiteSub)
        }
        val contactLine = listOfNotNull(
            invoice.businessEmail.takeIf { it.isNotBlank() },
            invoice.businessPhones.takeIf { it.isNotBlank() }
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine.take(70), titleLeft, 89f, whiteSub)
        }

        // Right-aligned Invoice Meta in Header
        canvas.drawText(if (invoice.isNonGst) "INVOICE" else "TAX INVOICE", PAGE_WIDTH - 36f, 40f, whiteMetaSub)
        canvas.drawText(invoice.invoiceNumber, PAGE_WIDTH - 36f, 58f, whiteMetaBold)
        canvas.drawText(
            "Date: ${dateFormatter.format(Date(invoice.issueDateMillis))}",
            PAGE_WIDTH - 36f,
            76f,
            whiteMetaSub
        )
        canvas.drawText(
            "Currency: ${invoice.currencyCode}",
            PAGE_WIDTH - 36f,
            90f,
            whiteMetaSub
        )

        // 2. Client & Shipping Two-Column Band
        val clientBlock = ClientDisplayFormatter.format(invoice)
        var cursorY = headerBottom + 22f
        val leftX = 36f
        val midX = 320f
        val rightX = PAGE_WIDTH - 36f

        canvas.drawText("BILLED TO", leftX, cursorY, labelPaint)
        canvas.drawText(
            if (invoice.isNonGst) "SHIPPING DETAILS" else "SHIPPING & TAX DETAILS",
            midX,
            cursorY,
            labelPaint
        )
        cursorY += 15f

        canvas.drawText(clientBlock.displayName.ifBlank { "Client Name" }, leftX, cursorY, bodyBold)
        var leftY = cursorY + 13f
        for (line in wrapText(clientBlock.registeredAddress, bodyPaint, 260f).take(3)) {
            canvas.drawText(line, leftX, leftY, bodyPaint)
            leftY += 12f
        }

        var rightY = cursorY
        if (!invoice.isNonGst && clientBlock.gst.isNotBlank()) {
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

        // Optional subtle watermark behind table
        if (watermarkEnabled) {
            drawSubtleWatermark(canvas, invoice.businessName, logoBitmap, centerY = 430f)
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
        invoice.items.take(18).forEachIndexed { idx, item ->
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
            invoice.isNonGst -> 76f
            invoice.useDualTax -> 114f
            else -> 94f
        }
        val summaryBoxBottom = summaryTop + summaryBoxHeight

        // Left: Amount in Words
        canvas.drawText("AMOUNT IN WORDS", leftX, summaryTop + 14f, labelPaint)
        var wordsY = summaryTop + 29f
        for (line in wrapText(invoice.amountInWords, bodyBold, 272f).take(4)) {
            canvas.drawText(line, leftX, wordsY, bodyBold)
            wordsY += 13f
        }

        // Right: Warm Paper Totals Box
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
        canvas.drawText(MoneyFormatter.formatNumber(invoice.subtotal, invoice.currencyCode), rightX - 12f, sy, bodyRight)
        sy += 18f

        if (!invoice.isNonGst) {
            canvas.drawText(
                "${invoice.tax1Label} @ ${MoneyFormatter.formatRate(invoice.tax1Rate)}",
                summaryBoxLeft + 12f,
                sy,
                bodyPaint
            )
            canvas.drawText(MoneyFormatter.formatNumber(invoice.tax1Amount, invoice.currencyCode), rightX - 12f, sy, bodyRight)
            sy += 18f

            if (invoice.useDualTax && invoice.tax2Label.isNotBlank()) {
                canvas.drawText(
                    "${invoice.tax2Label} @ ${MoneyFormatter.formatRate(invoice.tax2Rate)}",
                    summaryBoxLeft + 12f,
                    sy,
                    bodyPaint
                )
                canvas.drawText(MoneyFormatter.formatNumber(invoice.tax2Amount, invoice.currencyCode), rightX - 12f, sy, bodyRight)
                sy += 18f
            }
        }

        canvas.drawLine(summaryBoxLeft + 10f, sy - 6f, rightX - 10f, sy - 6f, strongRulePaint)
        sy += 12f
        val grandLabelPaint = Paint(bodyBold).apply { textSize = 10.5f }
        val grandValPaint = Paint(bodyBoldRight).apply { textSize = 11.5f }
        canvas.drawText(if (invoice.isNonGst) "Total Amount" else "Total Incl. Tax", summaryBoxLeft + 12f, sy, grandLabelPaint)
        canvas.drawText(
            MoneyFormatter.formatCurrency(invoice.grandTotal, invoice.currencyCode),
            rightX - 12f,
            sy,
            grandValPaint
        )

        // 5. Terms & Signature Footer
        drawFooterTermsAndSignature(
            canvas = canvas,
            invoice = invoice,
            leftX = leftX,
            rightX = rightX,
            topY = 678f,
            rulePaint = rulePaint,
            labelPaint = labelPaint,
            mutedColor = mutedSlate,
            inkColor = inkDark
        )

        drawVoidStampIfNeeded(canvas, invoice)
        document.finishPage(page)
    }

    fun renderMinimalExecutive(
        document: PdfDocument,
        invoice: Invoice,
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
        val invoiceTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedSlate; textSize = 9.0f; letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val invoiceNoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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

        // Top editorial rule
        canvas.drawLine(leftX, 34f, rightX, 34f, boldRule)

        var titleX = leftX
        if (logoBitmap != null) {
            canvas.drawBitmap(logoBitmap, null, RectF(leftX, 46f, leftX + 42f, 88f), Paint(Paint.FILTER_BITMAP_FLAG))
            titleX = leftX + 52f
        }

        val bizName = invoice.businessName.ifBlank { "YOUR BUSINESS NAME" }
        canvas.drawText(bizName.take(32), titleX, 66f, headingPaint)
        val subLine = listOfNotNull(
            invoice.businessGst.takeIf { !invoice.isNonGst && it.isNotBlank() }?.let { "GSTIN $it" },
            invoice.businessPhones.takeIf { it.isNotBlank() }
        ).joinToString("  |  ")
        if (subLine.isNotBlank()) {
            canvas.drawText(subLine, titleX, 82f, Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.4f })
        }
        if (invoice.businessAddress.isNotBlank()) {
            canvas.drawText(
                invoice.businessAddress.take(64),
                titleX,
                95f,
                Paint(bodyPaint).apply { color = mutedSlate; textSize = 8.2f }
            )
        }

        canvas.drawText(if (invoice.isNonGst) "INVOICE" else "GST TAX INVOICE", rightX, 56f, invoiceTagPaint)
        canvas.drawText(invoice.invoiceNumber, rightX, 74f, invoiceNoPaint)
        canvas.drawText(
            dateFormatter.format(Date(invoice.issueDateMillis)),
            rightX,
            89f,
            Paint(bodyRight).apply { color = mutedSlate; textSize = 8.8f }
        )

        canvas.drawLine(leftX, 112f, rightX, 112f, rulePaint)

        // Client Details
        val clientBlock = ClientDisplayFormatter.format(invoice)
        var y = 132f
        canvas.drawText("BILL TO", leftX, y, labelPaint)
        y += 14f
        canvas.drawText(clientBlock.displayName.ifBlank { "Client Name" }, leftX, y, bodyBold)
        y += 13f
        for (line in wrapText(clientBlock.registeredAddress, bodyPaint, 320f).take(3)) {
            canvas.drawText(line, leftX, y, bodyPaint)
            y += 12f
        }
        val taxMeta = listOfNotNull(
            clientBlock.gst.takeIf { !invoice.isNonGst && it.isNotBlank() }?.let { "GSTIN: $it" },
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

        if (watermarkEnabled) {
            drawSubtleWatermark(canvas, invoice.businessName, logoBitmap, centerY = 435f)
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

        invoice.items.take(18).forEachIndexed { idx, item ->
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
        for (line in wrapText(invoice.amountInWords, bodyPaint, 270f).take(4)) {
            canvas.drawText(line, leftX, wy, bodyPaint)
            wy += 13f
        }

        var ty = totalsTop + 10f
        canvas.drawText("Subtotal", totalsLeft, ty, bodyPaint)
        canvas.drawText(MoneyFormatter.formatNumber(invoice.subtotal, invoice.currencyCode), rightX, ty, bodyRight)
        ty += 17f

        if (!invoice.isNonGst) {
            canvas.drawText("${invoice.tax1Label} (${MoneyFormatter.formatRate(invoice.tax1Rate)})", totalsLeft, ty, bodyPaint)
            canvas.drawText(MoneyFormatter.formatNumber(invoice.tax1Amount, invoice.currencyCode), rightX, ty, bodyRight)
            ty += 17f

            if (invoice.useDualTax && invoice.tax2Label.isNotBlank()) {
                canvas.drawText("${invoice.tax2Label} (${MoneyFormatter.formatRate(invoice.tax2Rate)})", totalsLeft, ty, bodyPaint)
                canvas.drawText(MoneyFormatter.formatNumber(invoice.tax2Amount, invoice.currencyCode), rightX, ty, bodyRight)
                ty += 17f
            }
        }

        canvas.drawLine(totalsLeft, ty - 5f, rightX, ty - 5f, boldRule)
        ty += 14f
        canvas.drawText(if (invoice.isNonGst) "Total Amount" else "Grand Total", totalsLeft, ty, Paint(bodyBold).apply { textSize = 11f })
        canvas.drawText(
            MoneyFormatter.formatCurrency(invoice.grandTotal, invoice.currencyCode),
            rightX,
            ty,
            Paint(bodyBoldRight).apply { textSize = 12f }
        )

        drawFooterTermsAndSignature(
            canvas = canvas,
            invoice = invoice,
            leftX = leftX,
            rightX = rightX,
            topY = 678f,
            rulePaint = rulePaint,
            labelPaint = labelPaint,
            mutedColor = mutedSlate,
            inkColor = inkDark
        )

        drawVoidStampIfNeeded(canvas, invoice)
        document.finishPage(page)
    }

    private fun drawVoidStampIfNeeded(canvas: Canvas, invoice: Invoice) {
        if (invoice.parsedStatus() != InvoiceStatus.VOID) return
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
        invoice: Invoice,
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
        invoice.terms.take(5).forEachIndexed { idx, term ->
            val wrapped = wrapText("${idx + 1}. $term", termsPaint, 345f).take(2)
            wrapped.forEach { line ->
                canvas.drawText(line, leftX, ty, termsPaint)
                ty += 10f
            }
        }

        // Authorised Signature line on right
        canvas.drawLine(rightX - 135f, topY + 62f, rightX, topY + 62f, rulePaint)
        canvas.drawText(
            invoice.signatoryLabel.ifBlank { "Authorised Signature" },
            rightX,
            topY + 74f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor; textSize = 8.6f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
        )

        // Bottom contact footer
        val footerY = 796f
        canvas.drawLine(leftX, footerY - 12f, rightX, footerY - 12f, rulePaint)
        val supportItems = buildList {
            if (invoice.supportPhone.isNotBlank()) add("Phone: ${invoice.supportPhone}")
            if (invoice.supportEmail.isNotBlank()) add("Email: ${invoice.supportEmail}")
        }
        val footerText = if (supportItems.isNotEmpty()) {
            "Thank you for your business with ${invoice.businessName.ifBlank { "us" }}  •  ${supportItems.joinToString("  |  ")}"
        } else {
            "Thank you for your business with ${invoice.businessName.ifBlank { "us" }}"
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
