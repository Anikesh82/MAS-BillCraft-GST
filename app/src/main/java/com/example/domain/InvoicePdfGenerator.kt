package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.data.Invoice
import com.example.data.InvoiceStatus
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates an exact-match bordered A4 GST Tax Invoice PDF matching the user's sample layout:
 * - Top header with GST NO. (top-left), DATE (top-right), centered Business Name, optional Logo,
 *   Address, Email & Mobile numbers
 * - Bold underlined INVOICE number banner
 * - Ref to: customer block (Account Name, Registered Address, PAN, G.S.T. NO., Shipping Address)
 * - 5-column itemized table (S.No, Description, Qty, Unit Price, Amount) with subtle centered watermark
 * - Separate CGST & SGST (or custom regional tax) rows, Total Amount Inclusive of Tax, and Amount in Words
 * - Numbered Terms & Conditions + Authorised Signature
 * - Bottom thank-you & support contact footer
 */
object InvoicePdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    private const val MARGIN_L = 28f
    private const val MARGIN_R = 567f
    private const val MARGIN_T = 32f
    private const val MARGIN_B = 806f

    // Exact column geometry matching sample PDF
    private const val COL_SNO_R = 64f
    private const val COL_DESC_R = 300f
    private const val COL_QTY_R = 388f
    private const val COL_PRICE_R = 466f

    private val dateFormatter = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)

    fun generatePdfFile(
        context: Context,
        invoice: Invoice,
        logoBitmap: Bitmap? = null,
        watermarkEnabled: Boolean = true,
        template: InvoiceTemplate = InvoiceTemplate.CLASSIC_BORDERED
    ): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeName = invoice.invoiceNumber
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .ifBlank { "GST_Invoice" }
        val suffix = if (template == InvoiceTemplate.CLASSIC_BORDERED) "" else "_${template.id}"
        val outputFile = File(dir, "${safeName}${suffix}.pdf")

        val document = PdfDocument()
        try {
            if (template == InvoiceTemplate.MODERN_LEDGER) {
                AlternativeInvoicePdfRenderers.renderModernLedger(
                    document = document,
                    invoice = invoice,
                    logoBitmap = logoBitmap,
                    watermarkEnabled = watermarkEnabled
                )
                FileOutputStream(outputFile).use { fos -> document.writeTo(fos) }
                return outputFile
            }
            if (template == InvoiceTemplate.MINIMAL_EXECUTIVE) {
                AlternativeInvoicePdfRenderers.renderMinimalExecutive(
                    document = document,
                    invoice = invoice,
                    logoBitmap = logoBitmap,
                    watermarkEnabled = watermarkEnabled
                )
                FileOutputStream(outputFile).use { fos -> document.writeTo(fos) }
                return outputFile
            }

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 1.15f
            }
            val thinLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val textBold9 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val textRegular9 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val textRegular10 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 10.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val textBold10 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 10.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val textBold12 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 12.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val businessTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(38, 42, 48)
                textSize = 23f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            val taxLinkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(12, 92, 186)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                isUnderlineText = true
                textAlign = Paint.Align.CENTER
            }
            val termsTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val termsTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 8.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }

            // Prepare first page
            var pageNum = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Outer frame
            canvas.drawRect(MARGIN_L, MARGIN_T, MARGIN_R, MARGIN_B, borderPaint)

            // --- 1. TOP HEADER ---
            if (!invoice.isNonGst) {
                val gstDisplay = if (invoice.businessGst.isNotBlank()) "GST NO. ${invoice.businessGst}" else "TAX INVOICE"
                canvas.drawText(gstDisplay, MARGIN_L + 6f, MARGIN_T + 15f, textBold9)
            }

            val dateStr = "DATE: ${dateFormatter.format(Date(invoice.issueDateMillis))}"
            val dateWidth = textBold9.measureText(dateStr)
            canvas.drawText(dateStr, MARGIN_R - 8f - dateWidth, MARGIN_T + 15f, textBold9)

            var headerCursorY = MARGIN_T + 26f
            val centerX = (MARGIN_L + MARGIN_R) / 2f

            if (logoBitmap != null) {
                val maxLogoH = 34f
                val maxLogoW = 90f
                val ratio = minOf(maxLogoW / logoBitmap.width, maxLogoH / logoBitmap.height)
                val drawW = logoBitmap.width * ratio
                val drawH = logoBitmap.height * ratio
                val destRect = RectF(
                    centerX - drawW / 2f,
                    headerCursorY - 4f,
                    centerX + drawW / 2f,
                    headerCursorY - 4f + drawH
                )
                canvas.drawBitmap(logoBitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                headerCursorY += drawH + 16f
            } else {
                headerCursorY += 28f
            }

            val bizName = invoice.businessName.ifBlank { "YOUR BUSINESS NAME" }.uppercase(Locale.ENGLISH)
            val fittedTitlePaint = Paint(businessTitlePaint)
            while (fittedTitlePaint.measureText(bizName) > (MARGIN_R - MARGIN_L - 40f) && fittedTitlePaint.textSize > 13f) {
                fittedTitlePaint.textSize -= 1f
            }
            canvas.drawText(bizName, centerX, headerCursorY, fittedTitlePaint)
            headerCursorY += 13f

            val subHeaderPaint = Paint(textRegular9).apply {
                textAlign = Paint.Align.CENTER
                textSize = 8.4f
            }
            if (invoice.businessAddress.isNotBlank()) {
                val addrLines = wrapText(invoice.businessAddress.uppercase(Locale.ENGLISH), subHeaderPaint, MARGIN_R - MARGIN_L - 40f)
                addrLines.take(2).forEach { line ->
                    canvas.drawText(line, centerX, headerCursorY, subHeaderPaint)
                    headerCursorY += 11f
                }
            }
            val contactParts = buildList {
                if (invoice.businessEmail.isNotBlank()) add("EMAIL- ${invoice.businessEmail.uppercase(Locale.ENGLISH)}")
                if (invoice.businessPhones.isNotBlank()) add("MOB. No. ${invoice.businessPhones}")
            }
            if (contactParts.isNotEmpty()) {
                canvas.drawText(contactParts.joinToString(" | "), centerX, headerCursorY, subHeaderPaint)
                headerCursorY += 12f
            }

            val headerBottomY = maxOf(headerCursorY + 6f, MARGIN_T + 96f)
            canvas.drawLine(MARGIN_L, headerBottomY, MARGIN_R, headerBottomY, borderPaint)

            // --- 2. INVOICE BANNER ---
            val bannerBottomY = headerBottomY + 24f
            val invoiceBannerPaint = Paint(textBold12).apply { isUnderlineText = true }
            canvas.drawText("INVOICE: ${invoice.invoiceNumber}", MARGIN_L + 6f, headerBottomY + 16f, invoiceBannerPaint)
            canvas.drawLine(MARGIN_L, bannerBottomY, MARGIN_R, bannerBottomY, borderPaint)

            // --- 3. REF TO / CUSTOMER BLOCK ---
            val clientBlock = ClientDisplayFormatter.format(invoice)
            var custY = bannerBottomY + 15f
            val maxCustWidth = MARGIN_R - MARGIN_L - 16f
            canvas.drawText("Ref to:", MARGIN_L + 6f, custY, textBold10)
            custY += 15f

            val accountDisplay = clientBlock.displayName.ifBlank { invoice.customerName.trim() }
            val accountLines = wrapText("Account Name \u2013 $accountDisplay", textRegular10, maxCustWidth)
            accountLines.forEach { line ->
                canvas.drawText(line, MARGIN_L + 6f, custY, textRegular10)
                custY += 14f
            }

            if (clientBlock.registeredAddress.isNotBlank()) {
                val regLines = wrapText("Registered Address \u2013 ${clientBlock.registeredAddress}", textRegular10, maxCustWidth)
                regLines.take(3).forEach { line ->
                    canvas.drawText(line, MARGIN_L + 6f, custY, textRegular10)
                    custY += 14f
                }
            }

            val taxIdLine = buildList {
                if (clientBlock.pan.isNotBlank()) add("PAN - ${clientBlock.pan}")
                if (!invoice.isNonGst && clientBlock.gst.isNotBlank()) add("G.S.T. NO. \u2013 ${clientBlock.gst}")
            }.joinToString(", ")
            if (taxIdLine.isNotBlank()) {
                canvas.drawText(taxIdLine, MARGIN_L + 6f, custY, textBold10)
                custY += 14f
            }

            val distinctShipping = clientBlock.distinctShippingAddress
            if (!distinctShipping.isNullOrBlank()) {
                val shipLines = wrapText("Shipping Address: $distinctShipping", textRegular10, maxCustWidth)
                shipLines.take(3).forEach { line ->
                    canvas.drawText(line, MARGIN_L + 6f, custY, textRegular10)
                    custY += 14f
                }
            }

            val custContact = buildList {
                if (clientBlock.phone.isNotBlank()) add("Phone: ${clientBlock.phone}")
                if (clientBlock.email.isNotBlank()) add("Email: ${clientBlock.email}")
            }.joinToString(" | ")
            if (custContact.isNotBlank()) {
                canvas.drawText(custContact, MARGIN_L + 6f, custY, textRegular9)
                custY += 13f
            }

            val tableTopY = custY + 4f
            canvas.drawLine(MARGIN_L, tableTopY, MARGIN_R, tableTopY, borderPaint)

            // Reserve space at bottom for Footer, Terms, and Summary block
            val footerHeight = 32f
            val footerTopY = MARGIN_B - footerHeight

            val termsLinesToDraw = buildList {
                invoice.terms.take(6).forEachIndexed { idx, term ->
                    val wrapped = wrapText("${idx + 1}. $term", termsTextPaint, MARGIN_R - MARGIN_L - 16f)
                    addAll(wrapped)
                }
            }
            val termsHeight = maxOf(68f, 18f + termsLinesToDraw.size * 10.5f + 16f)
            val termsTopY = footerTopY - termsHeight

            val grandTotalRowH = 34f
            val taxRowH = 19f
            val subtotalRowH = 44f
            val taxRowCount = when {
                invoice.isNonGst -> 0
                invoice.useDualTax -> 2
                else -> 1
            }
            val summaryHeight = subtotalRowH + taxRowH * taxRowCount + grandTotalRowH
            val summaryTopY = termsTopY - summaryHeight
            val tableHeaderH = 26f

            // Helper to draw table header on current page
            fun drawTableHeader(c: Canvas, topY: Float): Float {
                val bottomY = topY + tableHeaderH
                c.drawLine(MARGIN_L, bottomY, MARGIN_R, bottomY, borderPaint)
                val headerPaint = Paint(textBold12).apply {
                    textSize = 11.2f
                    textAlign = Paint.Align.CENTER
                }
                val textY = topY + 17f
                c.drawText("S.No", (MARGIN_L + COL_SNO_R) / 2f, textY, headerPaint)
                c.drawText("Description", (COL_SNO_R + COL_DESC_R) / 2f, textY, headerPaint)
                c.drawText("Qty", (COL_DESC_R + COL_QTY_R) / 2f, textY, headerPaint)
                c.drawText("Unit Price", (COL_QTY_R + COL_PRICE_R) / 2f, textY, headerPaint)
                c.drawText("Amount", (COL_PRICE_R + MARGIN_R) / 2f, textY, headerPaint)
                return bottomY
            }

            // Draw subtle watermark in table area
            fun drawWatermark(c: Canvas, topY: Float, bottomY: Float) {
                if (!watermarkEnabled) return
                val wmCenterY = (topY + bottomY) / 2f
                val wmCenterX = (MARGIN_L + MARGIN_R) / 2f
                if (logoBitmap != null) {
                    val wmSize = minOf(140f, (bottomY - topY) * 0.52f)
                    if (wmSize > 30f) {
                        val ratio = minOf(wmSize / logoBitmap.width, wmSize / logoBitmap.height)
                        val dw = logoBitmap.width * ratio
                        val dh = logoBitmap.height * ratio
                        val wmPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 28 }
                        c.drawBitmap(
                            logoBitmap,
                            null,
                            RectF(wmCenterX - dw / 2f, wmCenterY - dh / 2f, wmCenterX + dw / 2f, wmCenterY + dh / 2f),
                            wmPaint
                        )
                    }
                } else {
                    val words = bizName.split(" ").filter { it.isNotBlank() }
                    val initials = words.take(3).map { it.first() }.joinToString("")
                    val wmBig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(120, 128, 138)
                        alpha = 26
                        textSize = 48f
                        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                        textAlign = Paint.Align.CENTER
                    }
                    val wmSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(120, 128, 138)
                        alpha = 26
                        textSize = 18f
                        letterSpacing = 0.2f
                        typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                        textAlign = Paint.Align.CENTER
                    }
                    c.drawText(initials.ifEmpty { "GST" }, wmCenterX, wmCenterY - 8f, wmBig)
                    c.drawText(bizName.take(24), wmCenterX, wmCenterY + 18f, wmSub)
                }
            }

            var rowCursorY = drawTableHeader(canvas, tableTopY)
            var currentTableTop = tableTopY
            val maxRowYFirstPage = summaryTopY - 6f

            val cellCenterPaint = Paint(textRegular10).apply {
                textSize = 9.8f
                textAlign = Paint.Align.CENTER
            }
            val cellLeftPaint = Paint(textRegular10).apply {
                textSize = 9.8f
                textAlign = Paint.Align.LEFT
            }
            val cellRightPaint = Paint(textRegular10).apply {
                textSize = 9.8f
                textAlign = Paint.Align.RIGHT
            }

            val items = invoice.items
            var currentPageBottomForCols = summaryTopY

            items.forEachIndexed { index, item ->
                val descLines = wrapText(item.description.ifBlank { "-" }, cellLeftPaint, COL_DESC_R - COL_SNO_R - 12f)
                val rowH = maxOf(22f, descLines.size * 13f + 10f)

                if (rowCursorY + rowH > maxRowYFirstPage) {
                    // Finish vertical column lines on current page before opening continuation page
                    drawWatermark(canvas, currentTableTop + tableHeaderH, MARGIN_B - 20f)
                    drawVerticalColumns(canvas, currentTableTop, MARGIN_B, includeInnerRightCols = true, thinLinePaint)
                    document.finishPage(page)

                    pageNum++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.drawRect(MARGIN_L, MARGIN_T, MARGIN_R, MARGIN_B, borderPaint)
                    canvas.drawText(
                        "INVOICE: ${invoice.invoiceNumber} (Page $pageNum)",
                        MARGIN_L + 8f,
                        MARGIN_T + 16f,
                        textBold9
                    )
                    currentTableTop = MARGIN_T + 24f
                    canvas.drawLine(MARGIN_L, currentTableTop, MARGIN_R, currentTableTop, borderPaint)
                    rowCursorY = drawTableHeader(canvas, currentTableTop)
                }

                val baselineY = rowCursorY + 15f
                canvas.drawText("${index + 1}", (MARGIN_L + COL_SNO_R) / 2f, baselineY, cellCenterPaint)
                descLines.forEachIndexed { li, line ->
                    canvas.drawText(line, COL_SNO_R + 6f, baselineY + li * 13f, cellLeftPaint)
                }
                canvas.drawText(MoneyFormatter.formatTableValue(item.quantity), (COL_DESC_R + COL_QTY_R) / 2f, baselineY, cellCenterPaint)
                canvas.drawText(MoneyFormatter.formatTableValue(item.unitPrice), (COL_QTY_R + COL_PRICE_R) / 2f, baselineY, cellCenterPaint)
                canvas.drawText(MoneyFormatter.formatTableValue(item.amount), MARGIN_R - 6f, baselineY, cellRightPaint)

                rowCursorY += rowH
                canvas.drawLine(MARGIN_L, rowCursorY, MARGIN_R, rowCursorY, thinLinePaint)
            }

            // Draw watermark behind empty body space on final page
            drawWatermark(canvas, maxOf(rowCursorY, currentTableTop + tableHeaderH), summaryTopY)

            // Draw vertical table column dividers cleanly matching sample PDF:
            // Col S.No & Col Description extend down to termsTopY (full height including Amount in Words row)
            canvas.drawLine(COL_SNO_R, currentTableTop, COL_SNO_R, termsTopY, thinLinePaint)
            canvas.drawLine(COL_DESC_R, currentTableTop, COL_DESC_R, termsTopY, thinLinePaint)
            // Qty/UnitPrice divider stops at summaryTopY so Total/CGST/SGST label spans Col3+4
            canvas.drawLine(COL_QTY_R, currentTableTop, COL_QTY_R, summaryTopY, thinLinePaint)
            // Amount divider extends down to termsTopY
            canvas.drawLine(COL_PRICE_R, currentTableTop, COL_PRICE_R, termsTopY, thinLinePaint)

            // --- 5. SUMMARY & SEPARATE TAX LINES ---
            val summaryLabelCenterX = (COL_DESC_R + COL_PRICE_R) / 2f

            // Subtotal ("Total") row
            canvas.drawLine(COL_DESC_R, summaryTopY, MARGIN_R, summaryTopY, borderPaint)
            val subtotalBottomY = summaryTopY + subtotalRowH
            val subtotalLabelPaint = Paint(textRegular10).apply {
                textSize = 11.0f
                textAlign = Paint.Align.CENTER
            }
            val subtotalValPaint = Paint(textRegular10).apply {
                textSize = 11.0f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Total", summaryLabelCenterX, summaryTopY + subtotalRowH / 2f + 4f, subtotalLabelPaint)
            canvas.drawText(
                MoneyFormatter.formatTableValue(invoice.subtotal),
                MARGIN_R - 6f,
                summaryTopY + subtotalRowH / 2f + 4f,
                subtotalValPaint
            )
            canvas.drawLine(COL_DESC_R, subtotalBottomY, MARGIN_R, subtotalBottomY, thinLinePaint)

            // Tax lines (omitted completely for Non-GST bills)
            var taxCursorY = subtotalBottomY
            if (!invoice.isNonGst) {
                val tax1Text = "${invoice.tax1Label.ifBlank { "CGST" }}@${MoneyFormatter.formatRate(invoice.tax1Rate)}"
                canvas.drawText(tax1Text, summaryLabelCenterX, taxCursorY + 13.5f, taxLinkPaint)
                canvas.drawText(
                    MoneyFormatter.formatTableValue(invoice.tax1Amount),
                    MARGIN_R - 6f,
                    taxCursorY + 13.5f,
                    cellRightPaint
                )
                taxCursorY += taxRowH
                canvas.drawLine(COL_DESC_R, taxCursorY, MARGIN_R, taxCursorY, thinLinePaint)

                // Tax Line 2 (e.g., SGST@9% on separate line)
                if (invoice.useDualTax) {
                    val tax2Text = "${invoice.tax2Label.ifBlank { "SGST" }}@${MoneyFormatter.formatRate(invoice.tax2Rate)}"
                    canvas.drawText(tax2Text, summaryLabelCenterX, taxCursorY + 13.5f, taxLinkPaint)
                    canvas.drawText(
                        MoneyFormatter.formatTableValue(invoice.tax2Amount),
                        MARGIN_R - 6f,
                        taxCursorY + 13.5f,
                        cellRightPaint
                    )
                    taxCursorY += taxRowH
                }
            }

            // Grand Total + Amount in Words row
            val grandRowTopY = taxCursorY
            canvas.drawLine(MARGIN_L, grandRowTopY, MARGIN_R, grandRowTopY, borderPaint)

            val wordsPaint = Paint(textRegular9).apply { textSize = 8.8f }
            val wordsLines = wrapText(
                "Amount in Words: ${invoice.amountInWords}",
                wordsPaint,
                COL_DESC_R - COL_SNO_R - 10f
            )
            var wordY = grandRowTopY + 12f
            wordsLines.take(3).forEach { line ->
                canvas.drawText(line, COL_SNO_R + 5f, wordY, wordsPaint)
                wordY += 10.5f
            }

            val inclusivePaint = Paint(textRegular10).apply {
                textSize = 9.8f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                if (invoice.isNonGst) "Total Amount" else "Total Amount Inclusive of Tax",
                summaryLabelCenterX,
                grandRowTopY + grandTotalRowH / 2f + 4f,
                inclusivePaint
            )

            val currencyInfo = CurrencyCatalog.byCode(invoice.currencyCode)
            val grandSymbolPaint = Paint(textBold12).apply { textSize = 11.5f }
            val grandAmtPaint = Paint(textBold12).apply {
                textSize = 11.8f
                textAlign = Paint.Align.RIGHT
            }
            val grandMidY = grandRowTopY + grandTotalRowH / 2f + 4f
            canvas.drawText(currencyInfo.symbol.trim(), COL_PRICE_R + 6f, grandMidY, grandSymbolPaint)
            canvas.drawText(
                MoneyFormatter.formatNumber(invoice.grandTotal, invoice.currencyCode, alwaysDecimals = true),
                MARGIN_R - 6f,
                grandMidY,
                grandAmtPaint
            )

            // --- 6. TERMS & CONDITIONS + AUTHORISED SIGNATURE ---
            canvas.drawLine(MARGIN_L, termsTopY, MARGIN_R, termsTopY, borderPaint)
            var termY = termsTopY + 13f
            canvas.drawText("Terms & Conditions:", MARGIN_L + 6f, termY, termsTitlePaint)
            termY += 11f
            termsLinesToDraw.forEach { line ->
                if (termY < footerTopY - 14f) {
                    canvas.drawText(line, MARGIN_L + 6f, termY, termsTextPaint)
                    termY += 10.2f
                }
            }

            val sigLabel = invoice.signatoryLabel.ifBlank { "Authorised Signature" }
            val sigPaint = Paint(termsTitlePaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(sigLabel, MARGIN_R - 10f, footerTopY - 6f, sigPaint)

            // --- 7. FOOTER ---
            canvas.drawLine(MARGIN_L, footerTopY, MARGIN_R, footerTopY, borderPaint)
            canvas.drawText(
                "Thank you for your business with ${invoice.businessName.ifBlank { "Us" }}",
                centerX,
                footerTopY + 12f,
                footerPaint
            )
            val supportItems = buildList {
                if (invoice.supportPhone.isNotBlank()) add("PHONE: ${invoice.supportPhone}")
                if (invoice.supportEmail.isNotBlank()) add("E-MAIL: ${invoice.supportEmail}")
            }
            if (supportItems.isNotEmpty()) {
                canvas.drawText(
                    "FOR SUPPORT CONTACT | ${supportItems.joinToString(" | ")}",
                    centerX,
                    footerTopY + 24f,
                    footerPaint
                )
            }

            if (invoice.parsedStatus() == InvoiceStatus.VOID) {
                canvas.save()
                canvas.rotate(-28f, PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f)
                val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(48, 158, 42, 43)
                    textSize = 54f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("VOID / CANCELLED", PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f, voidPaint)
                canvas.restore()
            }

            document.finishPage(page)

            FileOutputStream(outputFile).use { fos ->
                document.writeTo(fos)
            }
            return outputFile
        } finally {
            document.close()
        }
    }

    private fun drawVerticalColumns(
        canvas: Canvas,
        topY: Float,
        bottomY: Float,
        includeInnerRightCols: Boolean,
        paint: Paint
    ) {
        canvas.drawLine(COL_SNO_R, topY, COL_SNO_R, bottomY, paint)
        canvas.drawLine(COL_DESC_R, topY, COL_DESC_R, bottomY, paint)
        if (includeInnerRightCols) {
            canvas.drawLine(COL_QTY_R, topY, COL_QTY_R, bottomY, paint)
        }
        canvas.drawLine(COL_PRICE_R, topY, COL_PRICE_R, bottomY, paint)
    }

    /**
     * Renders every page of the generated PDF into crisp bitmaps for the in-app PDF preview screen.
     */
    fun renderPdfPagesToBitmaps(pdfFile: File, targetWidthPx: Int = 1080): List<Bitmap> {
        val pages = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val scale = targetWidthPx.toFloat() / page.width.toFloat()
                        val heightPx = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(targetWidthPx, heightPx, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pages.add(bitmap)
                    }
                }
            }
        }
        return pages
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
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                }
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }
}
