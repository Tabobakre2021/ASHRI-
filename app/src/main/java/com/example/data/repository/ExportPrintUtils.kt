package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.R
import com.example.data.entity.PrinterFormat
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.StoreSettingsEntity
import java.io.OutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PrintDispatchResult(
    val ok: Boolean,
    val message: String
)

object ExportPrintUtils {
    // Keep strong reference to active print WebViews until the print dialog takes over, preventing premature GC.
    private val activePrintViews = mutableSetOf<WebView>()

    fun loadOfficialLogoDataUri(context: Context): String? = runCatching {
        context.resources.openRawResource(R.drawable.ashri_official_logo).use { stream ->
            val bytes = stream.readBytes()
            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }.getOrNull()

    fun loadOfficialLogoBitmap(context: Context): Bitmap? = runCatching {
        context.resources.openRawResource(R.drawable.ashri_official_logo).use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()

    fun formatCurrency(amount: Double, currencyCode: String = "SDG"): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
        return "${formatter.format(amount)} $currencyCode"
    }

    fun formatDateTime(epochMs: Long, pattern: String = "dd/MM/yyyy HH:mm"): String {
        return SimpleDateFormat(pattern, Locale.US).format(Date(epochMs))
    }

    fun formatDate(epochMs: Long, pattern: String = "dd/MM/yyyy"): String {
        return SimpleDateFormat(pattern, Locale.US).format(Date(epochMs))
    }

    fun buildSaleInvoiceHtml(
        invoice: SaleInvoiceEntity,
        items: List<SaleItemEntity>,
        settings: StoreSettingsEntity,
        format: PrinterFormat = settings.printerFormat,
        logoDataUri: String? = null
    ): String {
        val widthCss = when (format) {
            PrinterFormat.THERMAL_58MM -> "54mm"
            PrinterFormat.THERMAL_80MM -> "76mm"
            PrinterFormat.A4 -> "190mm"
        }
        val pageSizeCss = when (format) {
            PrinterFormat.THERMAL_58MM -> "58mm auto"
            PrinterFormat.THERMAL_80MM -> "80mm auto"
            PrinterFormat.A4 -> "A4"
        }
        val pageMarginCss = when (format) {
            PrinterFormat.THERMAL_58MM, PrinterFormat.THERMAL_80MM -> "2mm"
            PrinterFormat.A4 -> "10mm"
        }
        val fontSize = when (format) {
            PrinterFormat.THERMAL_58MM -> "11px"
            PrinterFormat.THERMAL_80MM -> "12px"
            PrinterFormat.A4 -> "14px"
        }
        val rows = if (items.isEmpty()) {
            """<tr><td colspan="4" style="text-align:center;color:#6B5359;">—</td></tr>"""
        } else {
            items.joinToString("") { item ->
                """
                <tr>
                  <td>${escapeHtml(item.productName)}</td>
                  <td style="text-align:center;">${item.quantity}</td>
                  <td style="text-align:left;">${formatCurrency(item.unitPrice, settings.currencyCode)}</td>
                  <td style="text-align:left;font-weight:bold;">${formatCurrency(item.lineTotal, settings.currencyCode)}</td>
                </tr>
                """.trimIndent()
            }
        }
        val discountLine = if (invoice.discount > 0.0) {
            """<div class="row"><span>الخصم:</span><span>-${formatCurrency(invoice.discount, settings.currencyCode)}</span></div>"""
        } else ""
        val remainingLine = if (invoice.remainingBalance > 0.01) {
            """<div class="row" style="color:#8D1525;"><span>المتبقي:</span><span>${formatCurrency(invoice.remainingBalance, settings.currencyCode)}</span></div>"""
        } else ""
        val changeLine = if (invoice.changeGiven > 0.01) {
            """<div class="row"><span>الباقي للعميل:</span><span>${formatCurrency(invoice.changeGiven, settings.currencyCode)}</span></div>"""
        } else ""

        return """
            <!DOCTYPE html>
            <html dir="rtl" lang="ar">
            <head>
              <meta charset="UTF-8" />
              <style>
                @page { size: $pageSizeCss; margin: $pageMarginCss; }
                * { box-sizing: border-box; }
                body { font-family: sans-serif; width: $widthCss; margin: 0 auto; padding: 8px; color: #1E1316; font-size: $fontSize; background: #FFFDFB; }
                .header { text-align: center; border-bottom: 2px solid #8D1525; padding-bottom: 8px; margin-bottom: 10px; }
                .brand { color: #8D1525; font-size: 1.35em; font-weight: bold; margin: 0; }
                .sub { color: #C6A16B; font-size: 0.9em; letter-spacing: 1px; margin: 2px 0; }
                .meta { font-size: 0.9em; margin-bottom: 10px; line-height: 1.55; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 10px; }
                th { border-bottom: 1px solid #C6A16B; padding: 5px 2px; text-align: right; color: #8D1525; }
                td { border-bottom: 1px dashed #D9A0AA; padding: 5px 2px; }
                .totals { border-top: 2px solid #8D1525; padding-top: 8px; line-height: 1.7; }
                .row { display: flex; justify-content: space-between; }
                .grand { font-weight: bold; font-size: 1.15em; color: #8D1525; }
                .footer { text-align: center; margin-top: 14px; font-size: 0.85em; color: #6B5359; border-top: 1px solid #F8E8E9; padding-top: 8px; }
              </style>
            </head>
            <body>
              <div class="header">
                ${if (!logoDataUri.isNullOrBlank()) "<img src=\"$logoDataUri\" style=\"width:72px;height:72px;object-fit:contain;margin-bottom:4px;\" alt=\"ASHRI BOUTIQUE\" />" else ""}
                <p class="brand">${escapeHtml(settings.storeNameAr)}</p>
                <p class="sub">${escapeHtml(settings.storeNameEn)}</p>
                <div>${escapeHtml(settings.address)}</div>
                <div>${escapeHtml(settings.phone)}</div>
              </div>
              <div class="meta">
                <div><strong>رقم الفاتورة:</strong> ${escapeHtml(invoice.invoiceNumber)}</div>
                <div><strong>التاريخ:</strong> ${formatDateTime(invoice.createdAt)}</div>
                <div><strong>الكاشير:</strong> ${escapeHtml(invoice.cashierName)}</div>
                <div><strong>العميل:</strong> ${escapeHtml(invoice.customerName)}</div>
                <div><strong>طريقة الدفع:</strong> ${escapeHtml(invoice.paymentMethod.name)}</div>
              </div>
              <table>
                <thead>
                  <tr><th>المنتج</th><th style="text-align:center;">الكمية</th><th style="text-align:left;">السعر</th><th style="text-align:left;">الإجمالي</th></tr>
                </thead>
                <tbody>$rows</tbody>
              </table>
              <div class="totals">
                <div class="row"><span>المجموع الفرعي:</span><span>${formatCurrency(invoice.subtotal, settings.currencyCode)}</span></div>
                $discountLine
                <div class="row grand"><span>الإجمالي النهائي:</span><span>${formatCurrency(invoice.totalAmount, settings.currencyCode)}</span></div>
                <div class="row"><span>المدفوع:</span><span>${formatCurrency(invoice.paidAmount, settings.currencyCode)}</span></div>
                $changeLine
                $remainingLine
              </div>
              <div class="footer">${escapeHtml(settings.receiptFooter)}</div>
            </body>
            </html>
        """.trimIndent()
    }

    fun buildReturnReceiptHtml(
        record: ReturnRecordEntity,
        settings: StoreSettingsEntity,
        logoDataUri: String? = null
    ): String {
        return """
            <!DOCTYPE html>
            <html dir="rtl" lang="ar">
            <head>
              <meta charset="UTF-8" />
              <style>
                @page { size: 80mm auto; margin: 4mm; }
                body{font-family:sans-serif;width:74mm;margin:0 auto;padding:12px;color:#1E1316;background:#FFFDFB;}
                h2{color:#8D1525;margin:4px 0;}
                .hdr{text-align:center;border-bottom:2px solid #8D1525;padding-bottom:8px;margin-bottom:8px;}
              </style>
            </head>
            <body>
              <div class="hdr">
                ${if (!logoDataUri.isNullOrBlank()) "<img src=\"$logoDataUri\" style=\"width:60px;height:60px;object-fit:contain;\" alt=\"ASHRI BOUTIQUE\" />" else ""}
                <h2>${escapeHtml(settings.storeNameAr)} | إشعار مرتجع</h2>
                <div>${escapeHtml(settings.storeNameEn)}</div>
              </div>
              <p><strong>رقم المرتجع:</strong> ${escapeHtml(record.returnNumber)}</p>
              <p><strong>الفاتورة الأصلية:</strong> ${escapeHtml(record.originalInvoiceNumber)}</p>
              <p><strong>العميل:</strong> ${escapeHtml(record.customerName)}</p>
              <p><strong>التاريخ:</strong> ${formatDateTime(record.createdAt)}</p>
              <p><strong>قيمة الاسترداد:</strong> ${formatCurrency(record.totalRefund, settings.currencyCode)}</p>
              <p><strong>طريقة الاسترداد:</strong> ${record.refundMethod.name}</p>
              <p><strong>السبب:</strong> ${escapeHtml(record.reason)}</p>
              <p><strong>إعادة للمخزون:</strong> ${if (record.restockAccepted) "نعم" else "لا (تالف)"}</p>
            </body>
            </html>
        """.trimIndent()
    }

    fun generateSaleInvoicePdf(
        context: Context,
        outputStream: OutputStream,
        invoice: SaleInvoiceEntity,
        items: List<SaleItemEntity>,
        settings: StoreSettingsEntity,
        format: PrinterFormat = settings.printerFormat
    ): Result<Unit> = runCatching {
        val (pageWidth, basePageHeight) = when (format) {
            PrinterFormat.THERMAL_58MM -> 165 to 420
            PrinterFormat.THERMAL_80MM -> 227 to 480
            PrinterFormat.A4 -> 595 to 842
        }
        val estimatedHeight = maxOf(basePageHeight, 260 + items.size * 28)
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, estimatedHeight, 1).create()
        val page = runCatching { document.startPage(pageInfo) }.getOrElse { startErr ->
            runCatching { document.close() }
            writeMinimalReceiptPdfFallback(outputStream, invoice, items, settings, pageWidth, estimatedHeight, startErr)
            return@runCatching
        }
        val canvas: Canvas = page.canvas
        val pad = if (format == PrinterFormat.A4) 36f else 12f
        val contentWidth = (pageWidth - pad * 2).toInt().coerceAtLeast(100)
        var y = pad

        val logo = loadOfficialLogoBitmap(context)
        if (logo != null) {
            val logoSize = if (format == PrinterFormat.A4) 56 else 38
            val left = ((pageWidth - logoSize) / 2).toFloat()
            canvas.drawBitmap(logo, null, Rect(left.toInt(), y.toInt(), (left + logoSize).toInt(), (y + logoSize).toInt()), null)
            y += logoSize + 6f
        }

        val burgundyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8D1525")
            textSize = if (format == PrinterFormat.A4) 16f else 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E1316")
            textSize = if (format == PrinterFormat.A4) 11f else 8.5f
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B5359")
            textSize = if (format == PrinterFormat.A4) 9.5f else 7.5f
            textAlign = Paint.Align.CENTER
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#C6A16B")
            strokeWidth = 1f
        }

        canvas.drawText(settings.storeNameAr, pageWidth / 2f, y + burgundyPaint.textSize, burgundyPaint)
        y += burgundyPaint.textSize + 6f
        canvas.drawText(settings.storeNameEn, pageWidth / 2f, y + mutedPaint.textSize, mutedPaint)
        y += mutedPaint.textSize + 6f
        canvas.drawLine(pad, y, pageWidth - pad, y, linePaint)
        y += 10f

        val metaLines = listOf(
            "رقم الفاتورة: ${invoice.invoiceNumber}",
            "التاريخ: ${formatDateTime(invoice.createdAt)}",
            "الكاشير: ${invoice.cashierName}",
            "العميل: ${invoice.customerName}"
        )
        metaLines.forEach { text ->
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            canvas.save()
            canvas.translate(pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 3f
        }
        y += 4f
        canvas.drawLine(pad, y, pageWidth - pad, y, linePaint)
        y += 8f

        items.forEach { item ->
            val rowText = "${item.productName} ×${item.quantity} — ${formatCurrency(item.lineTotal, settings.currencyCode)}"
            val layout = StaticLayout.Builder.obtain(rowText, 0, rowText.length, bodyPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            canvas.save()
            canvas.translate(pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 4f
        }

        y += 4f
        canvas.drawLine(pad, y, pageWidth - pad, y, linePaint)
        y += 10f

        val summaryLines = buildList {
            add("المجموع الفرعي: ${formatCurrency(invoice.subtotal, settings.currencyCode)}")
            if (invoice.discount > 0.0) add("الخصم: -${formatCurrency(invoice.discount, settings.currencyCode)}")
            add("الإجمالي النهائي: ${formatCurrency(invoice.totalAmount, settings.currencyCode)}")
            add("المدفوع: ${formatCurrency(invoice.paidAmount, settings.currencyCode)}")
            if (invoice.remainingBalance > 0.01) add("المتبقي: ${formatCurrency(invoice.remainingBalance, settings.currencyCode)}")
        }
        summaryLines.forEach { text ->
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, contentWidth).build()
            canvas.save()
            canvas.translate(pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 3f
        }

        y += 8f
        val footerPaint = TextPaint(mutedPaint).apply { textAlign = Paint.Align.LEFT }
        val footerLayout = StaticLayout.Builder.obtain(settings.receiptFooter, 0, settings.receiptFooter.length, footerPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        canvas.save()
        canvas.translate(pad, y)
        footerLayout.draw(canvas)
        canvas.restore()

        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }

    private fun writeMinimalReceiptPdfFallback(
        outputStream: OutputStream,
        invoice: SaleInvoiceEntity,
        items: List<SaleItemEntity>,
        settings: StoreSettingsEntity,
        pageWidth: Int,
        pageHeight: Int,
        cause: Throwable
    ) {
        if (cause !is IllegalStateException && cause !is UnsatisfiedLinkError) {
            throw cause
        }
        fun pdfEsc(s: String): String = buildString {
            s.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '(' -> append("\\(")
                    ')' -> append("\\)")
                    in ' '..'~' -> append(ch)
                    else -> append('?')
                }
            }
        }
        val lines = buildList {
            add(settings.storeNameEn.ifBlank { "ASHRI BOUTIQUE" })
            add("Invoice: ${invoice.invoiceNumber}")
            add("Date: ${formatDateTime(invoice.createdAt)}")
            add("Customer: ${invoice.customerName}")
            add("--------------------------------")
            items.forEach { item ->
                add("${item.sku.ifBlank { "ITEM" }} x${item.quantity} = ${formatCurrency(item.lineTotal, settings.currencyCode)}")
            }
            add("--------------------------------")
            add("Total: ${formatCurrency(invoice.totalAmount, settings.currencyCode)}")
            add("Paid: ${formatCurrency(invoice.paidAmount, settings.currencyCode)}")
        }
        val streamText = buildString {
            append("BT\n/F1 10 Tf\n18 ${pageHeight - 28} Td\n14 TL\n")
            lines.forEachIndexed { idx, line ->
                if (idx == 0) append("(${pdfEsc(line)}) Tj\n") else append("T* (${pdfEsc(line)}) Tj\n")
            }
            append("ET\n")
        }
        val objs = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamText.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamText\nendstream\nendobj\n"
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objs.forEach { obj ->
            offsets += out.toString().toByteArray(Charsets.US_ASCII).size
            out.append(obj)
        }
        val xrefOffset = out.toString().toByteArray(Charsets.US_ASCII).size
        out.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n")
        offsets.drop(1).forEach { off ->
            out.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        out.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        outputStream.write(out.toString().toByteArray(Charsets.US_ASCII))
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun printHtmlDocument(
        context: Context,
        jobName: String,
        html: String,
        format: PrinterFormat = PrinterFormat.THERMAL_80MM,
        onResult: (PrintDispatchResult) -> Unit = {}
    ) {
        if (html.isBlank()) {
            onResult(PrintDispatchResult(false, "محتوى الفاتورة فارغ"))
            return
        }
        val hostContext = context.findActivity() ?: context
        val printManager = hostContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onResult(PrintDispatchResult(false, "خدمة الطباعة غير متوفرة على هذا الجهاز"))
            return
        }

        val mediaSize = when (format) {
            PrinterFormat.THERMAL_58MM -> PrintAttributes.MediaSize("ASHRI_58MM", "Thermal 58mm", 2283, 11000)
            PrinterFormat.THERMAL_80MM -> PrintAttributes.MediaSize("ASHRI_80MM", "Thermal 80mm", 3150, 11000)
            PrinterFormat.A4 -> PrintAttributes.MediaSize.ISO_A4
        }

        val runOnMain: () -> Unit = {
            runCatching {
                val webView = WebView(hostContext)
                activePrintViews.add(webView)
                var dispatched = false
                val cleanup = {
                    activePrintViews.remove(webView)
                }

                webView.settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                }
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (dispatched) return
                        dispatched = true
                        if (view == null) {
                            cleanup()
                            onResult(PrintDispatchResult(false, "تعذر تجهيز مستند الطباعة"))
                            return
                        }
                        runCatching {
                            val adapter = view.createPrintDocumentAdapter(jobName)
                            val attrs = PrintAttributes.Builder()
                                .setMediaSize(mediaSize)
                                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                .build()
                            printManager.print(jobName, adapter, attrs)
                            onResult(PrintDispatchResult(true, "تم إرسال أمر الطباعة: $jobName"))
                        }.onFailure { err ->
                            onResult(PrintDispatchResult(false, err.message ?: "تعذر بدء الطباعة"))
                        }
                        Handler(Looper.getMainLooper()).postDelayed({ cleanup() }, 15_000L)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (!dispatched && request?.isForMainFrame == true) {
                            dispatched = true
                            cleanup()
                            onResult(PrintDispatchResult(false, error?.description?.toString() ?: "خطأ في تحميل قالب الطباعة"))
                        }
                    }
                }
                webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
            }.onFailure { err ->
                onResult(PrintDispatchResult(false, err.message ?: "محرك WebView للطباعة غير متاح"))
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runOnMain()
        } else {
            Handler(Looper.getMainLooper()).post(runOnMain)
        }
    }

    fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
